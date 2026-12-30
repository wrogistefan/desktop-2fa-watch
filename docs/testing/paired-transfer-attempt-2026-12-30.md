# First paired attempt: interruption diagnosis — 2026-12-30

## Report and artifact

The owner reported a failed Desktop → Watch transfer, suspecting Watch sleep.
Receiver source/build: local `e2fe7f8517b7d3ba061e993a50e8a84f975df7cf`,
receiverDebug, APK SHA256
`9d4e6be568650e22d4624ee43f68e2895c363f03518257ab5cb395d3429a5d92`;
see [build and setup evidence](password-confirmation-2026-12-30.md).
The planned batch was one synthetic Lab account; actual batch count, approval
stage and Desktop result remain owner-confirmation pending.

## Read-only evidence

ADB identified the same single Samsung SM-L705F/API 37 device. Diagnostic
scripts read bounded Android events/crash buffers and package exit information
in memory, outputting only timestamps, allowlisted lifecycle/power fields and
exception class names. No raw log dump, screenshot, vault, pairing code, key,
otpauth URI or generated TOTP was read into reports. No transfer was retried,
reset performed, network permission changed or background continuation added.

Observed device event timestamps, local device time on 2026-12-30:

| Time | Event |
| --- | --- |
| 19:03:20.947 | Watch application onPause |
| 19:03:21.138 | Screen off event |
| 19:03:21.209 | Watch application onStop |
| 19:03:31.028 | Screen on event |
| 19:03:51.560–565 | Watch application onStart/onResume |
| 19:04:38.529 | Watch application onPause |
| 19:04:38.749 | Watch application onStop |
| 19:04:38.761 | Screen off event |

At diagnosis around 19:06, power state was Dozing and last sleep reason was
timeout. No Watch exception class appeared in the bounded crash buffer. Package
exit history contained no exit after 18:43:23; that prior exit was USER REQUESTED
during the isolated setup test, preceded by the package update at 18:40:24.
These observations support a screen-timeout/lifecycle interruption rather than
an observed application crash. They do not correlate the exact protocol phase
or prove absence of all failures outside the inspected buffers.

## Interpretation and limits

MainActivity invalidates the vault/receive session on ACTION_SCREEN_OFF and
onStop; VaultSession lock clears authority and the manual receiver closes.
Thus an active receive attempt cannot continue across these events. This is
the existing accepted session policy, not evidence that the vault was damaged.
Independently, 60 seconds without local user input expires the session; incoming
network activity does not renew it. Keeping the display on alone does not
override that inactivity deadline.

The production transfer UI does not write a phase/payload diagnostic log in the
reviewed sources. The permission-safe system events cannot establish whether
the owner approved an offer or whether a durable save completed before closure.
No success, no-save, or retry-safe claim can be made from sleep alone. If approval
or save already began, the existing unknown-result/status semantics still apply.
Do not silently resend or treat a new session as recovery of the previous result.

| Scenario | Current result |
| --- | --- |
| First paired one-account transfer | INTERRUPTED; owner later confirmed no Approve action before interruption |
| Subsequent one-account transfer | PASS for explicit approval and confirmed save; see follow-up below |
| Durable save after reopening | PASS — owner confirmed unlock and the original transferred entry after the later receiver update |
| Deliberate rejection | NOT RUN |
| 50-account transfer | PASS for owner-observed transfer/confirmed-save counts: 49 added, 1 skipped; detailed per-entry/persistence checks remain unverified |
| Controlled loss/status-before-retry | NOT RUN; accidental screen-timeout interruption observed |

No code change or build/test run was needed for this diagnostic step.
Documentation whitespace checks passed.

## Owner-observed successful follow-up

The owner subsequently confirmed approving the account and observing successful
save on Watch. Their Desktop screenshot shows manual-address mode, a single
`synthetic-lab-01` account (Synthetic, SHA1, six digits, 30 seconds), and
`Confirmed saved: 1 / 0 added / skipped`. This records **PASS for the observed
one-account paired approval and confirmed-save path**, not the complete paired
acceptance suite. No pairing/TOTP value or secret is recorded.

The same screenshot also shows the generic connection-or-cleanup error warning.
Record this as a separate unresolved issue after/alongside the confirmed-save
result; it does not negate an authenticated saved receipt or authorize resending.
The screenshot alone cannot distinguish transport closure, resource cleanup or
another underlying cause. Do not mark cleanup as passed. No Desktop code was
changed, and no new receiver build was installed for this follow-up.

The owner later confirmed successful unlock and presence of the original
transferred entry after installation of the usability build at
`8882bf5191a3808a8ad40f66ad8e6bfd7c999b6a`. This is **PASS for owner-observed
persistence across update/process restart and manual unlock**. It is not an
agent inspection of the vault or a new transfer on that build. At that checkpoint
the 50-account trial was planned; the subsequent completed result is below.
Decline and controlled loss/status-before-retry remain **NOT RUN**.
No public issue, PR or release was created by recording this result.

## Owner-observed 50-account transfer

The owner subsequently completed the synthetic 50-account trial on the installed
usability receiver and reported success: **49 added, one skipped**, as expected
with the prior synthetic entry already present. The supplied Desktop screenshot
independently shows `Confirmed saved: 49 / 1 added / skipped`. This records **PASS
for the observed 50-account transfer and confirmed-save counts**. The owner also
reported improved Watch/display behavior. No APK was installed or changed during
the separate visual-proposal task.

The owner reported unexpected errors at session termination on both applications.
The supplied screenshot shows the confirmed-save state, not those later errors;
their exact text/cause remains unverified. Keep terminal connection/resource
cleanup **OPEN**, independently of the confirmed save; no automatic resend or
rollback inference follows. No new log capture, retry or remediation was performed
because the owner asked to review the graphics next.

An individual parameter comparison for all 50 entries, final Watch count after
reopen, 50-entry persistence after restart, deliberate rejection and controlled
loss/status-before-retry have not been independently confirmed. Do not treat this
paired success as complete acceptance or issue closure.
