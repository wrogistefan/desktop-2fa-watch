# Watch receiver consent and interruption states (#33)

Status: implementation contract aligned with the owner-supplied
[transfer specification v0.3](desktop-2fa-transfer-v0.3.md), wire v1, and the
[password-only session policy](../session-policy.md). This replaces the earlier
E3 draft: its provisional certificate pairing, 32-account limits, editable
collision choices and memory-only receipts are superseded. It adds no receiver,
network permission, screen or new runtime evidence.

## Local entry and activation

Only an explicit local receive action in a manually unlocked, writable main
session may start receiving. Read-only recovery, storage errors and the locked
app cannot receive accounts or be unlocked by a peer. Ordinary standalone use
continues without enabling transfer.

A v1 user must first review and explicitly confirm the separate
[Watch v2 activation contract](activation-v1.md): older readers reject the rewritten
main vault, the encrypted no-backup v1 safety copy needs its original password,
and it does not contain later additions. Declining keeps ordinary v1 operation.
Watch storage v2 and the v1 activation contract/wire profile are separate
version spaces. Unlock, migration completion and incoming messages do not start
receiving or approve an OFFER. A v2 session still needs explicit local receive consent.

## State and event contract

| State | Visible interaction and transition |
| --- | --- |
| CLOSED / LOCKED | Ordinary app. No listener, pending-secret queue or persistent pairing. Manual unlock and explicit local start are required. |
| ACTIVATION_REVIEW | Explain the v2/safety-copy/older-reader consequences. Confirm the exact reviewed baseline or decline; stale data requires new review. |
| WIFI / PEER_SELECTION | Acquire explicit Wi-Fi routing; discover Desktop or explicitly enter its IPv4:port. Addresses, names and TXT records are untrusted. No phone/LTE/default-route fallback. |
| PAIRING | Watch initiates START and checks CHALLENGE context/profile. Display a fresh eight-digit code only after CHALLENGE and send PAKE_A. Enter that code on Desktop; no account data before full profile-checked TLS. |
| AUTHENTICATED | Send HELLO and require matching READY with exact v1 limits. A replacement authenticated connection must handle STATUS before identical OFFER retry. |
| VALIDATING | Validate one complete OFFER and plan against current authenticated storage. Reject the entire batch on any invalid item/conflict; no actionable prefix. |
| REVIEW | Show full plain-text names and TOTP parameters plus added/skipped counts. Explicitly approve the whole immutable candidate or cancel; no item edits, rename or intentional duplicate-copy choice. |
| COMMITTING | Serialize acceptance and the save boundary. One transaction saves additions and encrypted receipt. Lock remains available and hides data immediately; cancellation after the boundary cannot roll back. |
| RESULT | Only a verified retained receipt or confirmed save produces RESULT. Show actual added/skipped counts; REVIEW and socket closure never mean saved. |
| DISCONNECTED | Drop pending approval/candidate. Retained authenticated credentials permit bounded fresh-TLS reconnect, then fresh STATUS; any new OFFER review needs fresh local approval. |
| STORAGE_REVIEW | Preserve actual saved/uncertain outcome and existing recovery route. Do not reset, infer rollback or offer a blind retry after a storage error. |
| CANCELLED / EXPIRED | Clear pending plaintext, code and credential ownership; close transport. Another attempt needs a fresh local action/session as specified. |

The [protocol machine](protocol-state-v1.md) and
[session owner](session-owner-v1.md) are implemented foundations; the socket,
native orchestration, platform callbacks and end-user screens are still pending.
They must not restore a closed session through late callbacks.

## Bounds and authority

| Boundary | Required v0.3 behavior |
| --- | --- |
| Pre-TLS frame | 2048 bytes; exact length-prefixed reads must preserve following TLS bytes. |
| Authenticated application frame | 262144 bytes; never accepted as plaintext startup data. |
| Batch | 1–50 accounts; exact mandatory fields, canonical encodings and supported TOTP parameters. |
| Pairing | Fresh single-use eight-ASCII-digit code; three minutes from display on Watch monotonic time; at most three explicitly user-started PAKE attempts per receive-screen opening, each with a newly generated Watch code. No automatic PAKE retry or code reuse. |
| Session | Original START plus 15 minutes at Watch, bounded also by Desktop expiry. Reconnect never resets it. |
| Review | At most five minutes, within the session and existing local lock policy. |
| I/O | START/CHALLENGE/PAKE_A: five seconds each. Remaining PAKE/TLS after Desktop code submission: 15 seconds within code expiry. Complete application frame: 15 seconds outside REVIEW, 30 seconds in REVIEW. |
| Heartbeat | PING/PONG every ten seconds during review; passive packets never extend local inactivity, code/review expiry or session lifetime. |
| Reconnect | Only after full authentication, at most two attempts two seconds apart, one native/socket owner at a time, fresh full TLS with retained RAM-only imported credential. |
| Receipts | Latest 128 encrypted receipts, committed atomically with additions, retained across restart in Watch v2. No separate plaintext journal. |

Existing Lock, screen-off/device-lock, Activity stop and 60-second inactivity
rules always win. Focus loss/IME alone preserves an unexpired draft, but hides
codes as required by the existing policy. Network callbacks enter through
`networkAction`; local approval/cancel uses `userAction`. A five-minute review
ceiling is not an exemption from the 60-second local inactivity lock.

## Small-screen consent and uncertain outcomes

Make full labels/parameters accessible on the round display, render names as
plain text and avoid clipped/confusable labels becoming the only identifier.
Never display setup keys or current TOTP codes as preview identifiers. Pairing
code display is a separate authentication surface protected from capture/logging.
Final approval must be distinct from scrolling, keyboard Next/Done and migration.

Matching decoded secret and parameters is skipped even if names differ; never
rename the existing account. Parameter/name conflicts and incoming duplicates
reject the entire batch. If every account is skipped, still require approval and
save its receipt with an empty added list. See
[offer planning](offer-validation-v1.md) and [commit boundary](commit-boundary-v1.md).

CANCEL before saving returns CANCELLED; after the serialized save boundary it
returns TOO_LATE followed by RESULT if saving succeeds. Lock hides plaintext but
cannot undo a started writer. Lost responses leave an unknown delivery outcome.
UNKNOWN means no receipt is retained, not proof that nothing was ever saved.
After fresh authentication, STATUS reads actual encrypted storage; retry retains
identical OFFER bytes and digest, and requires renewed approval if not committed.
No pending accounts, pairing credentials, passwords or approval may be persisted
in SavedState, Intents, preferences, notifications or logs.

## Verification and remaining gates

Review traces must cover locked entry, refused/stale migration, incorrect code,
wrong context, malformed frames, all-duplicate receipt, conflict rejection,
changed baseline, approval/Lock races, dropped RESULT, STATUS after restart,
CANCEL before/after publication, IME, natural ambient and device lock. Transport
teardown must acknowledge the process-wide lease only after resources close.

This change was checked against v0.3 and current source/state documentation,
relative links and whitespace. It contains no runtime changes or new device test
claims. The [2026-11-30 report](../testing/transfer-native-lifecycle-2026-11-30.md)
records actual native passes and incomplete physical Keystore/KDF evidence.
Final receiver/paired/network/security-composition gates remain open under #13.
