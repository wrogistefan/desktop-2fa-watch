# TLS frame/socket worker checks — 2026-11-30

Base: local native owner `6ebb014`. No Desktop repository code, shared native
source, ABI, BoringSSL pin, vault format, KDF or Android permission is changed.
The receiver remains disconnected from the app UI and real user data.
See [worker contract and threat boundaries](../transfer/tls-pump-v1.md).

## Executed checks

- Initial focused framing/socket JVM tests passed. The initial full repository
  command `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug --stacktrace`
  passed: 516 cases, zero failures/errors, two optional Desktop-vault bridge skips.
  This initial run predates the final timeout/cancellation regressions.
- Final `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
  :app:assembleDebugAndroidTest -Pd2faTransferNative=false --max-workers=2
  --stacktrace` passed on the final sources: 518 cases, no failures/errors, two
  optional Desktop-vault bridge skips. Ordinary APK packaging/offline verification
  passed after turning native packaging off.
- `.\gradlew.bat :app:assembleDebugAndroidTest --stacktrace` passed for the
  ordinary native-disabled test APK. This is compilation, not device execution.
- Native-enabled app and test APK assembly passed for all three configured ABIs
  using the existing clean pinned BoringSSL checkout and test API disabled:
  `.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest
  -Pd2faTransferNative=true -Pd2faBoringSSLSource=<clean pinned checkout>
  --max-workers=2 --stacktrace`. Product identity, three-ABI library/notices,
  offline permissions and private/non-test exports passed verification. Final
  native APKs are retained locally under ignored `build/device-artifacts/`.
  A build process was interrupted around the tool-permission transition; only
  the successful resumed/final builds are counted.
- The versioned host harness compiled and ran with the same production Linux
  library and Temurin 17 identified in the
  [native-owner report](transfer-native-channel-2026-11-30.md). It passed 100
  actual JNI handshakes/reconnects, fragmented 35 KiB frame exchange, a real
  loopback SocketChannel/reactor round trip and final fatal tamper rejection.
  This reuses an existing non-test native build; no new upstream or sanitizer
  result is inferred.
  The final-source host JAR was rebuilt and the same actual JNI checks passed
  again after adding the completed-frame callback used by the session bridge.
- Both changed workflows parse as YAML. Native host checks include the actual
  pump/reactor sources and are triggered by their changes. Optional Android CI
  now compiles the instrumented tests in both packaging modes. Hosted CI has not
  run for this local branch.

Scripted native-port cases cover fragmentation/coalescing, invalid lengths before
allocation, 256 KiB bounds, fixed deadlines despite partial-byte trickling,
owned buffers, native write retry, bounded output without active retry, stale
channel isolation and final expiry cleanup. Loopback tests separately cover
actual partial socket I/O, rejected handoff, bounded queues, timeout, selector
wakeup and joined coroutine cancellation. These are not real crypto tests.

## Prepared device check — NOT RUN

`NativeTransferPumpDeviceTest` is explicitly opt-in and uses the production JNI
binding reflectively, keeping ordinary test packaging native-disabled. It runs
ten fresh synthetic PAKE/TLS pairs with fragmented framed round trips (including
the maximum body size), then checks stream disposal, credential retention and
reconnect reservation. Both roles run on one Watch; no socket, vault, account,
test-key API or real credential is opened.

After installing the native-enabled debug app and test APK on the authorized
test Watch:

```powershell
adb shell am instrument -w -r -e class org.desktop2fa.desktop.watch.transfer.NativeTransferPumpDeviceTest -e d2faNativePump synthetic org.desktop2fa.desktop.watch.test/androidx.test.runner.AndroidJUnitRunner
```

The earlier direct-JNI Watch smoke is not a result for the new pump. Actual
32-bit ARM pump/runtime composition, Wi-Fi/routing/permissions, UI Lock/lifecycle,
paired Desktop and the previously incomplete Keystore/KDF investigation remain
NOT RUN here. This does not authorize enabling reception of real secrets.

## PR #84 review follow-up — 2026-12-01

Review requested clarification of input backpressure, wire queue limits, failure
cleanup and timing/cancellation contracts. The pending-write exception in
canReceiveNetwork is necessary for TLS WANT_READ; native core.cc d2fa_tls_feed
separately caps the input BIO at 65536 bytes, with existing native core tests.
Eight chunks is the hard wire-drain cap; application writes stop at six to
reserve two slots. These limits and behavior are unchanged and now explicit.

Pump fail now disposes channel buffers in finally even if native close propagates
a fatal VM/provider Error. It does not catch all Throwable values or pretend
that the process recovered. A synthetic fatal-provider regression checks error
propagation and clearing of a borrowed wire buffer. Monotonic millisecond units,
empty-read wakeups, failed-disconnect fail-closed behavior and cancellation before
selector creation are documented in code.

Command `.\gradlew.bat :app:testDebugUnitTest --tests '*TransferTlsPumpTest'
--tests '*TransferSocketReactorTest' :app:assembleDebug --stacktrace` passed:
19 cases, zero failures/errors/skips; fresh worktree build completed in 3m 34s.
The ordinary offline/no-native APK guard and git diff --check passed. Hosted CI
for this new review commit remains pending; no new native/device result is claimed.
