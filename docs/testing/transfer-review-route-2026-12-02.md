# Transfer review route (#105), 2026-12-02

Baseline: main d261d1f, after the internal review component (#104).

Follow-up physical execution and test-host corrections are recorded separately
in [physical review checks (#107)](transfer-review-physical-2026-12-02.md).
The NOT RUN statements below describe the original #105 verification checkpoint.

## Change and threat analysis

MainActivity selects only the bound owner's live REVIEW candidate in the explicit
experimental UI. Approval retains the exact candidate identity; Cancel/Back and
Lock also check that identity. Existing userAction and owner deadline/session
guards remain authoritative. A new candidate creates a fresh scroll state.
Session Lock/disposal clears the UI owner immediately. Logical owner close clears
only its own reference; a delayed close cannot remove a successor. Disconnection
and non-REVIEW protocol phases expose no review.

The principal risk is a queued callback acting on a replacement review. JVM
regressions exercise old Approve/Cancel/Lock after reconnect, immediate Lock,
local timeout, cancellation without saving and old cleanup after replacement.
No secrets are added to restored state, diagnostics or transport arguments.
This changes no crypto, wire, vault, KDF, TOTP or Desktop contract and requires
no migration. No receive entry, discovery, network permission or receiver
activation is added. Ordinary builds remain offline. Root cleanup/reservation
rules are unchanged; clearing the UI owner does not acknowledge physical closure.

## Verification

- Wrapper: `./gradlew.bat --gradle-user-home C:/Users/lukas/.gradle :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest --stacktrace`.
  Passed: 609 JVM cases, zero failures/errors, two expected skips (Windows
  symlink creation and opt-in actual pinned Python bridge); both APKs built.
  Hosted Android CI supplies the actual pinned Python bridge check.
- Ordinary APK guard: `python native/poc/verify_android_poc.py app/build/outputs/apk/debug/app-debug.apk --watch-app --without-native --offline` passed.
- `git diff --check` passed.
- `adb devices`: no attached device/emulator. The new synthetic
  TransferReviewRouteDeviceTest exercises the actual route and local approval
  with disposable encrypted v2 storage and a local protocol peer. It uses no
  socket/JNI or user data. Instrumented execution: **NOT RUN**.
- Physical round-screen/Back/lifecycle, Android JNI/radio/permissions and paired
  Desktop T0–T12 acceptance: **NOT RUN** by this change.

Initial sandbox build could not write the default Gradle wrapper lock directory;
the build uses the existing user Gradle cache under the approved execution.
The first APK verifier invocation lacked ANDROID_HOME; setting the existing SDK
path allowed the verifier to pass. Neither failed invocation is a passing check.

## Kilo accounting

The initial a894766 review suggested checking `review === candidate` directly in
approve(), consistently with Cancel/Lock. Accepted: the owner now rejects a stale
approval at that boundary as well as in the existing protocol/storage checks.
The reconnect regression exercises stale Approve/Cancel/Lock together and verifies
that the fresh candidate remains current without a write. Re-review and exact-head
CI must pass before merge; a green Kilo check alone is not an empty findings list.

After this one-condition change, the Wrapper command above with
`--tests org.desktop2fa.desktop.watch.presentation.VaultTransferOwnerTest` passed:
27 focused cases, zero failures/errors/skips, both APK tasks passed. The ordinary
APK offline/no-native guard passed again. The 609-case result above precedes this
Kilo adjustment; hosted exact-head CI must run the full suite including the actual
pinned Python bridge.
