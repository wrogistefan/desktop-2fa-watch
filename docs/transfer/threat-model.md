# Selected-account transfer threat model (#34)

Status: aligned with the owner-supplied
[specification v0.3](desktop-2fa-transfer-v0.3.md), wire v1 and the implemented
foundations. This replaces the old E4 transport comparison: Wi-Fi, Watch-client
roles, the BoringSSL SPAKE2/importer/TLS profile and durable receipts are selected
by v0.3. Certificate fingerprint pairing, BLE and memory-only receipts are not
alternative implementation instructions. This documentation is not an audit,
receiver implementation or release acceptance.

## Assets, actors and boundaries

Protect selected TOTP secrets/parameters/labels, vault passwords, active plaintext,
code/PAKE/imported credentials, consent identity and encrypted receipt integrity.
Watch and Desktop remain independent offline applications. Only selected account
additions cross an explicitly opened authenticated session; neither password nor
whole vault is transferred. Storage AES-GCM/Argon2id does not authenticate peers.

The network, discovery names/TXT, IP addresses and unauthenticated startup are
untrusted. Consider passive observation, an active nearby attacker, wrong peers,
malformed input, online guesses, replay/mixing, disconnection and resource denial.
The model assumes the user controls both application screens and trusts the OS,
installed apps, providers and consent UI. A known pairing code permits participation;
proximity and device names do not establish identity. No persistent device trust
or hardware-backed-key availability is assumed.

A compromised/rooted OS, malicious peer/keyboard/accessibility tooling, screen
observation, coerced approval and every runtime memory copy remain outside those
assumptions. Eight decimal digits do not provide 128-bit entropy. PAKE limits
active guessing; it does not prevent interference or prove the combined protocol
independently audited or constant-time.

## Selected transport and authentication

Watch acquires an explicit Wi-Fi Network and initiates IPv4 TCP to Desktop's
explicitly selected LAN listener. Desktop can use Ethernet. DNS-SD advertises only
v/sid/auth; discovery and manual IPv4:port selection remain untrusted. No silent
phone, LTE, default-route, cloud, BLE or ADB fallback is permitted. Platform-specific
Wi-Fi/NSD/LAN permission support and denial/revocation remain device/API gates;
minSdk 30 and targetSdk 37 do not prove every required API/permission path works.
Manual addressing is an explicit mode, not a weaker authentication profile.

Watch is SPAKE2 Alice/TLS client; Desktop is Bob/TLS server. Use the same reviewed
shared native source and pinned BoringSSL revision on both ends. The selected
`D2FA-SPAKE2-BSSL1` profile uses the original SPAKE2 API and exact role/sid/wid
contexts; it is not an RFC 9382 conformance claim or a Kotlin/Python PAKE port.
The full 64-byte output feeds the RFC 9258 external PSK importer with the exact
profile context and message ordering. The eight-digit code is never an importer
key or a vault password. No Android system/private BoringSSL or generic TLS
provider substitution is allowed.

Only full TLS Finished and profile checks authorize account I/O. Require TLS 1.3,
exact ALPN, the specified AEAD suites and P-256 ECDHE. Each TLS context has only
its imported PSK; no certificates/fallback, 0-RTT, tickets or TLS session reuse.
A successful PAKE return or plaintext RESUME_OK does not authenticate a peer.
The [unchanged specification](desktop-2fa-transfer-v0.3.md) defines exact bytes,
framing and complete acceptance criteria; prose here never overrides it.

## Threat, control and evidence obligations

| Threat/event | Required control and evidence |
| --- | --- |
| Wrong device / substituted DNS or endpoint | Fresh Watch-generated code entered on Desktop; bound sid/wid/roles/profile; no account data before full authenticated TLS. Names and network selection alone prove nothing. |
| Online guesses / reused code | Eight ASCII digits, CSPRNG including leading zeros, single PAKE execution per code, three-minute monotonic expiry, at most three attempts per opened receive screen; fresh manual action after failed PAKE. |
| Certificate or weaker TLS fallback | One imported PSK, fixed full-TLS profile and explicit rejection tests. Successful handshakes alone do not establish the full malicious-profile matrix. |
| Replay / cross-session mixing | Strict identifiers and direction/order; one batch per credential; immutable exact OFFER bytes/digest. Test completed-transcript replay and concurrent mixing independently of malformed-input cases. |
| Loss after authentication | At most two reconnects two seconds apart, same original session expiry, one channel, fresh full TLS using RAM-only retained credential, HELLO/READY then authenticated STATUS. Never repeat PAKE automatically. |
| Graceful close / native backpressure | Closed channel cannot publish application I/O; explicit disconnect may retain only an authenticated credential. Stable bounded pending-write bytes/length across retries. Fatal record/profile/authentication errors invalidate credentials. |
| Flood / oversized or fragmented frames | Bounded native queues/chunks, pre-TLS 2048-byte and application 262144-byte limits checked before allocation, strict UTF-8/JSON/encodings, complete-frame deadlines that byte trickling cannot renew. Socket/discovery owner still needs platform resource bounds. |
| Invalid account / collision | Validate all 1–50 items and preserve supported algorithm/digits/period. Skip exact secret/parameter matches; reject parameter/name conflicts and incoming duplicates as a whole batch. No silent repair or intentional extra copy. |
| Remote/stale consent | Explicit manually unlocked writable session, separate v2 activation consent, immutable reviewed candidate and authenticated baseline check. No remote COMMIT or migration. Replanning requires fresh local approval. |
| Idle / Lock / screen-off / Activity stop | Existing 60-second inactivity and session invalidation win. Heartbeats never renew local input activity. Pending secrets/code/approval stay out of SavedState, Intents, notifications, preferences and logs. |
| Lost RESULT / crash / cancel during save | Atomic additions plus encrypted receipt; latest 128 receipts. STATUS reads current authenticated storage. UNKNOWN is not proof of no prior save. Before save CANCELLED; after boundary TOO_LATE and actual RESULT if confirmed. Never infer rollback or auto-reset unreadable data. |
| Migration / downgrade / backup | Explicit Watch v2 consent, verified encrypted no-backup v1 safety copy and older-reader rejection. Copy can be stale and requires original password; no automatic downgrade or missing-key recovery promise. |
| Names / diagnostics / visual exposure | Plain-text bounded names, no secret/code/URI/package/native-key exception output, secure-window protections and actual OEM/ambient checks. Metadata-only RESULT does not authorize exporting account lists or secret indexes. |
| Resource/lifecycle leaks | Serialize native/socket ownership, close on every terminal path and join workers before replacement; release the process lease only after transport cleanup. JVM/native cleanup is not guaranteed erasure of all copies. |

The earliest local/session/code/review/I/O deadline wins. Existing 60-second
inactivity is not suspended for the five-minute review ceiling or a long KDF.
Started atomic storage work may finish after UI Lock; its late completion cannot
reopen plaintext or restore approval. Separate
[protocol](protocol-state-v1.md), [session owner](session-owner-v1.md),
[storage activation](activation-v1.md) and [commit](commit-boundary-v1.md)
contracts define implemented and remaining responsibilities.

## Current evidence and remaining gates

The [2026-11-30 checkpoint](../testing/transfer-native-lifecycle-2026-11-30.md)
records actual native/JNI, sanitizer, export and physical product-binding checks.
It also records an incomplete physical Keystore/KDF run; it is not a full
physical-session or paired-app result. Core close_notify retention still requires
a coordinated Desktop adapter/source-pin update: the inspected Desktop adapter
closes its handle on every negative native I/O result.

Receiver UI, native/socket/session orchestration, supported Wi-Fi/NSD/permission
paths, phone-off/no-Internet LAN operation, manual addressing/firewall behavior,
interrupted durable save/restart and actual Desktop-to-Watch timing remain
integration gates. Host/local-pair performance cannot pass the paired timing gate.
Complete T0–T12 evidence and wrapper/PAKE/importer/TLS composition review remain
required before real-secret release. Upstream security-fix assessment, malicious
TLS profiles, replay and mixing coverage must be reported at their actual scope.

This change only reconciles documentation against supplied v0.3 and current
source/evidence, reviews scenario boundaries and checks relative links/whitespace.
It adds no format, KDF, shared AGENTS standard, network permission or runtime
change, and claims no new runtime/platform tests. New vulnerability details still
follow the private [security policy](../../SECURITY.md).
