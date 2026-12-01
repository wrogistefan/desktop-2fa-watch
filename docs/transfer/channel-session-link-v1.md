# One channel linked to the serialized Watch session

Replacement channels keep the old DISCONNECTED state from aborting their fresh
native handshake, and the output consumer waits for guarded authentication before
reading protocol output. The session owner then clears old CloseChannel effects
and emits fresh HELLO. Lock/CLOSED still aborts immediately. Joined bridges detach
input/authentication callbacks before process-owned cleanup can retain them.
See the [replacement regression](../testing/transfer-channel-reconnect-2026-12-01.md).

`VaultTransferChannel` connects one already-bound/connected socket and one native
channel token to the existing `VaultTransferOwner`. It does not select a network,
perform startup/PAKE, generate a code, acquire the receive lease or expose a UI
entry point. The outer coordinator owns those operations and must await this
channel's completion before reserving reconnect. It must release the root lease
only after final native, socket and platform callback cleanup succeeds.

Only the native worker reports authenticated TLS. An incoming bounded queue of
four events preserves authentication/frame order. Parsing is dispatched off the
UI thread; the original frame is cleared after processing or cancellation.
Typed messages enter the session through the injected Activity `networkAction`
guard on the UI dispatcher. This never calls user-input accounting. Local
approval remains a separate `userAction` bound to the exact rendered candidate.

Transport timestamps are local monotonic observations, not peer JSON fields.
`TransferProtocol` rejects future/backwards observations and anchors the read
budget to actual authentication/full-frame arrival rather than delayed UI work.
Partial bytes cannot renew it. The separate read cutoff excludes ten-second
heartbeat scheduling; session/review cutoffs remain independent and fixed.
Only non-secret phase/deadline/abort metadata is published through StateFlow.

The outgoing consumer waits for actual framed socket-write completion before
handling the next command. Queue admission is not a sent frame, and CloseChannel
cannot overtake a pending RESULT/error. A normal terminal protocol response may
flush within its bounded write budget. Lock, invalidated UI ownership, storage
failure and scope cancellation signal immediate abort instead. The root observer
therefore remains active after protocol termination until final transport
acknowledgment; a late Lock can still interrupt terminal output.

The lifecycle coordinator can also call the bridge's nonblocking `requestStop`
immediately after hiding UI data. The reactor rechecks Stop after potentially
blocking native work and before socket publication; a completed old native call
must not cause a queued frame to be written after that signal.

Cancellation before IO dispatch also closes transferred resources. Cancellation
while a blocking native call runs wakes the selector and joins the worker once
the call returns; it cannot interrupt that call or defer immediate UI hiding.
Incoming/output/scheduling jobs are joined before the bridge returns. Native
cleanup failure is observable and never releases the receive lease. A socket
result alone does not authorize final resource acknowledgment.

After joining the channel caller, the cleanup coordinator can use the worker-only
`retryTransportClose` capability to retry the retained reactor/socket close.
It returns false while `run` has not finished, remembers confirmed closure and
never closes a native credential, reconnects or calls the storage/session owner.
The coordinator must separately close its credential and Wi-Fi registration,
and acknowledge the root reservation only after all resource closes succeed.
This also permits a close-only record in the process cleanup owner; a failed
credential close cannot release the reservation or repeat a transfer.

Reconnect requires both retained native authentication and acceptance of that
authentication by the session guard. The bridge conservatively ends an attempt
if native authentication completed but UI acceptance did not. Reconnect clears
old channel output, requires the native reservation/limits, and the same root
owner sends fresh HELLO/READY/STATUS. No old pending approval is reused.

No wire/storage version, KDF, provider, migration or Desktop code changes.
The bridge does not change standalone offline operation. JVM scripted crypto
and in-memory storage tests are distinct from actual JNI/device/paired acceptance;
see [executed checks](../testing/transfer-channel-session-link-2026-11-30.md).
