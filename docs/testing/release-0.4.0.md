# 0.4.0 pre-release preparation — 2026-12-30

**Post-release owner finding (2026-12-31):** the Samsung keyboard stopped at one
character in service/account names. The eight checks below covered flags and
layout but missed text continuity. A new input-connection regression fails on
0.4.0's cleared initial context. See the [0.4.1 follow-up](release-0.4.1.md).
The original 0.4.0 artifacts/hashes remain unchanged; this finding is not hidden
by relabeling the earlier tests.

Status: local verification complete; final-head CI/review is the merge gate. This report must not be read as real-secret
acceptance. The owner approved the visual proposal, synthetic-only GitHub
pre-release, and the three Kilo dispositions for PR #112. PR #112 was squash
merged as `0fa6f6909df6b1cc27b7b9ad9dbc7b8810544d6c`.

## Scope and compatibility

Native Compose implementation of the approved graphite/blue visual direction:
shared theme and pill actions, account typography/countdown track, read-only
detail, shape-aware scrolling, operation progress, review and manual receive.
The exact ecosystem PNG is used in the launcher, splash and app headers:
SHA256 `1d0ae987862d2439c1c375ee23338b34e991b906b206d3641c08b5714b29b04c`.
No image was redrawn. Android launcher masks and XML insets size the original.
The old shield monochrome layer is removed; no replacement monochrome artwork
is claimed. Historical screenshots in the README are labeled as historical.

Version code 5; version 0.4.0; receiver suffix `-receiver-synthetic`.
No protocol, native source, crypto/KDF, vault codec, attempt limit or receipt/save
semantics change is included in this visual implementation. Account detail is
read-only, guarded by the same Activity action/lifecycle checks; its navigation
state is composition-local, not persisted in saved state.

Earlier physical transfers belong to commit
`8882bf5191a3808a8ad40f66ad8e6bfd7c999b6a`, not the visual update. See
[paired evidence](paired-transfer-attempt-2026-12-30.md): one-account confirmed
save and later persistence; owner-reported 50-account transfer with 49 added and
1 skipped. Termination errors on both applications remain unresolved. No
unperformed decline, loss/status-recovery or full per-entry validation is PASS.

## Local checks so far

Environment: repository Wrapper 9.6.0; launcher JBR 17.0.14; repository daemon
criteria select the installed Android Studio Java 25. SDK 37, NDK 28.2.13676358,
CMake 3.22.1. Native build points to the pinned BoringSSL checkout
`594a44291086dcc7cef06cabec4c0b47afd674c0` (verified with `git rev-parse HEAD`).

- `:app:compileDebugKotlin --offline --stacktrace`: PASS for the first native UI
  pass; further detail/compact-header edits require the final build below.
- Initial `testDebugUnitTest assembleDebug lintDebug --offline` could not resolve
  missing desktop/jvmstubs lint dependencies. Retried with network access.
- `:app:testDebugUnitTest :app:assembleDebug :app:lintDebug --stacktrace`:
  debug APK assembled; JVM 637 tests, 1 failure, 2 skips. Failure:
  `VaultReceiveControllerTest.authenticatedSessionSurvivesFormerPairingCodeDeadline`,
  `Synthetic peer EOF`. This run overlapped the first all-ABI native build and
  severe local memory pressure; elapsed 28m42s. The serial repeat below passed;
  the initial cause is not established by the overlap alone.
- `lintDebug`: FAILED, 56 errors / 22 warnings / 2 hints. Reported error
  categories are existing Activity Result fragment-version checks, existing
  `dispatchKeyEvent` restricted-API checks, and test IME `MissingSuperCall`.
  No dependency upgrade, global suppression or lint baseline was added to hide
  them. Full lint remains an explicit limitation, separate from CI's required
  checks.
- Serial `:app:testDebugUnitTest :app:assembleDebug --max-workers=2 --stacktrace`:
  PASS in 3m52s, 637 tests / 0 failures / 2 expected skips. This was before the
  additional local-input policy regression; current-head CI and that regression
  are checked separately below.
- All-ABI `:app:assembleReceiverDebug :app:assembleReceiverDebugAndroidTest`
  with both opt-in properties and pinned source: PASS in 35m03s on the initial
  full native build; subsequent current UI builds passed incrementally.
- Packaging verifier: receiverDebug `--watch-app --receiver-debug` PASS; ordinary
  debug `--watch-app --without-native --offline` PASS. Receiver identity is
  `2FA Receiver SYNTHETIC`, version `0.4.0-receiver-synthetic`, all three expected
  ABIs. Ordinary debug is offline and has no receiver native library.
- First native visual fixture attempts failed before UI because receiverDebug
  does not inherit debugImplementation's generic test Activity and has its own
  manifest. A dedicated non-exported no-storage `SyntheticVisualActivity` is
  declared in both debug manifests. Corrected initial visual run: 2/2 PASS
  in 8.063s. Follow-up uses the actual shared account-card component, including
  one-line numeral bounds at 130% text, and reruns the experience regressions.
- GitHub Android build and optional-native packaging passed for `db3bc5c`.
  Kilo reported 2 warnings / 1 suggestion; see the
  [individual dispositions](kilo-0.4.0.md). Final-head review/CI remains pending.

## Final local evidence — 2026-12-31

- Full JVM and ordinary APK command: `./gradlew.bat --gradle-user-home
  C:/Users/lukas/.gradle --max-workers=2 :app:testDebugUnitTest :app:assembleDebug
  --stacktrace`: PASS in 4m11s, **638 tests / 0 failures / 2 expected skips**.
- Receiver build command: `./gradlew.bat --gradle-user-home C:/Users/lukas/.gradle
  --max-workers=2 :app:assembleReceiverDebug :app:assembleReceiverDebugAndroidTest
  -Pd2faTransferReceiver=true -Pd2faTransferNative=true
  -Pd2faBoringSSLSource=C:/Users/lukas/AndroidStudioProjects/desktop-2fa-watch/.worktrees/transfer-v03/build/transfer-poc/boringssl
  --stacktrace`: PASS. Final build log: `build/release-review/release-candidate-build.log`.
- Final combined Android run: **8/8 PASS**, 203.108 seconds, SM-L705F/API 37.
  Classes: `ManualAccountKeyboardDeviceTest` (2), `WatchDesignDeviceTest` (2),
  `ReceiverExperienceDeviceTest` (4). Raw report copied from
  `/data/local/tmp/d2fa-040-release-candidate.txt` to the ignored review directory.
  No real vault reads, generated TOTP, pairing, sockets or native transfer were
  involved. Experience tests use isolated empty encrypted fixtures and assert
  unchanged encrypted file bytes after completion.
- Keyboard tests inspect actual input-connection flags for all three steps and
  window-root Autofill exclusion; the visible-key mode has direct flag coverage.
  The first combined run was 7/8: Compose re-enabled Autofill on its inner view.
  Root exclusion fixed this; the next input/layout run was 4/4, followed by the
  final combined 8/8 above. An earlier activation regression needed a test-clock
  `waitForIdle()` before polling the Android window flag; it is now included in
  the successful combined run. Earlier failures are not relabeled PASS.
- Numeral layout: 16 controlled combinations, density 1/2, round/square,
  text 100/130%, 6/8 fixed digits. Actual text-layout overflow and one-line bounds
  are checked. This is not a physical square-watch or full accessibility audit.
- Real window flag coverage includes 45 seconds of active receive fixture,
  v2 activation confirmation/decline and idle expiry. Lock/departure and secure
  device-lock conditions retain the documented limits. Power/lock/time ports are
  simulated where described by the test; no additional real paired transfer is
  claimed for this visual build.
- Both final packaging verifier invocations PASS. APK signatures verified with
  SDK 36.0.0 `apksigner`; the installed candidate's SHA256 was checked when ADB
  lost its install result, avoiding a blind reinstall. Final updates report Success.
- Final `:app:assembleDebug :app:lintDebug --stacktrace`: APK builds; lint still
  FAILS on the same **56 errors / 22 warnings / 2 hints** described above.
  A scoped `WearPasswordInput` suppression applies only to the literal-entry
  helper's labels/Base32-key variations, with its sign-in-heuristic rationale.
  No global suppression, baseline or API-check suppression is added. No NewApi
  finding is present. Android 11 execution remains unperformed.

## Candidate artifact identities

Paths are relative to the isolated `.worktrees/release-0.4.0` worktree.

| Variant | APK path | SHA256 |
| --- | --- | --- |
| receiverDebug, synthetic-only | `app/build/outputs/apk/receiverDebug/app-receiverDebug.apk` | `51789da451ea942fb2b3a10b173c80c1a40d19a61b3032ee4de5b1eefaf10569` |
| ordinary debug, offline verification only | `app/build/outputs/apk/debug/app-debug.apk` | `109b504a8763cda856cdef7b4c6e8f2ae814eb6667075000d685fe7f8d233c5b` |

Only the receiver is selected for the experimental GitHub pre-release asset.
The exact final merge/tag commit and final CI/review run links are recorded in
the release's `BUILD-INFO.json`, alongside checksums; source is identified by the
`v0.4.0` tag. The publication step must verify that the tagged source produces
the same receiver hash above. Earlier intermediate hashes are not release identities.

Local raw build logs and reports are under ignored `build/release-review/` and
`app/build/`; they contain fixed operation/test diagnostics, not pairing codes,
passwords, otpauth URIs or TOTP values from the user's vault.

## Device and publication

ADB identified the single paired Samsung SM-L705F, subsequently at
192.168.1.94:40131 (earlier :41147).
An earlier port supplied by the owner timed out; mDNS identified the new port
using the same paired service identity. No vault reset or uninstall was performed.
The installed version-code-4 APK was pulled without reading vault data. Its
certificate matches the candidate: SHA256
`942a934b187aad9a273eb64dc6bb46c77d73310a94978cffa4305145406caaa9`
(Android Debug). `adb install -r --no-streaming` succeeded, retaining data;
Android reports version code 5 and `0.4.0-receiver-synthetic`. Later UI fixture
updates also used in-place installation. The owner must still confirm their
existing 50 entries after manually unlocking; instrumentation never reads them.

Only a synthetic test pre-release is authorized. The website update follows
completion of Watch; Cloudflare production deployment remains manual by the owner.
Termination-error follow-up is tracked in
[#114](https://github.com/wrogistefan/desktop-2fa-watch/issues/114). #111 closed
with route integration; neither that closure nor this report closes the remaining
paired/security/platform gates or authorizes real-secret use.
