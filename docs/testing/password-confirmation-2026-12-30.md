# Password confirmation follow-up — 2026-12-30

This records the password-confirmation stage. The current APK at the same build
path subsequently includes [receiver usability/session changes](receiver-experience-2026-12-30.md);
use that report's commit/hash when identifying the installed build.

## Trigger and scope

During private receiver preparation the owner created a synthetic vault, then
reported Invalid password on unlock and a possible typo during creation. The
previous setup UI asked for a password only once, as documented at that time.
The precise cause of that failed unlock cannot be established without the
original input; no password was requested from the owner or inspected.

Local branch `fix/setup-password-confirmation` starts at receiver PR #112 head
`3a3a0f023c14731cf0277fcd2676e217f8375a0c`. No public PR, merge or release was
performed. The existing private preparation report/index changes were preserved.

## Change and threat analysis

Setup now requires exact equality with a separate Confirm Password field before
any storage call. Next in the first field moves focus; only Done in confirmation
or Initialize Vault submits. Missing/mismatched confirmation leaves storage
untouched. Both fields are disabled during I/O and cleared before creation I/O,
on success and by the existing Lock/disposal/startup clearing boundary.

The additional password copy is composition/session-owned memory only, never
rememberSaveable, preferences, Intent, logs or storage input. JVM/Compose/IME
String copies cannot be guaranteed to be erased. This reduces accidental typo
lockout, not password recovery or protection against a compromised keyboard/OS.
Existing passwords, UTF-8 encoding, normalization policy, KDF, crypto, v1/v2
format, backup and transfer semantics are unchanged. No migration is required;
existing vaults keep the original unlock flow and password.

## Verification

Regressions cover
missing/case/whitespace mismatch with zero storage calls, matching setup clearing
both fields before blocked I/O, Lock/disposal clearing unsubmitted input, and
write failure requiring storage review. Existing incorrect-password, tampering,
invalid-data and write-error regressions run in the full JVM suite.

The new PasswordConfirmationDeviceTest uses real MainActivity and disposable
synthetic encrypted storage under an allowlisted cache directory. It verifies
Next without creation, mismatched Done without a file, corrected confirmation,
and successful unlock after Lock. It never uses the owner's main vault or
starts networking. The owner's reported typo is not represented as a proven
root cause or repaired by this UI change.

## Build and physical UI evidence

Source commit: `e2fe7f8517b7d3ba061e993a50e8a84f975df7cf` on the local branch.
No push or CI run was requested for this new commit; the earlier green CI/review
belongs to parent PR #112, not to this follow-up.

```powershell
.\gradlew.bat --gradle-user-home C:/Users/lukas/.gradle :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest --stacktrace
.\gradlew.bat --gradle-user-home C:/Users/lukas/.gradle :app:assembleReceiverDebug :app:assembleReceiverDebugAndroidTest -Pd2faTransferReceiver=true -Pd2faTransferNative=true -Pd2faBoringSSLSource=C:/Users/lukas/AndroidStudioProjects/desktop-2fa-watch/.worktrees/transfer-v03/build/transfer-poc/boringssl --stacktrace
python native/poc/verify_android_poc.py app/build/outputs/apk/receiverDebug/app-receiverDebug.apk --watch-app --receiver-debug
python native/poc/verify_android_poc.py app/build/outputs/apk/debug/app-debug.apk --watch-app --without-native --offline
```

Native receiver and AndroidTest APK build passed in 1m 29s using the unchanged
pinned source/toolchain recorded in the paired preparation report. Both APK
guards passed. Full Wrapper check passed in 8m 41s: **632 cases, zero
failures/errors, two expected skips** (Windows symlink and opt-in actual pinned
Python bridge). VaultSessionTest passed 22/22, including four added regressions.
The actual pinned Python bridge was not run. `git diff --check` and whitespace
review of the new reports passed.

Receiver APK:
`C:\Users\lukas\AndroidStudioProjects\desktop-2fa-watch\.worktrees\transfer-review-routing\app\build\outputs\apk\receiverDebug\app-receiverDebug.apk`.
SHA256: `9d4e6be568650e22d4624ee43f68e2895c363f03518257ab5cb395d3429a5d92`.
Package/version remain `org.desktop2fa.desktop.watch`, versionCode 4,
`0.3.0-receiver-synthetic`. Signature verification passed with the same debug
certificate SHA256 `942a934b187aad9a273eb64dc6bb46c77d73310a94978cffa4305145406caaa9`.

Explicit SM-L705F/API 37 update used `adb install -r --no-streaming` for app and
receiver AndroidTest APK; both returned Success. The installed base.apk SHA256
matches the artifact above. No uninstall was performed.

First instrument invocation returned exit 255 with no output. No passing result
is attributed to it. Read-only state checks showed neither an active
instrumentation nor the app process, and the runner was registered. A new
invocation with `am instrument -w -r -e class
org.desktop2fa.desktop.watch.presentation.PasswordConfirmationDeviceTest
org.desktop2fa.desktop.watch.test/androidx.test.runner.AndroidJUnitRunner`
passed **1/1 in 34.555 s**. It covered the production setup fields/Next/Done,
mismatch/no file, matching confirmation, cleared fields, Lock and real encrypted
unlock on the physical Watch in an isolated synthetic cache directory. Its
fixture cleanup completed. This is no LAN, pairing or transfer-save evidence.

The owner had explicitly authorized deletion of synthetic data and starting
from scratch. After the successful isolated test, device identity was checked
again, `pm clear org.desktop2fa.desktop.watch` returned Success and MainActivity
start succeeded. The unknown-password synthetic vault was removed; the owner
must now enter and confirm their own password locally. No owner's password was
read, requested, logged or entered by the agent. LAN consent must be granted
again after reset. One-account paired transfer and the remaining physical
transfer scenarios remain NOT RUN.
