"""Synthetic APK checks; no Android tools or application data are accessed."""
import os
from pathlib import Path
import runpy
import sys
import tempfile
import unittest
from unittest.mock import patch
import zipfile


class LicensePackagingTest(unittest.TestCase):
    def verify(self, notices, apk_name="synthetic.apk"):
        with tempfile.TemporaryDirectory() as directory:
            apk = Path(directory) / apk_name
            with zipfile.ZipFile(apk, "w") as archive:
                for name, content in notices.items():
                    archive.writestr("assets/legal/" + name, content)
                for abi in ("armeabi-v7a", "arm64-v8a", "x86_64"):
                    archive.writestr(f"lib/{abi}/libd2fa_transfer.so", b"synthetic")
            script = Path(__file__).with_name("verify_android_poc.py")
            with patch.dict(os.environ, {"ANDROID_HOME": directory}), \
                    patch.object(sys, "argv", [str(script), str(apk)]), \
                    patch("subprocess.check_output", side_effect=[
                        "package: name='org.desktop2fa.transfer.poc'",
                        "000 T d2fa_create", "000 T d2fa_create", "000 T d2fa_create"]) as commands:
                runpy.run_path(str(script), run_name="__main__")
                self.assertEqual(commands.call_args_list[0].args[0][1:],
                                 ["dump", "badging", str(apk.resolve())])
                self.assertEqual(commands.call_count, 4)
                for call in commands.call_args_list:
                    self.assertIsInstance(call.args[0], list)
                    self.assertIs(call.kwargs["shell"], False)

    def test_missing_either_notice_has_controlled_failure(self):
        for missing in ("PROJECT-LICENSE", "BORINGSSL-LICENSE"):
            with self.subTest(missing=missing):
                notices = {name: b"synthetic license" for name in
                           ("PROJECT-LICENSE", "BORINGSSL-LICENSE") if name != missing}
                with self.assertRaisesRegex(SystemExit, "Missing packaged license notice"):
                    self.verify(notices)

    def test_empty_notice_is_rejected(self):
        with self.assertRaisesRegex(SystemExit, "Missing packaged license notice"):
            self.verify({"PROJECT-LICENSE": b"synthetic", "BORINGSSL-LICENSE": b""})

    def test_both_nonempty_notices_pass(self):
        self.verify({"PROJECT-LICENSE": b"synthetic", "BORINGSSL-LICENSE": b"synthetic"})

    def test_apk_shell_metacharacters_remain_one_literal_argument(self):
        self.verify({"PROJECT-LICENSE": b"synthetic", "BORINGSSL-LICENSE": b"synthetic"},
                    "synthetic & echo SHOULD_NOT_RUN; $value.apk")
