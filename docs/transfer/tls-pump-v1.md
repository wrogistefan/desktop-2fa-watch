# Worker-owned TLS framing and socket loop

`TransferTlsPump` composes the existing native owner with four-byte big-endian
length framing. It accepts payloads of 1–262144 bytes, validates lengths before
body allocation and preserves coalesced plaintext for the next frame. A returned
frame belongs to the caller. TLS input/output chunks remain at most 16 KiB;
wire output retains at most eight chunks and application output one framed
packet. Pending native writes are retried without replacing their bytes.
Eight is the hard drain cap; application writes stop at six queued chunks to
reserve two slots for TLS drain progress. A pending write may need TLS input
even with a decoded frame waiting: the pinned native input BIO separately rejects
more than 65536 queued bytes (`native/transfer/core.cc`, `d2fa_tls_feed`; the
native core tests cover that cap). This permission is not an unbounded queue.
Fatal VM/provider errors are not converted into recoverable stream failures;
buffer disposal still runs in finally, without a memory-erasure guarantee.

The protocol supplies an absolute monotonic read deadline, renewed only after a
complete validated message. Partial headers, bodies, TLS records and socket
writes do not extend it. A frame write has a fixed deadline covering encrypted
bytes still waiting for the socket. Original native session/code/handshake
deadlines remain independent. `advance` has bounded work and waits for new I/O
instead of actively retrying native WANT_READ/WANT_WRITE.

`TransferSocketReactor` takes an already connected, explicitly network-bound
`SocketChannel`. It does not discover, resolve or connect peers and cannot
select a default network. One worker owns its selector, pump and native calls.
The outgoing handoff has four copied frames; admission fails without replacing
older work. Incoming delivery must accept ownership immediately into a bounded
coordinator queue or reject the channel. No callback may block on the UI thread.
Callbacks must not log payloads or retain rejected buffers.

`requestStop` wakes the selector without acquiring the native monitor. The
coroutine `runOwned` adapter also signals stop on cancellation, joins the worker
and completes cleanup before returning. A native call in progress is not
interruptible; UI/session invalidation must hide data immediately and never wait
for that call. Socket/selector cleanup occurs in `finally`, including unexpected
worker errors. Failed cleanup remains observable and requires retry before
acknowledging transport closure or releasing the process-wide receive lease.

An authenticated ordinary I/O loss may preserve the imported credential after
explicit native disconnect. Protocol errors, invalid lengths and rejected delivery
fail closed. A frame I/O timeout closes the physical channel and may retain the
credential; native session/code/handshake expiry cannot authorize reconnect.
The outer controller decides whether
any retained credential can be reused; Lock always requires final native close.
The captured channel token prevents obsolete workers from closing or
acknowledging replacement channels. Acknowledgment alone does not close native
credentials or release the session lease.

Threats addressed here include unauthenticated plaintext access, oversized
allocations, partial-frame timeout renewal, unbounded queues, buffer replacement
during TLS retry and stale-worker interference. Local OS/debugger compromise,
provider copies and guaranteed JVM memory erasure remain outside these claims.
There is no new provider, wire/storage format, KDF, migration, Android permission
or app receiver entry point. Network selection, preflight socket exchange,
session/UI integration and actual Wear OS lifecycle checks remain separate.

See [executed checks](../testing/transfer-tls-pump-2026-11-30.md).
