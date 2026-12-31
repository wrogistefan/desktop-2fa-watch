# 0.4.1 manual input continuity — 2026-12-31

Status: **deferred by owner, neither candidate accepted, no 0.4.1 publication**.
The owner reported that suggestions disappeared
in 0.4.0, but service/account names stopped at one character on the Samsung keyboard.
The earlier flags-only regression did not exercise incremental typing.

`configureManualAccountEditor` cleared the initial surrounding text after Compose
created the input connection. Preserve Compose's text/selection instead; keep
literal input variations, no suggestions/correction/completion, no personalized
learning and window-root Autofill exclusion. No protocol/KDF/vault/save-result
or attempt-budget change is introduced. Version code 6, version 0.4.1, with the
receiver-synthetic suffix and unchanged debug certificate/update path.

The new native regression uses only fixed synthetic names and actual
InputConnection commits. It enters a first character, recreates focus/input,
checks that the existing prefix is preserved in EditorInfo, then appends each
remaining character in both service and account fields. It never opens a vault
or logs entered/context text. Baseline 0.4.0: **FAIL**, 1 test / 1 failure in
4.918s at the preserved-prefix assertion, confirming the context regression.

The 0.4.0 API-level Kilo finding was correctly rejected (the method is API 30),
but its use was unnecessary and behaviorally wrong here; API availability did
not establish correct IME behavior. The follow-up removes it for that reason.

Post-fix physical keyboard class: **3/3 PASS in 10.590s**, including the exact
new regression that failed before the one-line correction. Existing no-suggestion,
no-completion/correction/learning and window-root Autofill assertions still pass.
Receiver build and packaging verifier pass. The in-place install succeeded;
Android reports version code 6 / `0.4.1-receiver-synthetic`. No uninstall/reset.
Candidate APK: `app/build/outputs/apk/receiverDebug/app-receiverDebug.apk` in the
isolated release worktree, SHA256
`0b968186ccfa78d84b7854e4be2e80e68c89109b286a999afd89ec686e22285e`.

Full JVM/offline checks, owner confirmation and final-head CI/review remain
pending at this checkpoint; the release receipt records their final status and
exact merge/tag commit. Original v0.4.0 APKs/checksums are retained rather than silently replaced.
The separate terminal-error issue #114 remains open.

## First-candidate rejection and consistent-mode follow-up

The owner reported that the first 0.4.1 candidate still stopped after one letter.
Its 3/3 tests established the restored context contract, not the Samsung touch
keyboard's complete behavior. That candidate is not accepted or published.
A new production-MainActivity fixture with an isolated vault passed multi-character
system key dispatch even before the next change (1/1, 31.540s); this does not
simulate tapping keys on the vendor's touch keyboard.

The next candidate removes the mismatch between Compose's ASCII/email type and
the forced visible-password EditorInfo type. Names/revealed keys choose URI
(non-prose literal entry) in Compose, while the interceptor preserves that type
and only clears correction/completion/capitalization flags and adds no-suggestions.
Hidden setup keys retain Compose's password type. Context remains intact and
Autofill exclusion/learning flags remain. This is an input mode, not URL validation.
The now-unneeded WearPasswordInput suppression is removed.

Native keyboard/production-dispatch suite for this candidate: **4/4 PASS in
39.185s**. Real Samsung touch-keyboard owner confirmation is pending and remains
the essential additional check; the PR is draft until this behavior is resolved.

## Final owner decision

The second candidate also failed the actual Samsung touch-keyboard check:
input still stopped after one letter and suggestions returned. The owner asked
to leave this as known issue #115 and gather public feedback from other watches,
rather than prioritize manual entry now. Do not equate programmatic InputConnection
or hardware/system key-dispatch PASS with the vendor's touch-editor behavior.

Keep the evidence and branch for investigation, close the unverified-fix PR,
and retain v0.4.0 as the published baseline. Restore that exact APK on the test
watch using the same signature and a data-preserving debug downgrade; storage,
model, transfer, VaultSession and native blobs were verified identical to v0.4.0.
No reset or uninstall is authorized/needed. APK 0.4.0 SHA256 remains
`51789da451ea942fb2b3a10b173c80c1a40d19a61b3032ee4de5b1eefaf10569`.

Rejected candidates: initial context-only APK SHA256
`0b968186ccfa78d84b7854e4be2e80e68c89109b286a999afd89ec686e22285e`;
consistent URI-mode APK SHA256
`ada127b2f40fcc1ef40132ae214ee28b2063e90890ab7243af64b2df1156a291`.
Local full JVM check before the URI investigation passed 638/0/2 in 4m47s.
These results establish only their stated scope and do not close #115.
