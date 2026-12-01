# Exact startup socket ownership

`readPairingFrame` handles the distinct PAKE_B wait: the original code/session
cutoff bounds waiting for the first prefix byte, then a fixed 15-second cutoff
bounds the remaining header/body. It returns a local monotonic `receivedAt` with
the owned payload; the controller must pass that same timestamp to native
`pakeB`, then clear the payload. This is a conservative Watch observation, not
knowledge of when the user submitted the code on Desktop. Partial bytes and
parsing/dispatch cannot renew the remaining PAKE/TLS budget. Exact reads still
leave coalesced TLS bytes for the next socket owner.

`TransferStartupSocket` is the blocking-worker transport for the existing
pre-TLS codec. It connects one numeric IPv4 endpoint only after the caller's
mandatory binder assigns the unconnected socket to the explicitly selected
Android Wi-Fi Network. It does not implement that Android binder, select a
network, discover peers, resolve DNS, authenticate a peer or enable a receiver.
There is no fallback to an unbound socket after binding/connect failure.

`TransferSocketEndpoint` requires canonical four-component ASCII decimal IPv4
and port 1–65535. Names, URIs, alternate encodings, IPv6, unspecified/multicast
and limited-broadcast addresses are rejected. A valid address is still untrusted
and is not proof of peer identity or suitable Wi-Fi routing. Tests use explicit
numeric loopback addresses with a synthetic binder.

Each operation accepts a caller-supplied absolute monotonic deadline. The outer
controller must clamp it to the original session/code budgets and the specified
START/CHALLENGE/PAKE_A five-second windows; socket reads never renew a deadline
when another fragment arrives. Use elapsedRealtime on Android, not wall time.
Native PAKE/TLS and code expiry remain separate owner obligations.

Read exactly the four-byte big-endian prefix, reject lengths outside 1–2048
before body allocation, then read exactly that body. Do not read ahead: bytes
coalesced after PAKE_B/RESUME_OK stay in the kernel socket buffer for TLS.
EOF, malformed size, expiry and binding/I/O errors fail with a static diagnostic
without peer/provider input or cause. Write owns a bounded framed copy and
clears it on completion/failure; the caller owns successful returned read bytes.
This is not a guarantee of erasure of every runtime/OS copy.

`requestStop` is the only cross-thread operation. It signals cancellation and
wakes the selector without an I/O monitor. Other operations and cleanup belong
to the worker. Failed closes retain their references, expose `cleanupFailed`
and permit cleanup retry; a failed close must not release a receive lease.

After strict startup context/native validation, `takeSocket` closes the old
selector and transfers the already-connected channel. Cancellation and transfer
have an atomic admission point. Old stop/close cannot close the replacement
reader's socket. The caller immediately owns the returned socket, including if
creating its next transport fails. Its global cancellation signal must cover
this handoff and the replacement reactor; old-object cancellation alone cannot
cancel a successfully transferred channel.

No wire/storage/KDF/provider/permission or Desktop code changes. Header/body
limits address untrusted allocation; fixed deadlines address slow trickling;
exact reads prevent accidental TLS-byte loss. This class neither implements
the three manual PAKE attempts nor authorizes application data before full TLS.
See [executed checks](../testing/transfer-startup-socket-2026-11-30.md).
