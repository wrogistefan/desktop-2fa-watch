# Watch plaintext startup codec

`TransferPreflight` implements the Watch-side pre-TLS message schemas from
[specification v0.3 section 4](desktop-2fa-transfer-v0.3.md), wire v1. It encodes
START, PAKE_A and RESUME, and validates CHALLENGE, PAKE_B and RESUME_OK. It has no
socket, native call, pairing-code generation/display, retry loop or app entry
point. Ordinary builds remain offline and optional JNI remains default-off.

Frames are capped at 2048 bytes before JSON parsing; the existing `TransferFrames`
must be called with this limit to reject oversized prefixes before body allocation.
Exact reads retain following bytes when PAKE_B and TLS arrive in one TCP read
window. This does not implement socket write/read watchdogs.

Strict UTF-8/JSON, exact fields/type/direction/version, lowercase 32-character
hex IDs and exact profile checks reject malformed or mixed messages. CHALLENGE
must echo the local wid and advertised expected sid. Explicit manual mode sends
`expected_sid:null` and may accept a new sid, which remains untrusted until full
native TLS authentication. Manual mode never weakens profile or wid checks.
PAKE_B and RESUME_OK must bind both sid and wid. Application READY/OFFER/ERROR
messages are not accepted as plaintext startup responses; the authenticated
`TransferWire` codec does not accept RESUME_OK as application data.

Public PAKE messages require exactly 32 decoded bytes and canonical padded
44-character Base64, including canonical trailing bits. This codec validates
encoding only; BoringSSL still validates the point and computes/authenticates the
exchange. The caller owns and must clear a returned PAKE_B array when finished.
Outgoing point encoding and payload parsing use private copies without modifying
caller buffers. Exceptions contain one static diagnostic, without input/cause.
That is not proof of erasure of immutable/runtime copies or safe peer logging.

No code, PAKE credential, received account or approval is stored. Native ownership,
single-use code policy, at most three attempts, complete-frame/handshake deadlines,
original START/session lifetime, local inactivity, bounded reconnect, fresh TLS
and STATUS ordering remain obligations of the future transport/session adapter.
Passing CHALLENGE/RESUME_OK validation is never authentication or local consent.

No existing storage or wire version changes, data migration or Desktop format
change is needed. Incorrect startup fails closed instead of attempting another
profile. Shared negative/profile/fragmentation vectors and the actual product
transport must be exercised before claiming paired interoperability. Unit parser
fixtures are public synthetic bytes, not valid-PAKE/authentication evidence.

Verification is recorded in the
[startup codec report](../testing/transfer-preflight-2026-11-30.md). Native,
socket/Wi-Fi/permission, lifecycle and paired-app gates remain separately open.
