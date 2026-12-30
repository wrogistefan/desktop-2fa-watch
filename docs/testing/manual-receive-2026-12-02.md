# Experimental manual receive integration checks — 2026-12-02 (#111)

## Scope and threat analysis

The real MainActivity now composes the existing manual-address form, guarded
receive controller, review route and close-only cleanup UI. Only receiverDebug
enables the entry. Ordinary debug/release remain offline; merely selecting the
receiver Gradle carrier flag does not enable reception in those variants.

The new authority boundary is local entry → permission → explicit Connect.
Permission results cannot carry an endpoint or continuation. Every start rechecks
the current opaque view, session generation, writable v2 state, deadline, current
permission and cleanup ownership. No endpoint/code/approval is restored. Old form
callbacks cannot control an attempt or a successor opening. Native initialization
remains lazy after reservation and validated CHALLENGE. Focus is checked again
after provider initialization before code issuance; losing it at that boundary
cannot publish a new code or consume an attempt. Focus loss hides an existing
display without refunding its screen budget. Explicit retries wait for joined
work and preserve the original three-attempt budget.

Stop/Lock/cancellation clears the view and requests stop, without acknowledging
physical closure. The existing controller joins workers and retains failed
close-only capabilities under the process cleanup owner. Cleanup UI uses exact
tickets; it cannot start authentication, write storage or release a successor.
Session-change observation and joining stay on the explicit UI dispatcher even
when a parent supplies a worker dispatcher. Parent cancellation ends local consent.

No protocol/cryptographic/KDF/vault format, migration, backup or Desktop API
change. Existing review approval and storage outcome handling remain authoritative.
This analysis and the tests are not a security audit. Rendering makes transient
JVM String copies; guaranteed erasure is not claimed.

## Local checks

The repository Wrapper uses `--gradle-user-home C:/Users/lukas/.gradle` on this
Windows machine.

- `:app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest --stacktrace`:
  passed in 9 min 15 s: **627 cases, zero failures/errors, two expected skips**
  (Windows symlink and opt-in pinned Python bridge). Both APKs built. The subsequent
  layout-only change moves notices inside the form's scroll container; final
  source compilation and isolated APK builds also pass.
- Focused classes: ManualReceiveSessionTest covers permission without reservation,
  stale/repeated actions, Lock, busy root lease until physical completion,
  three-attempt budget, hidden display, expiry, locked/v1/disposed state, cleanup,
  explicit UI confinement and parent cancellation. VaultReceiveControllerTest adds
  focus loss during lazy provider creation. Its authenticated-deadline test now
  sends synthetic PING/PONG while advancing time; a single three-minute jump also
  expired the unrelated inbound-idle budget and produced a failed assertion.
- Native-enabled debug, receiverDebug and receiver AndroidTest Kotlin compilation:
  passed for `:app:compileDebugKotlin :app:compileReceiverDebugKotlin
  :app:compileReceiverDebugAndroidTestKotlin` with both options enabled and the
  clean pinned BoringSSL checkout. Generated flags confirm ordinary debug false
  and receiverDebug true. This is compilation, not a local all-ABI native APK build.
- Default offline/no-native APK verifier passed. Workflow YAML parsed successfully.

## Wear emulator checks

Read-only, no-snapshot Wear_OS_Large_Round API 37 emulator, 454×454. Separate local
application ID `org.desktop2fa.desktop.watch.receivecheck20261202` and matching
test ID, selected only by an untracked local Gradle init script. Only these own
packages were installed. Each test created an encrypted empty synthetic v2 vault
in its isolated cache directory and asserted that its bytes were unchanged.
No user's vault or physical Watch was accessed.

`ManualReceiveRouteDeviceTest` exercises actual MainActivity navigation with
synthetic permission and attempt ports, plus the real process reservation:

1. Ordinary app has no Receive entry.
2. Permission grant alone does not start; another Connect is required; Lock clears
   the code, session and receive route.
3. Activity recreation restores neither pairing nor local receive consent.

An initial run passed 2/3: the test did not scroll the lazy main list to materialize
the Receive entry. After correcting that harness, runs passed 3/3 (186.126 s and
82.472 s). The run after explicit UI/cancellation regressions passed 3/3 in
165.075 s. The final run after moving notices into the scroll container passed
3/3 in 126.014 s. Its first installation attempt failed while the fresh emulator
was still booting; retry after boot/package-service readiness installed both own
packages successfully. This was an environment/setup failure, not a passing test.
Both own packages were uninstalled and the own emulator stopped after execution.
These are controlled integration UI tests, not real LAN/native transfers.

## Remaining acceptance

Not run here: real API 37 permission dialog/revocation, actual Wi-Fi loss/routing,
radio/OEM behavior, real JNI over the LAN, paired Desktop→Watch approval/save,
physical Watch/ambient acceptance or final T0–T12. CI must check ordinary/native/
receiver packaging and all three native ABIs for the actual PR head; Kilo summary
and inline threads must also be clear before merge. Real-secret reception/release
remains gated by those final paired/platform/security checks.

At 17:02 UTC GitHub's [official status](https://www.githubstatus.com/api/v2/summary.json)
reported an ongoing Actions/Webhooks incident, including workflow runs delayed or
failing to start. PR #112 showed no CI runs or Kilo review when checked, including
after explicit dispatch of the existing Android/native workflows. No green-CI or
clean-Kilo claim is made for that observation; merging remained blocked on those
actual-head results.

## Kilo follow-up after delayed GitHub processing

Android CI run 46932991424 and all-ABI native packaging run 46932993466 eventually
passed for de4f717. Kilo then reported three findings; a green Kilo check alone
was not treated as approval:

- Provider initialization now has a UI focus check before the worker begins,
  retaining the post-worker check for focus lost during initialization. A new
  regression requires zero provider/native calls and zero attempts when focus
  has already been lost. The existing during-initialization regression remains.
- The pairing owner exposes one MAX_ATTEMPTS constant, shared by its guards and
  the manual coordinator. The limit remains three; no protocol change.
- Automatic connection after permission grant is deliberately not adopted:
  issue #111 requires permission results to retain no endpoint/start continuation
  and requires a fresh explicit Connect action. The code at the request site now
  explains that OS permission is not local receive consent. Existing JVM and
  MainActivity UI tests verify this security boundary; it is not a new product
  decision or a permission-result callback that can revive a locked session.

Focused Wrapper regression passed 34/34 (ManualReceiveSessionTest 12,
VaultReceiveControllerTest 15, TransferPairingScreenTest 7), with no failures,
errors or skips; `:app:assembleDebug` also passed. Actual-head CI/re-review
results follow when available. The final UI behavior is unchanged by this
follow-up; no new device execution is claimed.
