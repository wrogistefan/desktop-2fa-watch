# Watch native-channel worker ownership

`TransferNativeChannel` owns one Watch/Alice context through the existing C ABI.
The conditional `WatchTransferNativeApi` delegates only to the pinned JNI binding;
ordinary builds do not compile that port or load its library. There is no alternate
provider, socket, receiver entry point or new Android permission. The standalone
PoC still compiles the shared binding without depending on app-specific classes.

Construct the owner only after acquiring the existing local receive lease and
binding a manually unlocked writable session. Its `startedAt` is the original
Watch START timestamp, not constructor/reconnect time. `codeDisplayedAt` is the
actual Watch display timestamp. These establish immutable 15-minute and
three-minute monotonic cutoffs; a native handshake also has a 15-second budget.
For PAKE_B received from a socket, pass `readPairingFrame.receivedAt` into
`pakeB`: reading the rest of the frame, parsing and native processing share that
same budget with TLS. Future, pre-code and expired observations fail closed.
The timestamp is mandatory in the Kotlin API; there is no no-timestamp overload
or default to the later call time. In-memory synthetic peers explicitly pass
their response-availability time and do not claim a socket observation.
Native results are checked again before publication, so a slow successful call
cannot bypass a cutoff. After first authentication, code expiry no longer ends
the retained credential; original session expiry still does.

This class performs blocking, serialized native calls on transport workers.
Do not invoke it from UI callbacks or wait for its monitor to hide plaintext.
The Activity/session must invalidate and hide data immediately on Lock and then
join/close worker resources. The existing 60-second inactivity policy, UI tokens
and `networkAction` guards remain mandatory and separate from native deadlines.
No new coroutine scope, polling loop, background work or production wake lock is
created here. The future orchestrator must schedule the observable deadline.

## Operations and channel generations

Capture `channelToken()` for one physical connection and use that same token on
its callbacks. `start` consumes and clears an eight-ASCII-digit pairing-code
buffer, preserves leading zeros and produces PAKE_A from a copied native public
point. The UI can hold a separate display copy until authentication ends; it must
clear it on every actual invalidation and never persist/log it. Code generation,
display, single-use send accounting and the three-manual-attempt receive-screen
budget remain outer-controller obligations; this owner never retries PAKE.

PAKE_B/RESUME_OK use the strict startup codec and exact sid/wid/profile. PAKE
processing is not authentication. Only a successful full profile-checked native
TLS step opens application read/write. Feed/drain are allowed during TLS; their
chunks and returned buffers are bounded to 16384 bytes. Unexpected counts,
partial application writes, invalid ordering or bridge exceptions fail closed.
No input-bearing exception/cause is published.

A pending application write owns one private byte copy. WANT_READ/WANT_WRITE
retains it; `retryWrite` supplies the same bytes/address. A caller cannot replace
the pending payload. Completion, disconnect and failure cleanse that copy.
Application reads are rejected while a write is pending; the pump can still
feed/drain TLS and retry the write. Returned read/drain buffers belong to the
caller, which must clear/drop them after use; expired/oversized returned data is
cleared before an error is published. Other runtime/library copies are not
guaranteed erased. This adds at most 16 KiB pending data per owner, in addition
to the core's existing bounded buffer.

## Loss, reconnect and final teardown

Before first authentication, connection loss destroys the context. After full
authentication, explicit native disconnect can retain the imported credential.
For a negative authenticated read/write, successful disconnect distinguishes
recoverable channel closure from a fatal native error. New-handshake errors and
unexpected bridge exceptions never authorize fallback/reconnect.

`connectionLost` drops pending writes and enters DISCONNECTED. The transport must
close the old socket and join its workers, then call `acknowledgeChannelClosed`
with the captured old token. Duplicate notifications are harmless. A new attempt
cannot begin before this acknowledgment. `beginReconnect` reserves the attempt
before TCP, so failed TCP/RESUME attempts count toward the two-attempt ceiling;
starts must be at least two seconds apart. It emits RESUME and rotates the channel
token. Old feed/step/read callbacks cannot close, acknowledge or publish into the
replacement. RESUME_OK only permits a new full TLS handshake, never account I/O.
The original session cutoff is not renewed. HELLO/READY and STATUS remain the
[protocol/session owner's](session-owner-v1.md) responsibility.

Keep the owner in an outer variable before calling `start`, even if that call
fails, and close it in the transport's finally block. `close()` immediately makes
the wrapper unusable and clears pending data. If the JNI close bridge throws,
it returns false and exposes `cleanupFailed`, retaining the handle for another
cleanup attempt. Do not release `VaultTransferOwner`'s process-wide lease until
native close succeeds and all socket/network callbacks/workers have ended;
acknowledge that final lease release on the UI dispatcher. A native void-close
return is not an independent proof of secure erasure or underlying OS cleanup.

The future orchestrator must still enforce preflight frame/write timeouts,
code-attempt policy, Wi-Fi routing/permission behavior, fixed session/review
budgets, cancellation and application message ordering. This worker is not a
complete receiver. No wire version, vault/KDF format, migration, Desktop ABI or
shared native source/pin is changed. Desktop's separate adapter update remains
required for paired graceful reconnect. See the
[verification report](../testing/transfer-native-channel-2026-11-30.md).
