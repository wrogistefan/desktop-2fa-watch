# Startup socket checks — 2026-11-30

Base `3d14996` on isolated `feature/watch-preflight-socket`. Only Watch's new
internal numeric-endpoint/startup socket classes and tests are added. No Desktop
source, KDF, crypto provider, storage/wire format, permission or receiver entry
point is changed. See [ownership/threat boundaries](../transfer/startup-socket-v1.md).

- Focused `:app:testDebugUnitTest --tests '*TransferStartupSocketTest'` passed.
- Final repository Wrapper command `.\gradlew.bat :app:testDebugUnitTest
  :app:assembleDebug --max-workers=2 --stacktrace` passed: 539 cases, no failures/
  errors, two optional Desktop-vault bridge skips; ordinary debug APK built.
- Nine new JVM cases cover canonical IPv4/port parsing without DNS, explicit
  binding before connect and no fallback after binder error, exact/coalesced
  startup-to-next-reader bytes, caller buffer ownership, 2048-byte bounds,
  unsigned/oversized/zero prefixes, truncated header/body EOF, fixed partial-read
  expiry, cancellation/selector wakeup, and old close after socket handoff.
  Peers use synthetic loopback bytes, not valid PAKE or real TLS records.

These are host SocketChannel tests, not actual Android Network.bindSocket,
Wi-Fi loss/permissions, NSD, paired Desktop or receiver acceptance. The mandatory
platform binder and root controller must still enforce the chosen Wi-Fi network,
session/UI tokens, code timing/manual-attempt budget and complete cleanup before
lease release. Socket close-failure fault injection and physical startup socket
checks were not run here. The inherited actual JNI/pump and isolated key-loss
results are recorded separately in the
[physical checkpoint](physical-transfer-pump-2026-11-30.md).
