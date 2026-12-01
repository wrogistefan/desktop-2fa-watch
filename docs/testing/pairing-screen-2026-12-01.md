# Pairing-screen owner — 2026-12-01

Executed on Windows using the repository Gradle Wrapper:

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*TransferPairingScreenTest' `
  --tests '*TransferNativeChannelTest' --tests '*TransferPreflightTest' `
  :app:assembleDebug --stacktrace
```

**Passed: 33 cases, zero failures/errors/skips**, including seven new pairing
tests. Cases cover leading zeros, grouping and owned copies, fixed expiration,
one-time consumption, three-attempt exhaustion, non-secret count restoration,
duplicate issue, stale destruction, reversed time/overflow and RNG failure
without weak fallback. Synthetic deterministic SecureRandom subclasses are
restricted to tests; no real code or vault is inspected.

The rebuilt ordinary APK passed `verify_android_poc.py --watch-app
--without-native --offline`. The immediately preceding receiver-packaging
baseline passed 562 full JVM cases with two optional external-interop skips;
that run preceded compilation of this helper and is not a full-suite result
for this addition.

These are internal JVM checks, not evidence of code visibility, focus/Lock,
Activity restoration, real PAKE execution or end-to-end receiver behavior. No UI
entry point invokes this helper yet. Randomness distribution and protocol
security are not established by these tests. See the
[ownership/threat boundary](../transfer/pairing-screen-v1.md).
