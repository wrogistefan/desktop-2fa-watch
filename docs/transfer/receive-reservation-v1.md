# Single receive reservation before startup

Owner decision accepted on 2026-11-30: use one process-wide reservation before
TCP and bind the validated SID after CHALLENGE. The internal reserve/bind API is
implemented; platform/controller wiring and receiver entry remain pending.

The previous `VaultTransferOwner.open` required SID while its singleton protected
the session/native stage. A startup caller cannot wait until CHALLENGE
to reserve socket ownership: another Activity or incomplete old cleanup could
already own resources. Adding an independent second controller lock would make
release/error ordering harder to reason about. The chosen approach keeps one
lease identity across startup and the authenticated session.

Call `VaultTransferOwner.reserve` on the UI dispatcher before acquiring network
or socket resources. Observe its non-secret `invalidated` StateFlow. After strict
startup validation, call `reservation.bind(sid, originalDeadline, now)` once.
Invalidated, canceled or stale reservations cannot bind. A successful bind moves
session observation to the existing owner without releasing the shared slot;
binding itself is not native authentication. All these methods and resource
acknowledgment stay on the UI dispatcher, while physical/native I/O stays off it.

1. Explicit local receive consent in a manually unlocked writable v2 session
   reserves that identity before Wi-Fi/TCP work. No peer or migration starts it.
2. CHALLENGE remains untrusted until native TLS; strict context validation supplies
   SID to a one-time bind operation. The existing protocol/session actor uses the
   same storage/UI epoch and lease, not a new acquisition.
3. Original START/session, code and local-inactivity clocks remain separate.
   Reservation creation does not renew or redefine those existing budgets.
4. Cancel/Lock/scope invalidation before binding prevents late binding and hides
   local state immediately. After binding the existing owner handles protocol
   output, guarded input and local approval.
5. Logical closure never releases the slot. The transport acknowledges release
   only after native/socket/network resources and workers are closed. Failed
   cleanup retains ownership for retry, including before any SID/native exists.
6. Stale reservations cannot bind, release or invalidate a replacement. The
   existing known-SID open helper retains its validation/compatibility behavior.

Executed regression checks cover concurrent reservations and known-SID opens, denied
entry, invalid SID, cancel/Lock/dispose before bind, canceled scope, one-time bind,
late/stale callbacks, lost channel/reconnect and delayed/failing resource cleanup.
Existing session/receipt/consent tests continue to pass. No storage format,
KDF, native provider, Desktop code or app network permission change is involved.
See [execution evidence](../testing/transfer-reservation-2026-11-30.md).
