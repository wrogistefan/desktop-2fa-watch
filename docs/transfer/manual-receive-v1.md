# Experimental manual receive route (#111)

Only the explicitly selected receiverDebug variant exposes Receive from Desktop
in a manually unlocked, writable v2 main vault. Activation of v1 storage remains
separate consent and does not receive accounts. Read-only recovery, loading,
storage errors and ordinary debug/release cannot start a receive attempt.
The native-enabled/default-disabled provider is selected at compile time without
reflection. Its function is passed lazily to the existing controller and called
on the worker after reservation and strict CHALLENGE validation. The default
implementation cannot load JNI. No PAKE/TLS/provider or vault format is changed.

## Explicit local flow

Open the experimental screen, enter the Desktop IPv4/port, then tap Connect.
Android 17/API 37 requires ACCESS_LOCAL_NETWORK for this direct-address path
under targetSdk 37, following the [Android permission guidance](https://developer.android.com/privacy-and-security/local-network-permission).
If absent, the local action requests permission without reserving or starting
Wi-Fi/socket/native work. The result changes only fixed UI text and pending state;
it retains no endpoint, session, code, approval or start callback. A new Connect
tap rechecks current permission and session authority. Denial never falls back
to another network. If the system dialog causes lifecycle Lock, manually unlock
and reopen the screen. No background permission result can restore consent.

The existing controller reserves the process slot before explicit Wi-Fi and TCP,
uses expectedSid=null only for this deliberate manual selection, validates
CHALLENGE, then issues a transient code. Enter it on Desktop. Full guarded TLS
still precedes all application frames. Review/Approve remains the exact existing
candidate route; connecting, permission and code entry never approve accounts.
No discovery is added by this issue.

Each form/attempt/retry view has an opaque identity in addition to the session
generation. Queued Connect, Cancel, Lock or Retry callbacks cannot act on a later
view even in the same unlocked session. The receive-opening pairing owner keeps
its original used-attempt count across explicit, fully joined retries. No retry
is automatic; a new form after a retry contains no restored target. The helper
closes when the screen ends; Activity recreation ends that opening and requires
manual unlock/new local entry rather than restoring it.

The progress screen shows the pairing display only while the current session is
interactive/focused/resumed and the controller is pairing or entering its channel.
The controller checks display authority before lazy provider initialization and
rechecks it after that worker returns,
immediately before issuing a code; losing focus during that worker step cannot
publish a new display or consume a PAKE attempt.
Focus loss/Pause destroys the controller's display copy; it is not redisplayed on
return. Authentication and termination destroy it through existing ownership.
Code rendering requires transient JVM String copies; no guaranteed erasure is
claimed. No code, target, receive owner or approval is put in saved instance state.

Verified SAVED state is separate from REVIEW and connection closure. The UI shows
verified fresh-save counts when available and never invents success on a closed
channel. During saving, Stop/Lock warns that a publication already begun cannot
be undone; existing receipt/unknown-outcome recovery remains authoritative.

## Teardown and retained cleanup

Stop/Back ends the local view and requests logical stop without acknowledging
physical closure. Lock clears the session first, then requests stop. Workers
still join and release resources under the controller; only then can its root
reservation be released. Scope disposal stops the opening and clears its budget.
Session-change observation and attempt joining use the explicit UI dispatcher,
even when the parent supplies a worker dispatcher. Parent cancellation closes
the view and rejects later local starts; it does not create a replacement scope.
Lifecycle cancellation does not transfer a continuing receive session to a process
scope. Only failed close-only resource records use the existing process owner.

Retry transfer cleanup is available in the form, progress, unlock, startup and storage-error
states, as well as main. It captures the current opaque cleanup ticket and cannot
retry PAKE/storage or release a successor record. New reception is blocked until
the existing owner confirms closure. Stop/reopen during a still-joining attempt
can show an unavailable/busy result; it never bypasses the root reservation.

## Build, compatibility and remaining gates

TRANSFER_RECEIVER_ENABLED is false in defaultConfig and true only in receiverDebug.
Merely enabling the Gradle carrier flag does not enable reception in debug/release.
The existing receiver-only manifest permissions and SYNTHETIC marker remain.
CI checks default/native/receiver compilation and packaging plus the per-variant
flag values. Provider/source-set and receiver UI paths trigger those checks.

No shared AGENTS standard, wire/vault format, crypto/KDF/TOTP, Desktop API, backup
policy or migration change. Existing password/v2 activation and receipt retention
apply. Real-secret reception/release remains gated by final T0–T12, upstream/profile
security review and paired Desktop/platform acceptance. Emulator fake-permission
tests do not establish real API 37 permission picker/revocation or radio/JNI/OEM
behavior. See the [execution report](../testing/manual-receive-2026-12-02.md).
