# Private receiver usability and session test policy — 2026-12-30

## Owner scope and decisions

After the first successful one-account paired transfer, the owner requested
screen-timeout prevention during transfer and animated feedback for expensive
vault work. They explicitly selected **15 minutes after last local input** for
the private test receiver, with RAM-only retention across screen-off on a device
with secure system locking, and agreed that active transfer uses its existing
bounded protocol deadlines instead of requiring artificial taps. A production
session preference/wrist-authentication design remains undecided.

Local branch: `feature/receiver-progress-screen`, based on password-confirmation
commit `e2fe7f8517b7d3ba061e993a50e8a84f975df7cf`. No push, public PR, merge,
release or Desktop source change is part of this follow-up. Earlier preparation
reports and the owner's main-checkout changes remain preserved.

## Implementation and threat analysis

- Fixed, non-secret operation descriptions and an indeterminate animated ring
  cover startup, create/unlock, recovery, account saves, v2 activation, incoming
  account checks, status queries and transfer saves. There is no estimated
  percentage/time, artificial KDF weakening, new logging or changed save result.
  Lock and Stop remain available with the warning that an already-started write
  cannot be undone. Progress state clears on Lock/disposal/errors/completion.
- The visible manual form/active attempt and visible vault work request
  FLAG_KEEP_SCREEN_ON. It is removed at terminal/closed states, Lock, onStop and
  composition disposal. There is no wake lock, fake input, service or background
  receiver. Manual power-off and system/device lock can still stop receiving.
- Only receiverDebug uses a 15-minute local idle policy. An idle writable main
  vault may remain in the existing Activity's RAM across display sleep when a
  secure system lock is configured and Android reports authentication-unlocked.
  Drafts, recovery, pending work and receive views do not qualify. UI generation
  rotates on suspension to reject queued callbacks; the old deadline is retained
  and elapsed sleep counts. Expiry is checked while dark and on wake/input.
- Manual Lock, interactive departure, observed authentication lock, loss of secure
  device lock, Activity recreation and process death require manual password
  entry. No password/key, endpoint, code or consent is saved for reopening.
  Ordinary debug/release retain screen-off/stop/60-second session locking.
- Active attempts suspend only generic inactivity; they never renew local input
  via packets or alter startup/pairing/TLS/review/reconnect/total deadlines or
  attempt budgets. On termination the original idle deadline applies immediately.
- A pre-composition device-unavailable event has no decrypted session to clear;
  it no longer queues credential cleanup ahead of initial startup inspection.
  Startup itself still clears legacy preferences and inspects storage normally.
  No existing-file error authorizes setup or replacement.

This temporary synthetic-test choice keeps decrypted data and the session
password in RAM longer. Android lock state checks do not independently establish
wrist presence or guarantee observing a lock/unlock cycle while the app/CPU is
suspended. The protected device-lock callback is not requested; see
[Android KeyguardManager](https://developer.android.com/reference/android/app/KeyguardManager#addDeviceLockedStateListener(java.util.concurrent.Executor,%20android.app.KeyguardManager.DeviceLockedStateListener)).
It is not a hardware-backed authentication-per-use guarantee or real-secret
acceptance. JVM/Compose copy erasure remains unguaranteed. The
[window flag](https://developer.android.com/reference/android/view/WindowManager.LayoutParams#FLAG_KEEP_SCREEN_ON)
requests a visible screen, not continuous background execution.

No protocol, native core, KDF, crypto, vault v1/v2 layout, migration, backup or
Desktop API change. Existing vaults keep their password and require no migration;
returning to ordinary builds restores their stricter session policy.

## Verification record

Focused Wrapper regression and debug/test APK build passed in 1m 50s before
the final device-start/dark-expiry refinements. The first complete Wrapper check
and debug/test APK build passed in 9m 1s; final checks are recorded below.

The first receiver/test APK build passed in 1m 55s. Receiver and ordinary
offline/no-native packaging guards passed, as did signature verification with
the unchanged local debug certificate. Explicit SM-L705F/API 37 in-place app and
test APK updates returned Success. No vault data was cleared.

First instrument series: ADB result channel ended without a final aggregate;
read-only checks showed that the instrument runner continued. Filtered TestRunner
events and exception classes showed failures, including ActivityScenario launch
RuntimeException/DeadObjectException and startup-state wait failures. This series
is **not PASS**. A launch-readiness wait and fixed non-secret test-stage diagnostics
were added. Source review also corrected deferred pre-composition Lock/startup
ordering and expiry while a retained session remains dark. The final receiver
and tests are rebuilt before repetition; no two instrument runs overlap.

ReceiverExperienceDeviceTest uses disposable empty encrypted v2 cache fixtures,
never the owner's vault. Its controlled power/secure-lock overrides test UI
lifecycle/guards without changing the device PIN. The separate active-attempt
case uses real wall time/display with a fake transport and no pairing code,
socket/JNI, accounts or approval. These checks do not constitute a repeated
Desktop paired transfer or an OEM wrist-removal/security certification.

## Final source, artifact and checks

Source commit: `8882bf5191a3808a8ad40f66ad8e6bfd7c999b6a`, local branch
`feature/receiver-progress-screen`. No final-head GitHub CI/Kilo result is
claimed: this branch was not pushed or opened as a public PR.

APK variant: **receiverDebug**, package `org.desktop2fa.desktop.watch`,
versionCode 4, `0.3.0-receiver-synthetic`.
Path:
`C:\Users\lukas\AndroidStudioProjects\desktop-2fa-watch\.worktrees\transfer-review-routing\app\build\outputs\apk\receiverDebug\app-receiverDebug.apk`.
SHA256: `b1786ce7ffc8f4e5610420fb1feba4b42daf969abd129fb179946a211e9347cf`.
`sha256sum` of the installed base.apk matched that exact hash. Final signature
verification passed with unchanged certificate SHA256
`942a934b187aad9a273eb64dc6bb46c77d73310a94978cffa4305145406caaa9`.

Native source/toolchain remains the earlier clean pinned BoringSSL
`594a44291086dcc7cef06cabec4c0b47afd674c0`, SDK 37, NDK 28.2.13676358,
CMake 3.22.1, all three packaged ABIs and D2FA_TEST_API OFF. No native file was
changed by this branch. Wrapper launch used local JBR 17 and
`--gradle-user-home C:/Users/lukas/.gradle`; repository daemon criteria select
Java 25, unlike CI's JDK 17 setup.

Commands (from the receiver worktree):

```powershell
.\gradlew.bat --gradle-user-home C:/Users/lukas/.gradle :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest --stacktrace
.\gradlew.bat --gradle-user-home C:/Users/lukas/.gradle :app:assembleReceiverDebug :app:assembleReceiverDebugAndroidTest -Pd2faTransferReceiver=true -Pd2faTransferNative=true -Pd2faBoringSSLSource=C:/Users/lukas/AndroidStudioProjects/desktop-2fa-watch/.worktrees/transfer-v03/build/transfer-poc/boringssl --stacktrace
.\gradlew.bat --gradle-user-home C:/Users/lukas/.gradle :app:testDebugUnitTest --tests '*SessionLockPolicyTest' --tests '*VaultSessionTest' --tests '*ManualReceiveSessionTest' :app:assembleDebug :app:assembleDebugAndroidTest --stacktrace
python native/poc/verify_android_poc.py app/build/outputs/apk/receiverDebug/app-receiverDebug.apk --watch-app --receiver-debug
python native/poc/verify_android_poc.py app/build/outputs/apk/debug/app-debug.apk --watch-app --without-native --offline
```

- Complete Wrapper regression after start/dark-expiry refinements: **637 cases,
  zero failures/errors, two expected skips**, BUILD SUCCESSFUL in 5m 31s.
  Skips: Windows symlink and opt-in actual pinned Python bridge, not executed.
- After the final small SPLASH screen-on addition, final exact-source focused
  JVM regression passed **44/44**, no skips, and ordinary debug/AndroidTest APK
  builds passed in 11s. The full crypto/data regression was not repeated for
  that UI-only flag addition; no data/crypto source changed after the full run.
- Final receiver/test builds and compilation passed, including the final test
  harness updates (28s receiver rebuild and 5s test-only rebuilds).
- Final receiver/native-export/permission/notices guard and ordinary
  offline/no-native guard passed. `git diff --check` and new-report whitespace
  review passed. Default app was not installed over the receiver.

## Final device tests and earlier failures

Final instrument series: **3/3 PASS, 164.631 s**, SM-L705F/API 37. The owner
confirmed the Watch was awake and system-unlocked before this series. Fixed test
diagnostics also reported secure device locking configured. No device PIN,
timeout, charging, Wi-Fi or other global setting was changed.

1. Active fake receive requested the real visible-window flag and kept the
   physical display interactive for 45 wall-clock seconds without input. A
   controlled elapsed-time jump showed generic inactivity suspended while active
   and enforced on ending, without packet-based renewal.
2. With controlled power/authentication ports, an idle main vault survived
   simulated screen-off with a rotated UI token; elapsed time beyond 60 seconds
   did not lock the receiver test session. Its 15-minute expiry, expiry while
   still dark, interactive departure and observed authentication lock closed
   it. This is guard/lifecycle evidence, not actual wrist-removal certification.
3. During blocked real unlock I/O, the operation label and indeterminate progress
   semantics were visible. Lock cleared progress authority and screen ownership
   before I/O returned; late completion did not reopen the vault.

Every completed case asserted the synthetic encrypted file's bytes unchanged
and cleaned its own fixture. The owner's main vault was never used by tests.
Final test output is saved locally in
`build/receiver-experience-results/d2fa-experience-run6.txt`.

Earlier series are not passes. Series 2–4 produced incomplete reports and were
stopped when the ADB/result connection or startup/preparation stalled. Series 5
failed the screen-flag wait because the empty Compose rule had not advanced UI
frames after the programmatic connect. Corrections were confined to the harness:
explicit wake-on-launch, costly fixture creation after a visible window, a
fixture-only screen flag removed before real assertions, Compose synchronization
around state changes, and detached execution with results retained on device.
Only fixed stage/boolean diagnostics were logged; no pairing or TOTP display was
used. Earlier partial/failing output is preserved under the same local results
directory. No earlier failure is relabeled PASS by the successful final run.

After completion, the real MainActivity start request succeeded. The owner must
manually unlock the preserved main vault once after the update/process restart.
No data clear, uninstall, vault reset or real-account inspection was performed.

The previous one-account paired success belongs to the earlier artifact.
After the final update, the owner confirmed that the main vault unlocked
successfully and the original transferred entry remained present. This records
owner-observed persistence across update/restart/unlock, without agent inspection
of account data. A paired transfer result must not be inferred from the local
usability tests. Subsequently the owner explicitly reported a successful
50-account physical transfer: 49 added, one skipped; the supplied Desktop image
shows that confirmed-save count. This is separate owner/screenshot evidence on
the installed usability build. Both sides reportedly show terminal errors;
connection/resource cleanup remains unresolved. Full per-entry validation,
50-entry persistence after reopen, rejection and controlled recovery remain
unverified; see the [paired-attempt record](paired-transfer-attempt-2026-12-30.md).
