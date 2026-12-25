from pathlib import Path
import tempfile
from types import SimpleNamespace
import unittest
from unittest.mock import patch
import zipfile

from package_release import check_no_v1_signature, validate


class SigningTest(unittest.TestCase):
    def test_rejects_v1_files_only_in_meta_inf(self):
        for name in ("MANIFEST.MF", "CERT.SF", "CERT.RSA", "CERT.DSA", "CERT.EC", "cert.sf"):
            with self.subTest(name=name), self.assertRaises(RuntimeError):
                check_no_v1_signature(["META-INF/" + name])
        check_no_v1_signature(["META-INF/xposed/module.prop", "assets/CERT.SF", "classes.dex"])

    def test_v1_check_only_runs_for_signed_output(self):
        badging = SimpleNamespace(stdout=(
            "name='net.ryuya_dev.darkapps' minSdkVersion:'35' targetSdkVersion:'37'"
        ))
        manifest = SimpleNamespace(stdout=(
            'io.github.libxposed.service.XposedProvider net.ryuya_dev.darkapps.XposedService '
            '"net.ryuya_dev.darkapps.config"'
        ))
        with tempfile.TemporaryDirectory() as directory:
            tools = Path(directory)
            apk = tools / "test.apk"
            with zipfile.ZipFile(apk, "w") as archive:
                prefix = "META-INF/xposed/"
                archive.writestr(prefix + "module.prop", "minApiVersion=102\ntargetApiVersion=102")
                archive.writestr(prefix + "java_init.list", "net.ryuya_dev.darkapps.HookEntry")
                archive.writestr(prefix + "scope.list",
                                 "co.candyhouse.sesame2 com.kddi.kdla.jp com.ugreen.aiot.connect")
                archive.writestr("META-INF/MANIFEST.MF", "")
            with patch("package_release.run", side_effect=[badging, manifest] * 2):
                validate(apk, tools)
                with self.assertRaisesRegex(RuntimeError, "V1 signature"):
                    validate(apk, tools, signed=True)
