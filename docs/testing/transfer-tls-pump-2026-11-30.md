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

## Physical pump check — PASS after harness correction

The owner reconnected the authorized SM-L705F (API 36, security patch
2026-07-05, `armeabi-v7a,armeabi`). Native debug app and test APK installation
with `adb install -r -t` succeeded without uninstalling or clearing app data.
Initial battery was 79%, temperature 32.8 C, not charging.

The first invocation failed at the test peer's application read: the client had
completed its own authentication while its Finished was still queued for the
server. The harness incorrectly treated client completion as server completion;
the product library correctly rejected pre-authentication server read. The test
now independently requires server `tlsStep == 1` before its application I/O.
No production cryptography, profile check, deadline or authentication gate changed.

The corrected native-enabled instrumented APK compiled and installed. The exact
test below passed 1/1 in 2.951 s: ten fresh synthetic PAKE/TLS pairs, fragmented
35 KiB frames and one 256 KiB body, bidirectional verification, stream disposal,
credential retention and reconnect reservation. Both roles run locally on the
Watch; this is not paired LAN or Android session/UI bridge acceptance. Raw local
reports (including the initial failure) are retained under ignored
`build/validation/`; the corrected test APK is retained as
`build/device-artifacts/tls-pump-native-androidTest-fixed.apk`.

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

The earlier direct-JNI Watch smoke remains separate evidence. Wi-Fi/routing/permissions, UI Lock/lifecycle,
paired Desktop and the previously incomplete Keystore/KDF investigation remain
NOT RUN here. This does not authorize enabling reception of real secrets.

The later isolated key-loss pass and final ADB disconnect are recorded in the
[physical checkpoint](physical-transfer-pump-2026-11-30.md); they do not establish
a full Keystore/KDF diagnosis or receiver/lifecycle acceptance.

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
