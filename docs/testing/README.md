# UI Test Reports

The [0.4.1 manual-input follow-up](release-0.4.1.md) records the owner-observed
one-character regression, its failing 0.4.0 input-connection reproduction and
the corrected multi-character/refocus tests. Earlier 0.4.0 flags-only results
did not establish text continuity.

The [0.4.0 preparation report](release-0.4.0.md) separates earlier physical
transfer observations from checks on the new native visual implementation.

The [private receiver usability follow-up](receiver-experience-2026-12-30.md)
records progress animation, screen-on ownership and the owner-approved temporary
15-minute test-session policy, with explicit security and validation limits.

The [first paired-attempt diagnosis](paired-transfer-attempt-2026-12-30.md)
records an initial screen-timeout interruption and a subsequent owner-observed
one-account confirmed save and persistence after a later update/reopen, followed
by an owner-observed 50-account confirmed save (49 added, one skipped). Terminal
cleanup errors, full 50-entry persistence/parameter checks and controlled recovery
remain unresolved or unverified.

The [password confirmation follow-up](password-confirmation-2026-12-30.md)
records the local setup fix, complete JVM checks, physical isolated setup/unlock
test and replacement receiver APK. It does not establish paired transfer.

The [2026-12-30 private paired-test preparation](paired-receiver-preparation-2026-12-30.md)
records receiver source, live CI/review checks, local packaging and device setup.
Physical transfer scenarios remain NOT RUN until separately observed.

The [experimental manual receive checks](manual-receive-2026-12-02.md) cover
local permission/attempt ownership, actual MainActivity routing with synthetic
ports, cancellation and offline build separation. They do not establish real
permission-dialog, LAN/JNI, physical or paired Desktop acceptance.

The [manual-address component checks](transfer-manual-address-2026-12-02.md)
record JVM validation and five passing read-only Wear emulator UI cases. They
do not establish receiver routing, permissions or physical/paired acceptance.

The [2026-12-02 physical review checks](transfer-review-physical-2026-12-02.md)
record isolated Watch review/component, approval, Cancel/Back, Lock and screen-off
tests, initial harness failures and final results. They are local UI/storage
evidence, not paired Desktop/network or complete ambient acceptance.

The [review route checks](transfer-review-route-2026-12-02.md) cover exact
candidate callbacks, invalidation and successor-safe cleanup. The actual
MainActivity UI test is compiled; device execution remains NOT RUN.

The [Kilo follow-up inventory and verification](kilo-review-follow-up-2026-12-01.md)
accounts for all 49 inline threads from PRs #82–#100, distinguishes existing
fixes from unmerged follow-up changes, and records justified retained behavior.

The [attempt-lifetime checks](receive-attempt-lifetime-2026-12-01.md) verify a
second explicit attempt keeps its screen budget and survives the old Stop.

The [explicit activation UI checks](transfer-activation-ui-2026-12-01.md) verify
decline/Lock preservation and local migration with an unchanged encrypted copy.

The [receive controller composition checks](receive-controller-2026-12-01.md)
cover guarded startup, code disposal, reconnect, Lock and retained failed cleanup.

The [pairing deadline checks](transfer-pairing-deadline-2026-12-01.md) distinguish
the code-entry wait from complete-frame and remaining native PAKE/TLS budgets.

The [channel cleanup regression](transfer-channel-cleanup-2026-12-01.md) covers
the retained transport close capability and composition with process cleanup.

The [process cleanup checks](transfer-cleanup-owner-2026-12-01.md) cover retained
failed-close records, actual root reservation and physical Activity replacement.

The [pairing-screen owner checks](pairing-screen-2026-12-01.md) cover the internal
three-attempt budget and code lifetime, separately from future UI/native checks.

The [receiverDebug packaging checks](receiver-debug-2026-11-30.md) distinguish
the explicitly network-enabled synthetic build from ordinary offline APKs.

The [Wi-Fi lease checks](transfer-wifi-lease-2026-11-30.md) cover scripted network
ownership and Android adapter compilation, separately from actual Wi-Fi tests.

The [receive reservation checks](transfer-reservation-2026-11-30.md) cover one
slot before SID, delayed binding, stale ownership and Android Main cancellation.

The [foreground OFFER preparation sample](transfer-preparation-timing-2026-11-30.md)
records one real Watch timing without treating it as full receiver acceptance.

The [startup socket checks](transfer-startup-socket-2026-11-30.md) cover numeric
addressing, mandatory binding, fixed deadlines, exact reads and socket handoff.

The [channel/session link checks](transfer-channel-session-link-2026-11-30.md)
exercise actual protocol/session logic over JVM loopback with scripted crypto.

The [TLS framing/socket worker checks](transfer-tls-pump-2026-11-30.md) distinguish
scripted framing, real JNI host loopback and the physical synthetic pump check.

The [native-channel worker checks](transfer-native-channel-2026-11-30.md) cover
scripted JNI lifecycle/deadline boundaries separately from real transport tests.

The [physical pump/Keystore checkpoint](physical-transfer-pump-2026-11-30.md)
records the corrected ARM JNI/frame pass, isolated key-loss pass and final
ordinary-app restoration checks without replacing earlier reports.

The [2026-11-30 startup codec report](transfer-preflight-2026-11-30.md) records
synthetic pre-TLS schema/context/framing checks, separately from authentication.

The [2026-11-30 native lifecycle/device checkpoint](transfer-native-lifecycle-2026-11-30.md)
tracks current work and explicitly distinguishes incomplete runs from passes.

The [migration backend report](vault-migration-backend-2026-11-12.md) records
copy/publication fault tests and actual Desktop v2 rejection/v1 recovery reading.

The [vault v2 codec report](vault-v2-regressions.md) records storage/receipt
regressions and distinguishes them from pending migration and transport gates.

The [physical SM-L705F report](physical-watch-2026-11-11.md) records current
synthetic device runs, initial fixture failures and remaining manual/measurement
checks. It does not close the physical roadmap gates.

The [KDF measurement protocol](kdf-measurement-protocol.md) prepares the opt-in
synthetic harness; actual physical measurements remain the final #30 gate.

The [dated Wear integration report/checklist](wear-integration-2026-11-09.md)
records the current #37 emulator pass and explicitly unperformed physical phase.
It does not close the hardware gate or turn older device reports into new evidence.

The [screen-exposure assessment](screen-exposure-2026-11-09.md) distinguishes
secure-window protection from task previews and unverified physical ambient behavior.

The [lookup report](lookup-regressions.md) records #35 exact-name precedence,
ambiguity-safe removal and reordered/null/duplicate JVM regressions.

The [batch report](batch-regressions.md) describes #36 immutable proposals,
serialized competing sessions and encrypted whole-batch save/failure checks.

The [pinned interoperability corpus](../../app/src/test/resources/interop/README.md)
records D1 #28 source/dependency provenance, synthetic fixtures and hash checks.
It does not claim a cross-language/device run; that execution is D2 #29.

The [interoperability execution report](interop-regressions.md) separately records
D2 actual pinned Python/Kotlin fields, codes, both directions and rejection checks.

The [session ownership report](session-regressions.md) records #25’s password-only
sessions, late I/O and synthetic Activity/process recreation checks. The
[lifecycle report](lifecycle-regressions.md) records #26 automatic locking and
emulator IME checks. Physical-watch integration remains #37.

The [cache outcome and immediate Lock report](cache-outcome-regressions.md)
records #23's isolated Keystore-loss and production-screen checks. It does not
replace the later integrated lifecycle/physical-watch checks in #37.

The reports record functional checks using synthetic vaults, including their
scope, input method, screenshots, and limitations. They complement the JVM unit
suite and do not replace an automated UI suite or a usability study.

| Environment | Report | Main limitation |
|-------------|--------|-----------------|
| Large Round Wear OS emulator, 454 × 454 | [Emulator UI validation](wear-os-emulator.md) | Software keyboard temporarily disabled for scripted entry |
| Galaxy Watch Ultra SM-L705F, 480 × 480 | [Physical-device UI validation](galaxy-watch-ultra.md) | Samsung's fullscreen editor hides the wizard heading |

Both environments covered account setup, validation, draft navigation,
save/cancel behavior, legacy duplicate entries, scrolling, and manual locking.
The Ultra pass additionally exercised the native Samsung Next/Done controls.

Storage/cache changes for #4/#5/#6 have a separate
[regression report](vault-cache-regressions.md). Its JVM and Android checks do not
replace the historical UI reports or constitute a new physical-watch UI pass.

The [TOTP error-rendering report](totp-error-regressions.md) records the separate
#15 generator and isolated Compose component checks and their device limitations.

The [startup regression report](startup-regressions.md) records #19's resolver,
create-only integration and isolated retry component checks. It is separate from
the historical full-app UI passes above.

The [replacement regression report](replacement-regressions.md) records #20's
injected I/O matrix and Android atomic-replacement checks, without claiming
physical power-loss durability or complete restart recovery.

The [restart recovery report](recovery-regressions.md) records #21's conservative
read-only decision table and separate-process tests. It does not claim automatic
promotion, writable repair, full-app lifecycle validation or power-loss safety.

The [save-outcome report](save-outcome-regressions.md) records #22's commit/
verification distinctions and storage-review feedback after post-save errors.

The [recovery path follow-up](recovery-path-regressions.md) records the assessment
of late #46 review findings, no-follow opens, changed selections and debug-host
containment tests, including the limits of metadata-based checks.

- [Watch migration-copy recovery, 2026-11-12](migration-recovery-2026-11-12.md): metadata inventory and explicit read-only opening; final run/device limitations are listed in the report.
- [Isolated Watch transport PoC, 2026-11-12](transfer-watch-poc-2026-11-12.md): synthetic-only standalone harness, executed JVM/Windows checks and pending device gates.

- [OFFER foundations, 2026-11-12](transfer-offer-foundations-2026-11-12.md): offline parser/planner and shared synthetic vectors; receipt/save integration remains pending.

- [Transfer publication backend, 2026-11-13](transfer-commit-2026-11-13.md): local approval gate, actual receipt verification and fault regressions; device tests deferred to final acceptance.

- [Transfer session integration (2026-11-13)](transfer-session-2026-11-13.md): synthetic ownership, consent and Lock/cancellation checks.

- [Transfer wire codec checks (2026-11-13)](transfer-wire-2026-11-13.md): strict schemas, exact bytes and bounded synthetic streams.

- [Transfer activation session checks (2026-11-13)](transfer-activation-2026-11-13.md): explicit consent, stale baselines and Lock during migration.

- [Transfer protocol and STATUS (2026-11-13)](transfer-protocol-2026-11-13.md): synthetic state transitions, real encrypted read-only queries and Lock/cancellation boundaries.

- [Transfer owner adapter (2026-11-13)](transfer-owner-2026-11-13.md): synthetic end-to-end protocol/session integration and blocked-writer/lifecycle cases.

- [Optional native app packaging (2026-11-13)](transfer-native-app-2026-11-13.md): generated APK identities, ABIs, exports, licenses and off/on/off isolation.

- [Transfer review component — 2026-12-01](transfer-review-ui-2026-12-01.md): metadata and prepared UI coverage; device checks NOT RUN.
