# Channel cleanup continuation — 2026-12-01

## Scope and threat boundary

The latest local baseline is `62ba841`, ahead of published main `cbaa778`.
The process cleanup owner existed, but `VaultTransferChannel` kept its reactor
private without exposing a close retry after failed transport closure. The
coordinator could observe failure but could not retry that exact retained owner.

Add worker-only `retryTransportClose` after the channel caller has been joined.
It rejects unfinished channels, retries only retained transport resources and
remembers confirmed success. It must not close the native credential: that
credential can already belong to a newer authenticated reconnect. The outer
coordinator remains responsible for stopping/joining workers, credential and
Wi-Fi cleanup, and the final root reservation acknowledgment.

No wire/storage format, KDF, permission, receiver entry point or session policy
changes. No migration or Desktop change is required. Ordinary builds stay offline.

## Verification

Commands run from `.worktrees/watch-receive-reservation`, using the repository
Wrapper, existing user Gradle cache and Android SDK (no dependency/version change).

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*VaultTransferChannelTest' `
  --tests '*TransferCleanupOwnerTest' :app:assembleDebug --stacktrace
```

Passed in 58 seconds: **14 cases, zero failures/errors/skips**, debug APK built.
Existing loopback cases now also verify that retry is denied while native work
is blocked and that repeated transport cleanup preserves a reconnect credential,
including after a new reconnect token is issued. The added composition case
adopts a joined channel plus a failed scripted credential close into a process
cleanup owner: failure keeps the actual root lease busy; explicit retry releases
it, permits a replacement and performs no storage write.

The baseline `62ba841` full JVM/debug build passed in 3m 43s: 577 cases,
zero failures/errors and two skips.
This is a baseline result, not the result for this change.

The ordinary APK guard passed:

```powershell
python native/poc/verify_android_poc.py app/build/outputs/apk/debug/app-debug.apk `
  --watch-app --without-native --offline
```

The first local verification invocations could not write the default Gradle
cache; retrying with the existing user cache and appropriate execution permission
resolved this without project configuration changes. The first APK guard
invocation lacked ANDROID_HOME; setting it to the existing SDK resolved that.

Full post-change command:

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug --stacktrace
```

Passed in 3m 36s: **578 cases, zero failures/errors, two skips**. The skips are
`symlinkedRecoveryPathsAreRejectedWithoutFollowingThem` (Windows symlink creation
unavailable) and `actualPinnedPythonRunsBothRoundTripDirections` (opt-in actual
Desktop bridge not enabled). This includes the crypto, storage, write-fault,
RFC 6238, fixture and transfer regressions in the ordinary JVM suite; it is not
a new actual Python-library execution or a device result.

`python tools/interop/verify_fixtures.py` passed: 22 artifact hashes, 23 cases
and both bounded-size recipes verified. Relative links in all five reviewed
documents and `git diff --check` passed.

## Limits

JVM loopback uses scripted native crypto and synthetic in-memory v2 storage.
It does not establish real JNI teardown failures, Android callback cleanup,
process death, paired Desktop/Wear behavior or the final transfer release gates.
No device test has been run for this continuation.
