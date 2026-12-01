"""Synthetic APK checks; no Android tools or application data are accessed."""
import os
from pathlib import Path
import runpy
import sys
import tempfile
import unittest
from unittest.mock import patch
import zipfile


class ReceiverBoundaryTest(unittest.TestCase):
    def reject(self, flags, badging, message):
        script = Path(__file__).with_name("verify_android_poc.py")
        with patch.dict(os.environ, {"ANDROID_HOME": "synthetic-sdk"}), \
                patch.object(sys, "argv", [str(script), "synthetic.apk", "--watch-app", *flags]), \
                patch("subprocess.check_output", return_value=badging), \
                self.assertRaisesRegex(SystemExit, message):
            runpy.run_path(str(script), run_name="__main__")

    def test_every_network_permission_is_forbidden_offline(self):
        for name in ("INTERNET", "ACCESS_NETWORK_STATE", "CHANGE_NETWORK_STATE", "ACCESS_LOCAL_NETWORK"):
            with self.subTest(permission=name):
                self.reject(["--offline", "--without-native"],
                    f"package: name='org.desktop2fa.desktop.watch'\nuses-permission: name='android.permission.{name}'",
                    "Offline app unexpectedly requests network permission")

    def test_receiver_without_visible_marker_is_rejected(self):
        badging = "package: name='org.desktop2fa.desktop.watch' versionName='0.3.0-receiver-synthetic'\napplication-debuggable\n"
        badging += "\n".join(f"uses-permission: name='android.permission.{name}'" for name in
            ("INTERNET", "ACCESS_NETWORK_STATE", "CHANGE_NETWORK_STATE", "ACCESS_LOCAL_NETWORK"))
        self.reject(["--receiver-debug"], badging, "Receiver visible marker missing")


class LicensePackagingTest(unittest.TestCase):
    jni_methods = ("create", "message", "finish", "tlsStart", "tlsStep", "feed", "drain", "write", "read", "disconnect", "close")

    def verify(self, notices, apk_name="synthetic.apk", missing_jni=None, extra_symbol=None):
        symbols = ["d2fa_create"] + ["Java_org_desktop2fa_transfer_NativeCore_" + method
                                    for method in self.jni_methods if method != missing_jni]
        if extra_symbol:
            symbols.append(extra_symbol)
        exports = "\n".join("000 T " + symbol for symbol in symbols)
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
                        exports, exports, exports]) as commands:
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

    def test_every_required_jni_method_must_be_exported(self):
        for method in self.jni_methods:
            with self.subTest(method=method):
                with self.assertRaisesRegex(SystemExit, "Android private export guard failed"):
                    self.verify({"PROJECT-LICENSE": b"synthetic", "BORINGSSL-LICENSE": b"synthetic"},
                                missing_jni=method)

    def test_test_key_and_unexpected_exports_still_fail(self):
        for symbol in ("Java_org_desktop2fa_transfer_NativeCore_testKey",
                       "Java_org_desktop2fa_transfer_NativeCore_testBoundedOutput",
                       "Java_org_desktop2fa_transfer_NativeCore_testShutdown",
                       "d2fa_test_key", "d2fa_test_bounded_output", "d2fa_test_shutdown", "SSL_new"):
            with self.subTest(symbol=symbol):
                with self.assertRaisesRegex(SystemExit, "Android private export guard failed"):
                    self.verify({"PROJECT-LICENSE": b"synthetic", "BORINGSSL-LICENSE": b"synthetic"},
                                extra_symbol=symbol)
