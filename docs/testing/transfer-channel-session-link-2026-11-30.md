# Channel/session link checks — 2026-11-30

Dependency: local TLS/socket worker `2ddd5db`. Changes are restricted to Watch
internal orchestration and protocol timing. No Desktop source, storage format,
KDF, Android permission or receiver entry point is changed.

## Threat and compatibility analysis

The bridge must preserve full-TLS gating, bounded ownership, exact local consent,
Lock priority, stale-session rejection and lease retention on cleanup failure.
UI dispatch latency must not silently renew the peer read budget. Conversely,
heartbeat wakeups must not shorten a thirty-second REVIEW read budget. Only
trusted local monotonic timestamps enter the protocol; no new wire field exists.
Existing no-argument calls retain their behavior through default timestamps.

Terminal metadata must be sent before normal closure without weakening Lock.
The observer remains alive until transport acknowledgment so that session
invalidation still interrupts a final response. JNI close is not proof of erasure
of every provider/JVM/OS copy. Native lifecycle/credential expiry and actual
resource cleanup remain separately enforced by the native/transport owners.

## Executed checks

- Focused command `.\gradlew.bat :app:testDebugUnitTest --tests
  '*VaultTransferChannelTest' --tests '*TransferProtocolTest' --tests
  '*VaultTransferOwnerTest' :app:assembleDebug --max-workers=2 --stacktrace`
  passed: 44 tests, no failures/errors/skips, and ordinary debug APK built.
  An initial test-helper compilation used Android's Buffer-returning `flip`
  fluently; splitting the operation corrected the test helper before execution.
- Six channel tests use real loopback SocketChannels, the actual protocol/session
  and synthetic in-memory storage with a scripted native port. They cover
  OFFER→REVIEW→local approval→durable RESULT, final error flush before close,
  immediate session hiding during a blocked native write, idle/pre-dispatch
  cancellation and reported JNI cleanup failure without lease release.
- Protocol/owner regressions cover transport timestamps, delayed dispatch,
  future/out-of-order observations, independent heartbeat/read deadlines, stale
  CloseChannel removal and Lock during terminal flush. Existing receipt,
  cancellation/save-boundary, duplicate/conflict and lease tests remain included.
- Full `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebugAndroidTest
  --max-workers=2 --stacktrace` passed: 530 cases, no failures/errors, two optional
  Desktop-vault bridge skips. The ordinary APK packaging/offline guard passed.
  This run preceded the final additional Stop checks after blocking native work.
- After that focused correction, the final command ran all seven relevant test
  classes (`VaultTransferChannelTest`, `TransferProtocolTest`,
  `VaultTransferOwnerTest`, `TransferSocketReactorTest`, `TransferTlsPumpTest`,
  `TransferNativeChannelTest`, `TransferPreflightTest`) and both ordinary APK
  builds: 88 cases, no failures/errors/skips; app/test builds and offline/no-native
  packaging guard passed. The blocked-write/Lock case now also requires EOF with
  no HELLO bytes after the explicit nonblocking stop signal.
- Final real-JNI host harness rebuilt from this worktree and passed 100 actual
  handshakes/reconnects, fragmented frames, loopback socket exchange and fatal
  altered-record rejection with the existing production Linux library. This
  exercises the final pump/reactor sources, not the Android session/UI bridge.
- Relative documentation links and `git diff --check` passed. ADB reported no
  connected device; the prepared optional physical pump test remains NOT RUN.

These scripted crypto/in-memory storage cases are not actual JNI, cryptographic
or physical durability evidence. The inherited real-JNI host pump/socket results
are recorded separately in the [worker report](transfer-tls-pump-2026-11-30.md).
Actual Android bridge lifecycle, Wi-Fi/routing/permissions, paired Desktop and
previous incomplete Keystore/KDF diagnosis remain NOT RUN for this change.
No complete receiver or real-secret reception acceptance is claimed.

## PR #85 review follow-up — 2026-12-01

If setup/child failure prevents assigning a reactor result, the joined bridge now
explicitly retries reactor transport closure before native closure. This covers
error paths after a reactor has been retained, without interpreting a missing
result as successful cleanup. Authentication is accepted only after the UI
network guard returns true and the protocol owner remains open.

The protocol is intentionally UI-serialized, including timestamp observations;
I/O workers never call its transitions directly. The root observer intentionally
remains until physical acknowledgment, because a later Lock must interrupt
terminal output. Canceling it immediately on EndSession would remove that guard.
Those contracts are now explicit in code.

Focused command `.\gradlew.bat :app:testDebugUnitTest --tests
'*VaultTransferChannelTest' --tests '*VaultTransferOwnerTest' --tests
'*TransferProtocolTest' :app:assembleDebug --stacktrace` passed: 46 cases,
zero failures/errors/skips, fresh worktree build in 2m 16s. Added cases exercise
a guard that rejects after invoking its action and a throwing UI guard; the
socket/native context must be closed before failure reaches the caller.
The ordinary offline/no-native APK guard and git diff --check passed.
Hosted exact-head CI remains required; no new JNI/device result is claimed.
