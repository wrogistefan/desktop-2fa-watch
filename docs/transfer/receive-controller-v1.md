# Explicit Watch receive controller

`VaultReceiveController.open` is an internal UI-dispatcher entry for an explicit
local receive action, after permission and any separate v2 activation consent.
It acquires the existing root reservation before requesting Wi-Fi or opening a
socket. A writable, manually unlocked v2 main session is required. The experimental
[manual route](manual-receive-v1.md) now invokes it; ordinary builds remain offline.

Call `open`, `hideCode` and `stop` on UI. The parent scope supplies the lifetime;
the controller and reservation observer use the explicit UI dispatcher even
when that parent's dispatcher is a worker. Stop uses atomic publication, while
the remaining screen state stays UI-confined. Repeated Stop deliberately wakes
owned adapters that a stopped worker may have just published. Physical closure
still waits for joining; atomic flags do not authorize concurrent UI operations.

One screen-owned coroutine requests an explicit Wi-Fi lease, binds its numeric
IPv4 connection, sends START with a fresh CSPRNG Watch ID and strictly validates
CHALLENGE before binding SID and issuing/displaying an eight-digit code. It
consumes the screen's existing attempt budget before native PAKE and passes
the PAKE_B first-byte observation into the shared remaining PAKE/TLS cutoff.
Exact socket handoff preserves following TLS bytes. Only full guarded TLS feeds
the existing protocol/preview/approval/session owner; it never approves accounts.

The controller exposes an ephemeral character-array display, owner and non-secret
phase. UI must call `hideCode` on focus loss and `stop` on screen disposal/Lock.
Stopping one attempt destroys only its issued code, leaving the screen's used
attempt budget available for an explicit new attempt. The screen owner calls
`TransferPairingScreen.close` when that opening ends. An old controller's Stop
cannot close a successor's code or reset/refund attempts. Native API creation is
provided lazily on the worker, only after reservation and strict CHALLENGE binding;
initialization/dispatch cannot publish a code after local ownership is lost.
Authentication clears both the display and issued code owner. No code, owner or
pending account is saved in Android state. Only the external pairing screen's
used-attempt count may survive recreation; no automatic PAKE retry occurs.

A UI-owned child job enforces the original three-minute code deadline even
while a native call blocks its worker. Expiration hides the display, destroys
the code and logically stops reception; the reservation stays held until the
worker joins and physical cleanup succeeds. Full guarded authentication cancels
this code-only timer so the established session keeps its original session budget.

After authenticated disconnect, the joined socket must report physical closure
before fresh TLS is reserved. The same Wi-Fi lease and original SID/WID/session
cutoff remain. Native reservation enforces at most two attempts; the controller
waits two seconds with an invalidation-wakeable pause and performs RESUME with
context-checked RESUME_OK. No new code/PAKE, new session or old approval is reused.
The existing protocol requires fresh HELLO/READY/STATUS. A startup/reconnect
failure terminates this controller rather than retrying PAKE automatically.

Session invalidation, coroutine cancellation and Wi-Fi loss logically stop all
adapters without waiting for JNI. Blocking work runs off UI and is joined before
finally closes startup/socket/native/network handles. A failed tail is adopted
by the existing process cleanup owner with the exact reservation acknowledgment;
its resource record has close-only capability. Only complete closure releases
the slot. Replacement startup adapters inherit a concurrent Stop flag before
they can bind/connect. Joined bridges detach Activity/input callbacks.

No storage/wire/KDF/provider change, migration or ordinary network permission is
introduced. Required next integrations remain foreground permission handling,
discovery/manual-address screens, explicit activation/review/cancel UI, Android
lifecycle/IME checks and paired Desktop/security/platform acceptance. This
controller alone does not enable reception or close the roadmap's final gates.
