# PAKE_B first-byte deadline — 2026-12-01

## Scope and compatibility

Continuation from local `6260d67`. Before controller integration, the generic
startup reader could use one long absolute cutoff for PAKE_B. That alone cannot
distinguish waiting for Desktop code entry from a response that has already
started. Starting the native 15-second clock only after reading the full frame
would also give slow header/body delivery a separate budget.

The new pairing-specific reader waits up to the caller's original code/session
cutoff for the first prefix byte, then allows at most 15 seconds to complete the
frame. It returns the local observation alongside the owned payload. Native
`pakeB` accepts that observation and uses it for the same remaining PAKE/TLS
cutoff, including checks before/after blocking native work.

This is a local observation, not a peer timestamp or knowledge of Desktop code
submission. An eventual controller must pass it through without renewal, retain
the original code/session deadlines, clear the owned payload and preserve Lock
priority. The old immediate-processing native call remains source-compatible
for existing in-memory harnesses. No wire/storage/KDF/provider/permission change,
migration, Desktop edit or receiver entry point is introduced.

## Verification

Initial focused command passed (39 cases, no failures/errors/skips), before
the final additional slow-native-PAKE case and shared WAIT_PAKE_B cutoff check:

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*TransferStartupSocketTest' `
  --tests '*TransferNativeChannelTest' --tests '*VaultTransferChannelTest' `
  :app:assembleDebug --stacktrace
```

New cases cover exact PAKE_B/TLS handoff and a redacted frame wrapper, incomplete
prefix timeout after 15 seconds despite a three-minute outer cutoff, original
code expiry without any incoming byte, controlled first-byte/native/TLS timing,
expired/future/pre-code observations and slow native PAKE reaching the cutoff
before TLS can start. Native test inputs are synthetic and use a fake API.

The ordinary APK packaging guard passed:

```powershell
python native/poc/verify_android_poc.py app/build/outputs/apk/debug/app-debug.apk `
  --watch-app --without-native --offline
```

Relative links in all five reviewed documents and `git diff --check` passed.
Full final-version command passed in 4m 23s:

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug --stacktrace
```

**584 cases, zero failures/errors, two skips**. The skips are the unavailable
Windows symlink-creation case and the opt-in actual pinned Desktop bridge.
The final suite includes all six new cases plus the existing crypto, storage,
write-fault, compatibility-fixture, RFC 6238, session and transfer regressions.
This is not a new actual Python-library execution or device result.

## Limits

Socket cases use JVM loopback and public synthetic marker bytes. Native cases
use a scripted API and controlled monotonic time. This is not real JNI, device,
paired Desktop or complete receiver acceptance; no device run was performed.
