# Replacement-channel integration regression — 2026-12-01

## Finding and change

An initial composed receiver reconnect test reached EOF instead of fresh HELLO.
The new bridge observed the previous socket's DISCONNECTED abort metadata and
could consume its queued CloseChannel before fresh TLS authentication rearmed
the protocol owner. This is an integration gap in the still-disabled receiver,
not evidence of an enabled account-reception exploit.

The bridge now leaves a replacement handshake under the native deadline while
the protocol is DISCONNECTED and gates the output consumer until fresh native
authentication passes the existing UI/session guard. CLOSED/Lock still aborts
immediately. A disconnected socket's output cannot terminate the replacement
handshake. Optional UI authentication notification runs after that guard; it
allows the receiver to hide and dispose its pairing display at authentication.

Joined bridges detach input/authentication callbacks before a close-only record
can be retained by process cleanup, avoiding retention of an Activity callback.
No wire/storage format, KDF, permission, migration or Desktop change is made.

## Verification

Final focused bridge/controller/cleanup regressions passed: 23 cases, zero
failures/errors/skips. Full `.\gradlew.bat :app:testDebugUnitTest
:app:assembleDebug --stacktrace` passed in 9m 7s: 593 cases, zero failures/errors,
two skips (Windows symlink creation and opt-in actual pinned Desktop bridge).
The ordinary offline/no-native APK guard passed. This full result includes the
dependent controller worktree, rather than proving an isolated PR head.

The standalone regression uses a real loopback socket with the actual protocol
and session adapter, a scripted native port and synthetic in-memory v2 storage.
It disconnects an authenticated first channel, reserves fresh TLS, starts a new
bridge over a new socket and requires a fresh HELLO and correctly flushed error.
This does not establish real JNI, device or paired-application acceptance.
