#!/usr/bin/env python3
"""両アプリの署名を確認し、設定をバックアップしてから新しいアプリへ移行する。"""

import argparse
import json
import os
from pathlib import Path
import re
import shlex
import subprocess
import tempfile
import uuid
import xml.etree.ElementTree as ET

OLD_PACKAGE = "dev.ryuya.sesameui"
NEW_PACKAGE = "net.ryuya_dev.darkapps"
CERTIFICATE = "c2020a1338f2504d893b368edfb77b0ab76cedeb8016df42876439a1cc92acd6"
FILES = {"appearance.xml": "appearance_sesame.xml", "appearance_povo.xml": "appearance_povo.xml"}


def preferences(data):
    root = ET.fromstring(data)
    if root.tag != "map":
        raise ValueError("Expected Android preferences")
    values = {"enabled": True, "mode": "system", "reset": 0}
    seen = set()
    for child in root:
        key = child.get("name")
        if key not in values:
            continue  # 動作状態と確認時刻は移行対象に含めない。
        if key in seen:
            raise ValueError("Duplicate preference")
        seen.add(key)
        if key == "enabled":
            if child.tag != "boolean" or child.get("value") not in {"true", "false"}:
                raise ValueError("Invalid enabled preference")
            values[key] = child.get("value") == "true"
        elif key == "mode":
            if child.tag != "string" or child.text not in {"system", "dark", "light"}:
                raise ValueError("Invalid theme preference")
            values[key] = child.text
        else:
            if child.tag != "long" or not re.fullmatch(r"[0-9]{1,19}", child.get("value", "")):
                raise ValueError("Invalid reset preference")
            values[key] = int(child.get("value"))
            if values[key] > 2**63 - 1:
                raise ValueError("Reset preference exceeds Android long")
    return values


def serialize(values):
    root = ET.Element("map")
    ET.SubElement(root, "boolean", name="enabled", value=str(values["enabled"]).lower())
    ET.SubElement(root, "string", name="mode").text = values["mode"]
    ET.SubElement(root, "long", name="reset", value=str(values["reset"]))
    return ET.tostring(root, encoding="utf-8", xml_declaration=True)


class Device:
    def __init__(self, adb, serial):
        self.adb = [str(adb), "-s", serial]

    def shell(self, *args):
        return subprocess.run(
            self.adb + ["shell", shlex.join(args)], capture_output=True, check=True
        ).stdout

    def root(self, command):
        return self.shell("su", "-c", command)

    def certificate(self, package, signer, folder):
        paths = self.shell("pm", "path", "--user", "0", package).decode().splitlines()
        path = next(p.removeprefix("package:") for p in paths if p.endswith("/base.apk"))
        apk = folder / (package + ".apk")
        apk.write_bytes(self.root("cat " + shlex.quote(path)))
        result = subprocess.run(
            [str(signer), "verify", "--print-certs", str(apk)],
            capture_output=True, text=True, check=True,
        ).stdout
        digests = re.findall(r"certificate SHA-256 digest: ([0-9a-f]+)", result)
        if digests != [CERTIFICATE]:
            raise ValueError("Unexpected application signing certificate")

    def locales(self, package):
        output = self.shell("cmd", "locale", "get-app-locales", package, "--user", "0").decode()
        match = re.search(r"are \[([A-Za-z0-9,-]*)\]", output)
        if not match:
            raise ValueError("Unrecognized locale response")
        return match.group(1)

    def stage(self, source, target, owner):
        remote = "/data/local/tmp/dark-apps-migration-" + uuid.uuid4().hex + ".xml"
        try:
            subprocess.run(self.adb + ["push", str(source), remote], capture_output=True, check=True)
            self.root(
                "set -eu\n"
                f"cp {remote} {target}\n"
                f"chown {owner} {target}\n"
                f"chmod 600 {target}\n"
                f"restorecon {target}\n"
            )
        finally:
            self.shell("rm", "-f", remote)

    def set_locale(self, locale):
        self.shell("cmd", "locale", "set-app-locales", NEW_PACKAGE,
                   "--user", "0", "--locales", locale)


def ensure_empty(device, destination_dir):
    # Android が復元に使用するバックアップも既存の設定として扱う。
    if device.locales(NEW_PACKAGE):
        raise RuntimeError("Destination language is already configured")
    for name in FILES.values():
        for suffix in ("", ".bak"):
            path = f"{destination_dir}/{name}{suffix}"
            if device.root(f"if test -e {path} || test -L {path}; then echo present; fi").strip():
                raise RuntimeError("Destination is already configured; no settings changed")


def backup_settings(backup, original, locale):
    files = dict(original)
    files["locales.json"] = (json.dumps({"locales": locale}) + "\n").encode()
    if backup.exists():
        # 失敗後の再実行では、同じ内容の完全なバックアップだけを再利用する。
        if (not backup.is_dir() or backup.is_symlink()
                or {p.name for p in backup.iterdir()} != set(files)
                or any((backup / name).is_symlink() or (backup / name).read_bytes() != data
                       for name, data in files.items())):
            raise RuntimeError("Backup directory does not match the original settings")
        return
    backup.mkdir(parents=True, mode=0o700, exist_ok=False)
    for name, data in files.items():
        path = backup / name
        path.write_bytes(data)
        path.chmod(0o600)


def migrate(device, folder, backup, destination_dir, owner):
    locale = device.locales(OLD_PACKAGE)
    if locale and not all(re.fullmatch(r"(en|ja)(-[A-Za-z0-9]{1,8})*", tag)
                          for tag in locale.split(",")):
        raise ValueError("Unsupported source language")
    original = {}
    converted = {}
    for source, destination in FILES.items():
        data = device.root(f"cat /data/user/0/{OLD_PACKAGE}/shared_prefs/{source}")
        original[source] = data
        converted[destination] = serialize(preferences(data))
    ensure_empty(device, destination_dir)
    backup_settings(backup, original, locale)
    device.root(
        "set -eu\n"
        f"if ! test -d {destination_dir}; then\n"
        f"  mkdir {destination_dir}\n"
        f"  chown {owner} {destination_dir}\n"
        f"  chmod 700 {destination_dir}\n"
        f"  restorecon {destination_dir}\n"
        "fi"
    )
    staged = {}
    setting_locale = False
    committed = False
    try:
        for name, data in converted.items():
            source = folder / name
            source.write_bytes(data)
            target = destination_dir + "/" + name
            stage = target + "." + uuid.uuid4().hex + ".stage"
            staged[target] = stage
            device.stage(source, stage, owner)
            if device.root("cat " + stage) != data:
                raise RuntimeError("Staged preferences did not match")
        ensure_empty(device, destination_dir)
        for target, stage in staged.items():
            # 同一ディレクトリのハードリンクなら、競合時に既存のファイルを上書きしない。
            device.root(f"ln {stage} {target}")
            if device.root("cat " + target) != converted[Path(target).name]:
                raise RuntimeError("Copied preferences did not match")
        if locale:
            if device.locales(NEW_PACKAGE):
                raise RuntimeError("Destination language changed during migration")
            setting_locale = True
            device.set_locale(locale)
            if device.locales(NEW_PACKAGE) != locale:
                raise RuntimeError("Locale migration did not match")
        committed = True
    finally:
        try:
            if not committed and setting_locale and device.locales(NEW_PACKAGE) == locale:
                device.set_locale("")
        finally:
            # 通信失敗で ln の成否が不明でも、今回の一時ファイルと同じ実体だけを戻す。
            cleanup = ["set -e"]
            for target, stage in staged.items():
                if not committed:
                    cleanup.append(f"if test {stage} -ef {target}; then rm -f {target}; fi")
                cleanup.append(f"rm -f {stage}")
            device.root("\n".join(cleanup))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sdk = Path(os.environ.get("ANDROID_HOME", Path.home() / "Library/Android/sdk"))
    parser.add_argument("--adb", type=Path, default=sdk / "platform-tools/adb")
    parser.add_argument("--apksigner", type=Path, default=sdk / "build-tools/37.0.0/apksigner")
    parser.add_argument("--serial", required=True)
    parser.add_argument("--backup-dir", type=Path, required=True)
    args = parser.parse_args()
    device = Device(args.adb, args.serial)
    if device.root("id -u").strip() != b"0":
        raise RuntimeError("Authorized root is required")
    with tempfile.TemporaryDirectory(prefix="dark-apps-migration-") as directory:
        folder = Path(directory)
        for package in [OLD_PACKAGE, NEW_PACKAGE]:
            device.certificate(package, args.apksigner, folder)
        for package in [OLD_PACKAGE, NEW_PACKAGE]:
            device.shell("am", "force-stop", "--user", "0", package)
        destination_dir = f"/data/user/0/{NEW_PACKAGE}/shared_prefs"
        owner = device.root(f"stat -c '%u:%g' /data/user/0/{NEW_PACKAGE}").decode().strip()
        if not re.fullmatch(r"[0-9]+:[0-9]+", owner):
            raise ValueError("Invalid destination owner")
        migrate(device, folder, args.backup_dir.absolute(), destination_dir, owner)
    print("Appearance preferences and language migrated and verified. Old app retained.")


if __name__ == "__main__":
    main()
