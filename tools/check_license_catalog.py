#!/usr/bin/env python3
"""配布版の解決済み依存関係とライセンス台帳を照合する。"""
import json
from pathlib import Path

root = Path(__file__).resolve().parent.parent
runtime = set((root / "app/build/runtime-dependencies.txt").read_text().splitlines())
assets = root / "app/src/main/assets"
items = json.loads((assets / "legal/libraries.json").read_text())
listed = {
    item["id"] + ":" + item["version"]
    for item in items
    if ":" in item["id"] and not item.get("reference", False)
}
if listed != runtime:
    raise SystemExit(
        "License catalog must match release dependencies. Update legal/libraries.json."
    )
referenced = set()
for item in items:
    referenced.add(item["asset"])
    if not (assets / item["asset"]).is_file():
        raise SystemExit("Missing license file: " + item["asset"])
    notice = item.get("notice", "")
    if notice.startswith("legal/"):
        referenced.add(notice)
        if not (assets / notice).is_file():
            raise SystemExit("Missing attribution file: " + notice)

# 同一の本文は共通ファイルを参照し、台帳から外れた本文の混入も検出する。
contents = {}
for path in (assets / "legal").glob("*.txt"):
    relative = path.relative_to(assets).as_posix()
    if relative not in referenced:
        raise SystemExit("Unreferenced license file: " + relative)
    data = path.read_bytes()
    if data in contents:
        raise SystemExit(f"Duplicate license files: {relative} and {contents[data]}")
    contents[data] = relative
print(f"License catalog verified: {len(runtime)} runtime components.")
