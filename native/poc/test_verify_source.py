"""Exercise the CMake checkout guard using only disposable synthetic Git data."""
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest


class SourceGuardTest(unittest.TestCase):
    def test_clean_dirty_staged_untracked_and_wrong_revision(self):
        cmake = os.environ.get("D2FA_TEST_CMAKE") or shutil.which("cmake")
        self.assertIsNotNone(cmake, "CMake is required for the source guard regression")
        original = Path(__file__).resolve().parents[1] / "transfer" / "verify_source.cmake"
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            source = root / "synthetic source"
            source.mkdir()

            def git(*args):
                return subprocess.check_output(["git", "-C", str(source), *args], text=True, shell=False).strip()

            git("init", "--quiet")
            tracked = source / "synthetic.txt"
            tracked.write_text("synthetic original\n", encoding="utf-8")
            git("add", "synthetic.txt")
            git("-c", "commit.gpgsign=false", "-c", "user.name=Synthetic Test", "-c", "user.email=synthetic@example.invalid",
                "commit", "--quiet", "-m", "synthetic fixture")
            # Only the pin is substituted in this disposable copy; guard logic is unchanged.
            guard = root / "guard.cmake"
            guard.write_text(original.read_text(encoding="utf-8").replace(
                "594a44291086dcc7cef06cabec4c0b47afd674c0", git("rev-parse", "HEAD")), encoding="utf-8")

            def run(script=guard):
                return subprocess.run([cmake, f"-DD2FA_BORINGSSL_SOURCE={source}", "-P", str(script)],
                                      capture_output=True, text=True, shell=False)

            self.assertEqual(run().returncode, 0)
            for staged in (False, True):
                with self.subTest(staged=staged):
                    tracked.write_text("synthetic modified\n", encoding="utf-8")
                    if staged:
                        git("add", "synthetic.txt")
                    result = run()
                    self.assertNotEqual(result.returncode, 0)
                    self.assertIn("checkout must be clean", result.stderr)
                    git("restore", "--source=HEAD", "--staged", "--worktree", "synthetic.txt")
            extra = source / "synthetic-extra.txt"
            extra.write_text("synthetic extra", encoding="utf-8")
            self.assertNotEqual(run().returncode, 0)
            extra.unlink()
            self.assertEqual(run().returncode, 0)
            self.assertNotEqual(run(original).returncode, 0)
            self.assertIn("differs from the approved PoC pin", run(original).stderr)
