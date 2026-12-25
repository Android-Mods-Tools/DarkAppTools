from pathlib import Path
import subprocess
import tempfile
import unittest

from migrate_settings import FILES, OLD_PACKAGE, migrate, preferences, serialize


class PreferencesMigrationTest(unittest.TestCase):
    def test_copies_user_choices_without_runtime_status(self):
        values = preferences(b'''<map>
            <boolean name="enabled" value="false"/>
            <string name="mode">light</string>
            <long name="reset" value="123456789"/>
            <string name="state">blocked</string>
            <long name="checked" value="9"/>
        </map>''')
        self.assertEqual(values, {"enabled": False, "mode": "light", "reset": 123456789})
        encoded = serialize(values)
        self.assertNotIn(b"blocked", encoded)
        self.assertEqual(preferences(encoded), values)

    def test_missing_settings_keep_original_defaults(self):
        self.assertEqual(preferences(b"<map/>"), {"enabled": True, "mode": "system", "reset": 0})

    def test_corrupt_settings_are_rejected_instead_of_silently_reset(self):
        for body in [
            '<string name="mode">unknown</string>',
            '<boolean name="enabled" value="1"/>',
            '<long name="reset" value="9223372036854775808"/>',
            '<long name="reset" value="-1"/>',
        ]:
            with self.subTest(body=body), self.assertRaises(ValueError):
                preferences(("<map>" + body + "</map>").encode())

    def test_duplicate_settings_are_rejected(self):
        with self.assertRaises(ValueError):
            preferences(b'<map><string name="mode">dark</string><string name="mode">light</string></map>')


class LocalDevice:
    def __init__(self):
        self.settings = {name: b"<map/>" for name in FILES}
        self.language = ""
        self.fail_commit = False
        self.fail_locale = False
        self.race = False

    def locales(self, package):
        return "ja" if package == OLD_PACKAGE else self.language

    def set_locale(self, value):
        self.language = value
        if self.fail_locale and value:
            raise RuntimeError("言語変更後に通信失敗")

    def stage(self, source, target, owner):
        Path(target).write_bytes(source.read_bytes())

    def root(self, command):
        if command.startswith(f"cat /data/user/0/{OLD_PACKAGE}/"):
            return self.settings[Path(command).name]
        if command.startswith("ln ") and command.endswith("appearance_povo.xml"):
            if self.race:
                Path(command.split()[-1]).write_bytes(b"existing")
            if self.fail_commit:
                raise RuntimeError("二つ目のファイル確定失敗")
        return subprocess.run(["sh", "-c", command], capture_output=True, check=True).stdout


class MigrationRecoveryTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.folder = Path(directory.name)
        self.target = self.folder / "destination"
        self.target.mkdir()
        self.device = LocalDevice()

    def migrate(self):
        migrate(self.device, self.folder, self.folder / "backup", str(self.target), "1000:1000")

    def test_second_file_failure_rolls_back_and_retries_with_same_backup(self):
        self.device.fail_commit = True
        with self.assertRaises(RuntimeError):
            self.migrate()
        self.assertEqual(list(self.target.iterdir()), [])
        self.device.fail_commit = False
        self.migrate()
        self.assertEqual({p.name for p in self.target.iterdir()}, set(FILES.values()))
        self.assertEqual(self.device.language, "ja")

    def test_locale_failure_restores_language_and_preferences(self):
        self.device.fail_locale = True
        with self.assertRaises(RuntimeError):
            self.migrate()
        self.assertEqual(self.device.language, "")
        self.assertEqual(list(self.target.iterdir()), [])

    def test_changed_destination_is_never_deleted(self):
        self.device.race = True
        with self.assertRaises(subprocess.CalledProcessError):
            self.migrate()
        self.assertEqual((self.target / "appearance_povo.xml").read_bytes(), b"existing")
        self.assertEqual(len(list(self.target.iterdir())), 1)

    def test_preflight_checks_all_files_and_destination_locale(self):
        self.device.settings["appearance_povo.xml"] = b"<invalid/>"
        with self.assertRaises(ValueError):
            self.migrate()
        self.device.settings["appearance_povo.xml"] = b"<map/>"
        self.device.language = "en"
        with self.assertRaises(RuntimeError):
            self.migrate()
        self.assertEqual(self.device.language, "en")
        self.assertFalse((self.folder / "backup").exists())
        self.assertEqual(list(self.target.iterdir()), [])


if __name__ == "__main__":
    unittest.main()
