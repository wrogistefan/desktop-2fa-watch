# 0.4.1 manual input continuity — 2026-12-31

Status: validation in progress. The owner reported that suggestions disappeared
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
