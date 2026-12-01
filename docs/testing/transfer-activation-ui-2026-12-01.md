# Explicit Watch v2 activation UI — 2026-12-01

## Behavior and compatibility

The experimental receiver build exposes Prepare transfer storage only in a
manually unlocked writable v1 main session. Ordinary builds keep the UI entry
disabled through generated TRANSFER_RECEIVER_ENABLED=false and remain offline.
Read-only recovery cannot offer activation. No saved state, password cache,
network action or Boolean preference grants consent.

The screen presents the accepted migration/recovery contract before the confirm
button: older readers reject v2; the exact encrypted v1 safety copy requires its
original password, is excluded from backup/device transfer and lacks subsequent
additions; returning to it loses later changes. Data clearing/uninstall may
remove it. Decline/Back/Lock are separate and do not consent. The confirm callback
captures the exact session review identity and uses the existing guarded API.
Migration success neither reserves reception nor approves accounts.

No KDF, storage codec or wire format changes. The existing accepted opt-in v1/v2
migration and original-password recovery policy remain; ordinary v1 operation
is unchanged. Receiver UI is not a real-secret release/acceptance result.

## Executed emulator check

Read-only Wear_OS_Large_Round AVD, Android API 37, headless SwiftShader, no
snapshot load/save. App and test APKs built and installed with install -r;
no uninstall, app-data clear or personal vault inspection occurred.

TransferActivationDeviceTest ran the actual MainActivity and production callbacks
through the non-exported SyntheticMainActivity host. It used a fresh isolated
synthetic-restart cache directory and an empty disposable encrypted vault. The
test-only flag enabled the experimental UI; the ordinary app build stayed offline.

The first invocation failed because the new fixture name did not match the
existing strict synthetic-directory allowlist. Correcting the test prefix fixed
setup without weakening that allowlist. That failed synthetic directory was
preserved for diagnosis in the ephemeral emulator overlay; no broad deletion.

Final command:

```powershell
adb -s emulator-5554 shell am instrument -w -r -e class org.desktop2fa.desktop.watch.presentation.TransferActivationDeviceTest org.desktop2fa.desktop.watch.test/androidx.test.runner.AndroidJUnitRunner
```

**1/1 passed in 81.804 seconds.** The scenario read the critical warnings,
declined and checked unchanged encrypted v1 bytes/no archive, reopened then
locked and checked unchanged bytes/no pending consent, manually unlocked and
explicitly confirmed. It loaded the resulting v2 file, compared archive bytes
to the original encrypted v1 file and checked that activation did not reserve
reception. The successful scenario closed its host and removed only its own
synthetic cache directory/preferences.

## JVM and artifacts

App and instrumented APK builds passed. Focused migration/recovery/session/owner
command passed in 1m 14s: 63 cases, zero failures/errors, one Windows symlink skip:

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*VaultMigrationTest' `
  --tests '*MigrationRecoveryTest' --tests '*VaultSessionTest' `
  --tests '*VaultTransferOwnerTest' :app:assembleDebug --stacktrace
```

The ordinary --watch-app --without-native --offline APK guard passed. Generated
ordinary debug BuildConfig confirms both TRANSFER_NATIVE_ENABLED and
TRANSFER_RECEIVER_ENABLED are false. Full `.\gradlew.bat :app:testDebugUnitTest
:app:assembleDebug --stacktrace` passed in 6m 11s: **593 cases, zero
failures/errors, two skips** (Windows symlink creation and opt-in actual pinned
Desktop bridge). Relative documentation links and git diff --check passed.

## Limits

PR #98 review follow-up: format the synthetic directory nonce with
Long.toUnsignedString, so negative nanoTime values (including Long.MIN_VALUE)
still satisfy the existing digit-only allowlist. No allowlist or production
storage rule changed. The 1/1 emulator result above precedes this test-name-only
correction; exact-head hosted build checks remain required.

This emulator pass does not prove physical/OEM layout, native IME/accessibility,
natural ambient, physical key loss, process death during migration, real JNI
receiver composition or paired Desktop acceptance. Existing storage fault/JVM
tests supplement but do not replace those checks. No real-secret reception was
enabled and no change was made to the Desktop repository.
