# Receive attempt versus screen lifetime — 2026-12-01

## Change and compatibility

Preparing the receive UI exposed a lifetime mismatch: controller Stop closed the
entire externally supplied pairing-screen owner. That prevented another explicit
attempt in the same opening even with unused budget; a stale Stop could also
close the helper shared by a successor. Each attempt now destroys only its own
issued code. The screen owner closes the helper at actual screen disposal.
Single-use codes, the original three-minute cutoff and three-attempt maximum
remain unchanged; no failure refunds an already consumed attempt.

The internal controller API now takes a lazy native-API provider. It is invoked
off UI only after acquiring the root slot and validating/binding CHALLENGE; a
fresh local guard precedes code issuance. This allows runtime integration without
initializing the optional binding before root ownership. No wire/storage/KDF,
provider implementation, vault migration or Desktop change is involved. Only
internal call sites and synthetic tests change; existing stored users need no
migration and no receiver entry is added.

## Executed checks

Focused controller/code/bridge tests and debug build passed in 32 seconds:
24 cases, zero failures/errors/skips. The new composed loopback regression
fails an initial PAKE connection, explicitly starts another attempt with the same
screen helper, requires usedAttempts=2 and verifies that the old Stop leaves the
new display intact. Existing cases retain no automatic PAKE retry, Lock and
reconnect ownership, exact native creation counts and failed cleanup retention.
Invalid CHALLENGE never invokes the native provider.

Full `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
:app:assembleDebugAndroidTest --stacktrace` passed in 5m 53s: **594 cases,
zero failures/errors, two skips** (Windows symlink creation and opt-in actual
pinned Desktop bridge). App/test builds and the ordinary offline/no-native APK
guard passed. Relative documentation links and git diff --check passed.

## Limits

The composed cases use real JVM loopback sockets with scripted native crypto,
synthetic empty v2 storage and a real root reservation. They do not prove actual
JNI, device/IME/recreation, Android permissions or paired Desktop acceptance.
No device test has been run for this continuation.
