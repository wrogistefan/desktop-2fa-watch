# Receive controller composition — 2026-12-01

## Scope and threat analysis

Combine the existing root reservation, explicit Wi-Fi lease, bounded startup
socket, code owner, native owner and guarded channel bridge. Preserve manual
unlock, local activation/receive/whole-batch approval, unchanged KDF/formats,
one lease through failed cleanup, original monotonic clocks and immediate Lock.
No end-user receiver entry, permission, Desktop edit or format migration is added.

The new controller uses lifecycle-owned structured work, joins blocking workers
off UI and transfers failed close-only handles into the accepted process tail.
It must not restore a pending receive, code or approval on recreation. Native
calls remain noninterruptible; UI invalidation and code hiding do not wait for
the monitor. Memory clearing is best effort, not a JVM erasure guarantee.

## Executed checks

Initial five loopback cases passed. Expanding to authenticated reconnect exposed
old bridge abort/output being applied to the new socket. After fixing the bridge,
22 bridge/controller/cleanup cases passed. With the additional standalone bridge
regression, the final focused command passed 23 cases, zero failures/errors/skips:

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*VaultTransferChannelTest' `
  --tests '*VaultReceiveControllerTest' --tests '*TransferCleanupOwnerTest' `
  :app:assembleDebug --stacktrace
```

Eight controller cases exercise START/CHALLENGE/PAKE to full guarded HELLO,
code disposal, terminal flush, wrong CHALLENGE context before native invocation,
Lock during code-entry wait, screen cancellation, Wi-Fi unregister failure with
real root-lease retention/retry, fresh TLS without another PAKE/code, no automatic
PAKE after pre-authentication loss, and Lock during reconnect pause.

Socket peers use loopback and scripted crypto; storage is synthetic in-memory
v2 data. No user vault/password/code or physical network was used.

Full `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug --stacktrace`
passed in 9m 7s: **593 cases, zero failures/errors, two skips** (Windows symlink
creation unavailable and opt-in actual pinned Desktop bridge disabled).
The ordinary `native/poc/verify_android_poc.py --watch-app --without-native
--offline` APK guard passed. These results cover the exact controller and bridge
worktree, not a later integration of separate PR-review follow-ups.

## Remaining acceptance

## Merge review: code display deadline

Manual review found that a blocked native call could delay code hiding beyond
the original deadline. A separate UI child job now stops the pre-authentication
attempt at that deadline without waiting on JNI. The root reservation is still
retained until joined cleanup; guarded authentication cancels only this code timer.
No wire/storage format, cryptography, attempt count or deadline was changed.

After the fix, `.\gradlew.bat :app:testDebugUnitTest --tests
'*VaultReceiveControllerTest' --stacktrace` passed **10 tests, zero failures,
errors or skips**. Two added regressions use an advanced monotonic test clock:
one blocks native creation and checks display clearing plus retained ownership;
the other checks the authenticated session survives the former code deadline.
These are synthetic loopback/JVM checks, not Android scheduling or JNI evidence.

## Platform limitations

No Android controller/lifecycle/device, discovery/permissions, real JNI combined
receiver, paired Desktop, upstream security/composition or T0–T12 completion is
claimed. The physical reports from prior stages remain separate historical
evidence. UI/permission integration and real-platform acceptance remain required.
