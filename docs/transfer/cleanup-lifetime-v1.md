# Receiver cleanup lifetime — accepted

Owner selected the process-owned cleanup tail on 2026-12-01. The internal
`TransferCleanupOwner` and lazy `ProcessTransferCleanup` now implement that
ownership boundary. Full receiver/controller wiring remains pending.

## Concrete gap

The accepted root reservation spans pre-TCP acquisition through final resource
acknowledgment. Native, startup socket, reactor and Wi-Fi adapters retain unknown
close state and report failure rather than releasing that reservation. Current
helpers did not define the outer controller lifetime when an Activity/scope
is destroyed after such a failure. Losing resource handles while the static
reservation remains would leave a permanently busy process without a retry path.

Normal successful cleanup already belongs in structured finally blocks. This
decision concerns the failed/unfinished cleanup tail; it does not change manual
unlock, protocol/session deadlines, code limits or the accepted single lease.

## Selected: process-owned cleanup tail

- The receive controller remains owned by the screen/lifecycle. Lock, Stop,
  cancellation or screen disposal immediately invalidate its logical owner and
  hide secrets; no native monitor or physical close may delay that UI action.
- A process-owned cleanup owner retains the exact socket/native/network handles
  until joined workers and every close have acknowledged success. It provides
  no receive, reconnect, code-generation, authentication or storage-write API.
  It does not queue passwords, payloads, approval objects or display copies.
- The normal finally block makes the first cleanup attempt. If it fails, retain
  an opaque pending record and the same root reservation. Publish only bounded
  non-secret cleanup status for a replacement Activity. Never persist that record
  or add a service, notification, wake lock or scheduled background retry.
- A local foreground retry action may request another cleanup attempt, with at
  most one cleanup worker active. This retries close only, never PAKE, reception
  or a vault transaction. A blocked native call must finish before its resources
  can be declared closed; logical invalidation remains immediate meanwhile.
- Only a fully successful cleanup dispatches the existing transportClosed
  acknowledgment on UI. A stale record cannot acknowledge a replacement owner.
  New receives stay blocked until then. Existing non-cancellable atomic writes
  retain their established ownership; cleanup must not interrupt/reexecute them.
- Process death loses only in-memory handles/status. Nothing automatically
  unlocks, restores pairing or starts receiving in a new process. Native/JVM
  secret clearing remains best effort; this is not a memory-erasure guarantee.

This adds a narrow process lifetime for cleanup, not a process lifetime for an
active receiving session. No Desktop, vault format, KDF or wire change is needed.

## Considered alternative: fail closed until process exit

Keep the failed resource owner reachable with the root reservation, expose an
explicit blocked state and require actual process termination before another
receive. Merely reopening/recreating an Activity cannot reset the reservation.
This avoids a process cleanup-retry API but offers no recovery inside that
process; closing the UI alone may not terminate it. Never clear app data or
uninstall as a cleanup remedy.

## Verification scope

Use synthetic fake close failures and blocked workers to check Activity disposal,
replacement Activity denied entry, one active retry, stale-record isolation,
failure retaining ownership, final acknowledgment only after every resource
closes, and no retry of authentication or storage work. Verify cancellation before
first dispatch and no automatic restart on recreation. Android lifecycle/device
checks remain separate from JVM ownership tests.

Acknowledgment is internal UI-dispatcher resource accounting: use the exact
reservation's `transportClosed` after physical completion, not the disposed
Activity's guarded network/session action. It must remain possible after Lock
without reopening that session. A new foreground UI can obtain an opaque pending
ticket and explicitly retry close only; it must check its own foreground/input
guard. Never store that ticket in Android saved state or expose a retry triggered
by a peer or a permission callback. Check cleanup status before new acquisition
as well as retaining the existing root reservation.

If UI acknowledgment throws after resources have closed, retain the record and
retry only the idempotent acknowledgment. Do not close known-closed native/network
resources again or invent a new success result. A canceled cleanup-process scope
cannot accept new resources; ordinary Activity cancellation never owns that scope.

No receiver entry point invokes this owner yet. Synthetic JVM tests model the
resource tail; the separate physical smoke exercises actual Activity replacement
with fake resource closes. Neither establishes native/network cleanup under every
platform failure. The channel bridge now exposes transport-only close retry after
its caller is joined; credential and Wi-Fi closure remain separate prerequisites
for root acknowledgment. See the [channel cleanup regression](../testing/transfer-channel-cleanup-2026-12-01.md).

See [executed regression checks](../testing/transfer-cleanup-owner-2026-12-01.md).
