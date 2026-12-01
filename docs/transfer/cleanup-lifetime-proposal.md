# Receiver cleanup lifetime — owner decision pending

## Concrete gap

The accepted root reservation spans pre-TCP acquisition through final resource
acknowledgment. Native, startup socket, reactor and Wi-Fi adapters retain unknown
close state and report failure rather than releasing that reservation. Current
helpers do not yet define the outer controller lifetime when an Activity/scope
is destroyed after such a failure. Losing resource handles while the static
reservation remains would leave a permanently busy process without a retry path.

Normal successful cleanup already belongs in structured finally blocks. This
decision concerns the failed/unfinished cleanup tail; it does not change manual
unlock, protocol/session deadlines, code limits or the accepted single lease.

## Recommended: process-owned cleanup tail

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

## Alternative: fail closed until process exit

Keep the failed resource owner reachable with the root reservation, expose an
explicit blocked state and require actual process termination before another
receive. Merely reopening/recreating an Activity cannot reset the reservation.
This avoids a process cleanup-retry API but offers no recovery inside that
process; closing the UI alone may not terminate it. Never clear app data or
uninstall as a cleanup remedy.

## Planned verification after the decision

Use synthetic fake close failures and blocked workers to check Activity disposal,
replacement Activity denied entry, one active retry, stale-record isolation,
failure retaining ownership, final acknowledgment only after every resource
closes, and no retry of authentication or storage work. Verify cancellation before
first dispatch and no automatic restart on recreation. Android lifecycle/device
checks remain separate from JVM ownership tests.

This document records a pending design choice; neither alternative is implemented
by the receiverDebug packaging or pairing-screen helper commits.
