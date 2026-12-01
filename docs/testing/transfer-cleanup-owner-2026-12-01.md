# Process cleanup ownership — 2026-12-01

Owner accepted the [process-owned cleanup tail](../transfer/cleanup-lifetime-v1.md).
The runtime helper is internal; the full receiver controller/UI is not enabled.

## JVM and builds

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*TransferCleanupOwnerTest' `
  --tests '*TransferPairingScreenTest' --tests '*VaultTransferOwnerTest' `
  --tests '*VaultTransferChannelTest' :app:assembleDebug --stacktrace
```

Final result: **44 cases, zero failures/errors/skips**, including seven cleanup
unit tests and one actual root-reservation integration regression. The latter
uses in-memory synthetic v2 storage and a real VaultTransferOwner reservation:
canceling the old screen scope after failed close keeps a new session blocked;
successful explicit retry acknowledges closure and permits a replacement.

Cases cover failed/blocked close, replacement UI obtaining the opaque pending
ticket, one active worker, stale tickets, stop/close/linkage errors, cancellation
reported by the closing worker, cancellation
before worker dispatch and retry of UI acknowledgment without re-closing known
closed resources. Initial seven failures were test assertions comparing exact
thread names without accounting for coroutine debug suffixes. After fixing the
assertions, all seven and the surrounding regressions passed.

Receiver app/test builds with both explicit flags and the pinned native source
passed; receiver APK guard passed for all three ABIs, permissions, notices and
private exports. Ordinary debug app/test builds and the `--without-native
--offline` APK guard passed after switching both flags off. DEX inspection
confirmed the lifecycle Activity/test exist only in receiver APKs.

## Physical Android lifecycle

SM-L705F, API 36, opt-in `TransferCleanupLifecycleDeviceTest` with
`-e d2faCleanupLifecycle synthetic`: **1/1 passed, 2.709 seconds**.

Actual ActivityScenario close triggers onDestroy, which transfers a fake failed
close record into the actual ProcessTransferCleanup singleton. A replacement
Activity observes the pending record and retries it. The test verifies stop/UI
acknowledgment on Android Main, physical-close callback off Main and final idle
status only after acknowledgment. The fixture Activity is non-exported and
receiverDebug-only. No vault, password, payload, native credential or socket is
created by this test; the close failure is synthetic.

The ordinary app and test APK were restored with `install -r` after the test;
both commands returned **Success**, then own app/test packages were force-stopped. No uninstall,
data clearing or user vault inspection is authorized or performed.

## Limits

This verifies actual Activity destruction/replacement with fake resource closes,
not process death, platform unregister failures, blocked JNI teardown or complete
receiver behavior. Actual native/network resource composition and all final
paired/security gates remain pending. The preceding 562-case full JVM run covers
the receiver-packaging baseline; it is not a full-suite result for this addition.
