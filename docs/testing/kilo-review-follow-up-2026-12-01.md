# Kilo review reconciliation — 2026-12-01

Tracking: [issue #101](https://github.com/wrogistefan/desktop-2fa-watch/issues/101).

Baseline: `3c0057890a30f26c4acf864be6cb400dc2d15625` on main. Scope is PRs #82–#100, including their inline findings and Kilo summary comments. The owner requires a separate follow-up PR and explicit acceptance before merging. A green Kilo check is not evidence that its findings were implemented.

## Dispositions and approval boundary

- **A — Already addressed:** implementation/evidence is already on the baseline main.
- **F — Follow-up change:** implemented only on this follow-up branch until its PR is accepted and merged.
- **R — Retained with rationale:** the proposed change is declined with a specific contract/code/test reason; this is a review decision requiring owner acceptance, not a silent omission.
- **N — Not a finding:** technical bot test comment.

Every original thread has a separate row, including duplicate findings. No original thread is marked fixed on main on the strength of an unmerged follow-up. Acceptance of an R decision and final thread resolution remain explicit review work. No substantive finding is silently deferred.

## Comment-by-comment inventory

### PR #84

| Original comment | Disposition | Decision and evidence |
|---|---|---|
| [84.1: Test comment](https://github.com/wrogistefan/desktop-2fa-watch/pull/84#discussion_r4750377465) | **N** | Technical "Test comment", not a code finding; retained in the count for completeness. |
| [84.2: WARNING: `canReceiveNetwork()` returns true when `pendingWrite != 0` even if `incoming != null`](https://github.com/wrogistefan/desktop-2fa-watch/pull/84#discussion_r4750380042) | **R** | Keep reads needed by a pending TLS WANT_READ write. Native core.cc caps BIO queues at 65,536 bytes; pump input chunks are at most 16 KiB and one decoded frame is retained. Disabling reads would deadlock pending writes. See TransferTlsPumpTest pendingNativeWriteDrainsBeforeRetryAndNeverReplacesItsPacket and native queue bounds. |
| [84.3: WARNING: Queue limit inconsistency - `write()` checks `wire.size >= 6` but `drain()` allows up to 8 and documentation states "eight chunks"](https://github.com/wrogistefan/desktop-2fa-watch/pull/84#discussion_r4750380052) | **A** | MAX_WIRE_CHUNKS=8 is shared by drain and the write high-water mark. Write reserves two slots for resulting TLS output; eight is a ceiling, not a requirement to admit every write at that level. tls-pump-v1.md explains headroom; bounded queue regression exists. |
| [84.4: SUGGESTION: `fail()` calls `native.close()` without catching `Throwable`](https://github.com/wrogistefan/desktop-2fa-watch/pull/84#discussion_r4750380058) | **A** | TransferTlsPump.fail uses finally { close() }; buffers are disposed even if fatal provider/VM Error propagates. Do not catch Throwable and pretend recovery. Covered by fatalProviderCloseStillDisposesPumpBuffersWithoutPretendingRecovery. |
| [84.5: SUGGESTION: `wantRead` logic when `native.read()` returns empty could use a comment](https://github.com/wrogistefan/desktop-2fa-watch/pull/84#discussion_r4750380063) | **A** | advance documents rearming wantRead only on network input/pending-write completion and avoiding empty-read spinning. Fragment/coalescing and bounded-output tests cover progress. |
| [84.6: SUGGESTION: Add comment that `now()` and deadlines are in milliseconds](https://github.com/wrogistefan/desktop-2fa-watch/pull/84#discussion_r4750380070) | **A** | TransferSocketReactor.loop explicitly documents local monotonic milliseconds for selector timeout/cutoffs. |
| [84.7: WARNING: `connectionLost()` can throw `TransferNativeFailure`; `reconnectable` stays false](https://github.com/wrogistefan/desktop-2fa-watch/pull/84#discussion_r4750380077) | **A** | run documents that disconnect failure keeps reconnectable=false; it never grants fresh TLS. Native/bridge regressions cover terminal failure. |
| [84.8: SUGGESTION: Expand comment on cancellation-before-dispatch flow](https://github.com/wrogistefan/desktop-2fa-watch/pull/84#discussion_r4750380086) | **A** | TransferSocketLifetime.runOwned explains storing Stop before selector creation and still entering run/finally. Cancellation-before-dispatch regressions cover actual closure. |
| [84.9: WARNING: Documentation states "wire output retains at most eight chunks" but implementation uses 6 in `TransferTlsPump.write()`](https://github.com/wrogistefan/desktop-2fa-watch/pull/84#discussion_r4750380095) | **A** | Duplicate queue/headroom concern: same MAX_WIRE_CHUNKS contract and tls-pump-v1.md explanation as 84.3. |

### PR #85

| Original comment | Disposition | Decision and evidence |
|---|---|---|
| [85.1: CRITICAL: Socket leak when runChannel fails after reactor is set](https://github.com/wrogistefan/desktop-2fa-watch/pull/85#discussion_r4750400445) | **A** | VaultTransferChannel.runChannel finally closes reactor transport and native owner when result is absent, even after active publication. failingUiGuardStillClosesSocketAndNativeBeforeCallerObservesFailure exercises this path. |
| [85.2: WARNING: `acceptedAuthentication` set before knowing if network action was accepted](https://github.com/wrogistefan/desktop-2fa-watch/pull/85#discussion_r4750400450) | **A** | acceptedAuthentication is assigned only after acceptNetwork returns true and owner remains open; only then notify UI/complete authentication gate. rejectedAuthenticationCannotAuthorizeReconnectEvenIfGuardInvokedItsAction guards the regression. |
| [85.3: WARNING: Observer coroutine not cancelled on EndSession](https://github.com/wrogistefan/desktop-2fa-watch/pull/85#discussion_r4750400459) | **R** | Keep session observation until transportClosed: EndSession is logical termination, while the lease must still observe Lock/storage invalidation during terminal flush or failed cleanup. finishTransportClosed cancels observation after physical acknowledgment; owner/channel tests cover Lock during flush and retained leases. |
| [85.4: WARNING: `lastInboundAt` is not thread-safe](https://github.com/wrogistefan/desktop-2fa-watch/pull/85#discussion_r4750400465) | **R** | TransferProtocol is a serialized state machine, including lastInboundAt. VaultTransferChannel dispatches timestamped transport events onto UI; workers never call protocol transitions directly. A volatile timestamp alone would not serialize transitions. Contract is stated in TransferProtocol and session-owner documentation; timestamp-order regressions apply. |

### PR #86

| Original comment | Disposition | Decision and evidence |
|---|---|---|
| [86.1: SUGGESTION: The server TLS state is gated on a bare literal `1`. Consider extracting a named constant (or referencing the native `tlsStep` state contract) so this authentication gate stays correct if the native state values ever change, rather than silently skipping application I/O or reading too early.](https://github.com/wrogistefan/desktop-2fa-watch/pull/86#discussion_r4750373012) | **A** | NativeTransferPumpDeviceTest uses TLS_AUTHENTICATED with the pinned core.h ABI contract; app/test APK compilation checks the source. |

### PR #88

| Original comment | Disposition | Decision and evidence |
|---|---|---|
| [88.1: WARNING: `mkdir()` without descriptive error message](https://github.com/wrogistefan/desktop-2fa-watch/pull/88#discussion_r4750594781) | **A** | Timing fixture checks fresh mkdir with a fixed descriptive failure message. Keep mkdir rather than mkdirs: the unique child must not already exist. Unsigned nonce is within the synthetic allowlist. |
| [88.2: WARNING: Potential NPE from `executeShellCommand` returning null](https://github.com/wrogistefan/desktop-2fa-watch/pull/88#discussion_r4750594785) | **A** | checkNotNull validates the shell descriptor before AutoCloseInputStream; fixed failure message. Do not silently return and report an unexecuted measurement as passed. |
| [88.3: SUGGESTION: Very short sleep interval in polling loop](https://github.com/wrogistefan/desktop-2fa-watch/pull/88#discussion_r4750594795) | **A** | Polling uses named POLL_MILLIS=100. Historical physical measurement used 25 ms and is explicitly not claimed as rerun. |
| [88.4: SUGGESTION: Magic number for frame budget](https://github.com/wrogistefan/desktop-2fa-watch/pull/88#discussion_r4750594800) | **A** | FRAME_BUDGET_MILLIS names the fixed 15,000 ms budget. |
| [88.5: WARNING: Confusing `pending` logic in cleanup may leave test artifacts](https://github.com/wrogistefan/desktop-2fa-watch/pull/88#discussion_r4750594809) | **R** | Keep operationPending != false: null/unknown session state must preserve the fixture because asynchronous I/O may still finish. Changing to == true could delete it while completion is unknown. Source and historical report explain this conservative cleanup. |
| [88.6: SUGGESTION: Extremely weak TOTP secret in synthetic test data](https://github.com/wrogistefan/desktop-2fa-watch/pull/88#discussion_r4750594817) | **R** | Keep public synthetic AA as an intentional minimum-length parser/account fixture, not an entropy/security example. No real service secret is used. Changing historical workload would invalidate comparison with the recorded measurement; source explicitly labels its purpose. |

### PR #89

| Original comment | Disposition | Decision and evidence |
|---|---|---|
| [89.1: CRITICAL: Double-close bug in `transportClosed()`](https://github.com/wrogistefan/desktop-2fa-watch/pull/89#discussion_r4750625368) | **A** | finishTransportClosed only cancels observation/finishes accounting; Reservation.transportClosed performs logical close once before that private call. Duplicate logical close in the finish helper was removed. |
| [89.2: WARNING: Double-close when scope inactive after bind](https://github.com/wrogistefan/desktop-2fa-watch/pull/89#discussion_r4750625391) | **R** | Retain immediate bound.close when scope cancellation races binding; later physical transportClosed acknowledgment is intentionally idempotent and still required. Removing the guard or releasing early would weaken cancellation/lease retention. Canceled-scope and reservation acknowledgment regressions cover this. |
| [89.3: WARNING: Fragile observer cancellation during synchronous `canBind()` failure](https://github.com/wrogistefan/desktop-2fa-watch/pull/89#discussion_r4750625402) | **R** | canBind is checked before UND launch and checked again synchronously for cancellation during launch. Self-cancellation/finally close is intentional and idempotent; failed acquisition is acknowledged by reserve. See scopeCancellationBeforeChallengeStillRequiresResourceAcknowledgment and invalidConstructionOrCancelledScopeCannotConsumeTheSessionDraft. |
| [89.4: SUGGESTION: `bindPrepared` lacks sessionId validation](https://github.com/wrogistefan/desktop-2fa-watch/pull/89#discussion_r4750625411) | **A** | bindPrepared documents that the preconstructed immutable TransferProtocol already validates SID. Invalid SID constructor/bind regression preserves the live reservation. |
| [89.5: SUGGESTION: `guard()` calls `reservation.invalidate()` on every failure](https://github.com/wrogistefan/desktop-2fa-watch/pull/89#discussion_r4750625417) | **A** | invalidate updates closed/StateFlow only on first invalidation; later guard failures remain harmless. |
| [89.6: SUGGESTION: Complex interlocking cleanup between Reservation and VaultTransferOwner](https://github.com/wrogistefan/desktop-2fa-watch/pull/89#discussion_r4750625423) | **A** | Same duplicate finish-step close as 89.1 was removed; Reservation owns logical close and final acknowledgment. No unrelated ownership redesign is needed. |

### PR #90

| Original comment | Disposition | Decision and evidence |
|---|---|---|
| [90.1: WARNING: `requestStop()` overwrites `mutableState` unconditionally, which can clobber a terminal `Failed` state and lose the failure reason. Use a compare-and-set that only transitions from non-terminal states to `Closed` so diagnostics are preserved.](https://github.com/wrogistefan/desktop-2fa-watch/pull/90#discussion_r4750577435) | **A** | requestStop uses CAS and preserves an existing Failed reason. stopAndSuccessfulCleanupPreserveTheOriginalTerminalFailureWithoutRestoringBinding verifies LOST, no binding resurrection, and one unregister. |
| [90.2: WARNING: `network.bindSocket(socket)` may complete even after `stopped` becomes true during cancellation; the post-bind `stopped` check throws but the socket can remain bound to a stale network. Consider checking `stopped` immediately before and treating any bind after stop as a failure without relying on the platform call completing.](https://github.com/wrogistefan/desktop-2fa-watch/pull/90#discussion_r4750577444) | **R** | Android binding is an uninterruptible platform call; pre/post checks are both required. Caller retains socket ownership on throw, and startup closes it before connect/write. Do not remove the post-check, close a caller-owned socket in the adapter, or fall back to another network. Lease/startup regressions cover cancellation/binder failure; real radio behavior remains unverified. |

### PR #93

| Original comment | Disposition | Decision and evidence |
|---|---|---|
| [93.1: SUGGESTION: `running` is a plain mutable `var` without synchronization guarantees. If `TransferCleanupOwner` is ever used with a multi-threaded dispatcher, concurrent reads/writes to `running` (from `adopt`/`retry` callers and the coroutine's `pending()`) lack visibility guarantees. Consider marking as `@Volatile` for thread-safety.](https://github.com/wrogistefan/desktop-2fa-watch/pull/93#discussion_r4753293150) | **R** | Record.running and active are confined to the same serialized process/UI context; resourcesClosed alone crosses the worker boundary and is volatile. Expanded class contract names pendingTicket/adopt/retry and scope dispatcher. Volatile running alone would not make acquisition/retry atomic. blockedWorkerDoesNotBlockUiAndCannotRunConcurrentRetry and canceled-process-scope regressions cover this contract. |
| [93.2: SUGGESTION: Unused import `kotlin.coroutines.CoroutineContext`. Remove it.](https://github.com/wrogistefan/desktop-2fa-watch/pull/93#discussion_r4753293161) | **R** | Not unused: CoroutineContext is the type of the overridden dispatch(context, block) in the queued test dispatcher. Removing the import breaks compilation. Keep it; JVM compilation verifies usage. |

### PR #94

| Original comment | Disposition | Decision and evidence |
|---|---|---|
| [94.1: WARNING: `reactor.closeTransport()` is not wrapped in try/catch. If it throws, `retryTransportClose()` propagates the exception to the cleanup coordinator instead of returning `false`, defeating the retry contract.](https://github.com/wrogistefan/desktop-2fa-watch/pull/94#discussion_r4753219595) | **F** | retryTransportClose now catches Exception and LinkageError around both reactor and raw-socket branches, returns false and retains exact handles. Coordinator close-exception/linkage/cancellation and joined-channel cleanup regressions verify no early root acknowledgment. |
| [94.2: SUGGESTION: `retainedSocket` is a plain (non-volatile) field accessed from `retryTransportClose()` which may run on a different thread than `run()`. Although `run()` is joined before retry, marking it `@Volatile` makes the happens-before relationship explicit and guards against future misuse.](https://github.com/wrogistefan/desktop-2fa-watch/pull/94#discussion_r4753219622) | **F** | retainedSocket is now volatile for explicit reference visibility across worker handoff. Retry remains serialized after joined run; volatile does not permit concurrent cleanup. |
| [94.3: WARNING: `reactor.closeTransport()` not try-wrapped in retryTransportClose](https://github.com/wrogistefan/desktop-2fa-watch/pull/94#discussion_r4753606473) | **F** | Duplicate of 94.1: same guarded Boolean close contract covers reactor failures without discarding handles. |
| [94.4: SUGGESTION: `retainedSocket` not volatile](https://github.com/wrogistefan/desktop-2fa-watch/pull/94#discussion_r4753606482) | **F** | Duplicate of 94.2: volatile reference plus retained requirement to join and serialize cleanup. |

### PR #95

| Original comment | Disposition | Decision and evidence |
|---|---|---|
| [95.1: SUGGESTION: Fragile ByteBuffer position/limit management in `readPairingFrame`](https://github.com/wrogistefan/desktop-2fa-watch/pull/95#discussion_r4753267124) | **F** | readPairingFrame now explicitly documents preserving position=1 when extending header limit, then flipping all four bytes in readBody. Existing fragmented-prefix/first-byte/coalesced-TLS regressions verify exact reads and fixed cutoffs. |
| [95.2: WARNING: Default `receivedAt` parameter undermines first-byte deadline security](https://github.com/wrogistefan/desktop-2fa-watch/pull/95#discussion_r4753766624) | **F** | Remove receivedAt default entirely. Controller forwards PairingFrame.receivedAt; all JVM, Android and native host callers now provide explicit observations. In-memory synthetic peers label response availability rather than claiming socket evidence. New pre-display/future/extreme timestamp and slow TLS-initialization regressions complement existing first-byte/slow-native/expiry tests. |

### PR #97

| Original comment | Disposition | Decision and evidence |
|---|---|---|
| [97.1: WARNING: `guard()` calls `networkAction {}` with empty lambda, executing an action rather than checking availability](https://github.com/wrogistefan/desktop-2fa-watch/pull/97#discussion_r4753281626) | **R** | Empty networkAction is a synchronous local session-authority check, not a network request. It must recheck the same gate before Wi-Fi/code/native work. Removing it weakens immediate invalidation. rejectedEmptySessionGateStopsBeforeWifiSocketCodeOrNativeWork proves zero Wi-Fi/socket/code/native effects on rejection. |
| [97.2: SUGGESTION: `SecureRandom()` instantiated per call; consider reusing a single instance](https://github.com/wrogistefan/desktop-2fa-watch/pull/97#discussion_r4753281635) | **F** | Watch ID generation reuses one SecureRandom in the controller companion; it still generates fresh bytes for each attempt. No entropy-quality claim, seed substitution or insecure RNG is introduced. |
| [97.3: WARNING: `codeExpiry` job launched on task's coroutine context (scope), not UI dispatcher](https://github.com/wrogistefan/desktop-2fa-watch/pull/97#discussion_r4753281647) | **A** | codeExpiry already launches explicitly on ui. This follow-up also binds the controller and reservation observer context to ui while preserving the original parent Job, even if the supplied parent dispatcher is a worker. |
| [97.4: WARNING: Hard assertion `check(result.transportClosed)` crashes on reconnect if transport not closed](https://github.com/wrogistefan/desktop-2fa-watch/pull/97#discussion_r4753281659) | **R** | check(result.transportClosed) is inside the caught worker/reconnect block; it terminates the attempt into joined cleanup, not an uncaught Activity crash. Preserve the refusal to replace an unclosed socket and the root lease. Existing source comment and failed-cleanup/bridge tests document this path. |
| [97.5: SUGGESTION: `stop()` called in finally block may execute multiple times redundantly](https://github.com/wrogistefan/desktop-2fa-watch/pull/97#discussion_r4753281664) | **R** | Repeated Stop is intentional: it clears only this attempt code, logically closes an idempotent reservation and wakes newly published owned adapters. A blanket early return could miss a later worker publication. Repeated-Stop/old-controller successor tests plus one unregister assertion verify safe repetition. |
| [97.6: SUGGESTION: Unsynchronized `stopped` flag accessed across dispatchers](https://github.com/wrogistefan/desktop-2fa-watch/pull/97#discussion_r4753917137) | **F** | stopped is now AtomicBoolean; all reads use get. Controller tasks and reservation observers explicitly use ui while retaining the caller parent Job. receiveScopeWorkerDispatcherCannotMoveSessionGuardsOffUiAndRepeatedStopClosesOnce verifies a worker parent dispatcher cannot move local session guards off UI. Other UI fields remain confined, not generally thread-safe. |
| [97.7: SUGGESTION: `stop()` repeats close calls on every invocation](https://github.com/wrogistefan/desktop-2fa-watch/pull/97#discussion_r4753917153) | **R** | Duplicate repeated-close concern: Code.destroy, Reservation.close and logical resource wakeups are idempotent. Physical closure still happens after joining and one unregister is asserted. Keep wakeups instead of skipping late resources. |

### PR #98

| Original comment | Disposition | Decision and evidence |
|---|---|---|
| [98.1: SUGGESTION: `System.nanoTime()` can return a negative value, producing a name like `synthetic-restart--1234`. The allowlist in `syntheticRecoveryDirectory` only accepts `synthetic-restart-[0-9]+`, so a negative value makes that helper return null and the activity's `requireNotNull(syntheticRecoveryDirectory(...))` throws, failing the test intermittently. Consider a non-negative source (e.g. `Math.abs(System.nanoTime())` or a counter) to keep the fixture name within the allowlist.](https://github.com/wrogistefan/desktop-2fa-watch/pull/98#discussion_r4750878126) | **A** | Fixture directory uses java.lang.Long.toUnsignedString(System.nanoTime()), so the decimal suffix matches the allowlist even for negative values/Long.MIN_VALUE. Android test APK compilation covers the corrected source; historical UI device run predates this nonce-only fix. |

### PR #99

| Original comment | Disposition | Decision and evidence |
|---|---|---|
| [99.1: SUGGESTION: Pull request trigger now runs on all target branches](https://github.com/wrogistefan/desktop-2fa-watch/pull/99#discussion_r4751005372) | **R** | All PR target branches are intentional and explicitly documented in development.md: dependent stages need CI before reaching main. Native path filters remain; feature pushes do not duplicate PR jobs and only main pushes trigger post-merge runs. |
| [99.2: SUGGESTION: Concurrency group uses full ref path for non-PR events](https://github.com/wrogistefan/desktop-2fa-watch/pull/99#discussion_r4751005399) | **R** | Keep full github.ref for non-PR concurrency keys. It is a valid unique ref, including the branch/tag namespace. ref_name is a readability preference, not a correctness fix. PR numbers and workflow names still isolate concurrent stages. CI policy explicitly acknowledges this choice. |
| [99.3: SUGGESTION: Concurrency group uses full ref path for non-PR events](https://github.com/wrogistefan/desktop-2fa-watch/pull/99#discussion_r4751005417) | **R** | Same full-ref rationale as 99.2 for native-transfer.yml; no workflow behavior change. |
| [99.4: SUGGESTION: Concurrency group uses full ref path for non-PR events](https://github.com/wrogistefan/desktop-2fa-watch/pull/99#discussion_r4751005433) | **R** | Same full-ref rationale as 99.2 for transfer-watch-app.yml; no workflow behavior change. |
| [99.5: SUGGESTION: Concurrency group uses full ref path for non-PR events](https://github.com/wrogistefan/desktop-2fa-watch/pull/99#discussion_r4751005456) | **R** | Same full-ref rationale as 99.2 for transfer-watch-poc.yml; no workflow behavior change. |

## Coverage and summary comments

Inventory: **49 threads** (21 A, 8 F, 19 R, 1 N); **48 substantive findings**, including duplicates, plus one technical comment.

PRs with no inline Kilo threads in the snapshot: #82, #83, #87, #91, #92, #96, #100. Their Kilo summary comments were inspected; no additional independent inline finding was omitted.

The latest summaries on #89, #93, #94, #95 and #97 still recommend addressing findings even though check runs were green. Their listed issues are explicitly mapped above. Older summaries embedded as review history do not override the baseline source or the disposition table.

## Source and regression evidence

Primary sources:

- [Native deadline owner](../../app/src/main/java/org/desktop2fa/desktop/watch/transfer/TransferNativeChannel.kt) and [timestamp/native regressions](../../app/src/test/java/org/desktop2fa/desktop/watch/transfer/TransferNativeChannelTest.kt).
- [Receive controller](../../app/src/main/java/org/desktop2fa/desktop/watch/presentation/VaultReceiveController.kt) and [controller regressions](../../app/src/test/java/org/desktop2fa/desktop/watch/presentation/VaultReceiveControllerTest.kt).
- [Channel close/guards](../../app/src/main/java/org/desktop2fa/desktop/watch/presentation/VaultTransferChannel.kt) and [channel regressions](../../app/src/test/java/org/desktop2fa/desktop/watch/presentation/VaultTransferChannelTest.kt).
- [Cleanup owner](../../app/src/main/java/org/desktop2fa/desktop/watch/transfer/TransferCleanupOwner.kt) and [cleanup regressions](../../app/src/test/java/org/desktop2fa/desktop/watch/transfer/TransferCleanupOwnerTest.kt).
- [Reservation owner](../../app/src/main/java/org/desktop2fa/desktop/watch/presentation/VaultTransferOwner.kt) and [lease regressions](../../app/src/test/java/org/desktop2fa/desktop/watch/presentation/VaultTransferOwnerTest.kt).
- [TLS pump](../../app/src/main/java/org/desktop2fa/desktop/watch/transfer/TransferTlsPump.kt), [native queue bound](../../native/transfer/core.cc), [pump contract](../transfer/tls-pump-v1.md) and [pump regressions](../../app/src/test/java/org/desktop2fa/desktop/watch/transfer/TransferTlsPumpTest.kt).
- [Startup frame reader](../../app/src/main/java/org/desktop2fa/desktop/watch/transfer/TransferStartupSocket.kt) and [exact-read/first-byte regressions](../../app/src/test/java/org/desktop2fa/desktop/watch/transfer/TransferStartupSocketTest.kt).
- [CI policy](../development.md#ci-for-dependent-pull-requests), [timing-fixture review decisions](transfer-preparation-timing-2026-11-30.md) and [Wi-Fi review validation](transfer-wifi-lease-2026-11-30.md).

## Threat analysis and compatibility

A trusted local caller must supply the original first-byte observation; peer fields and delayed parse/call time are not valid substitutes. Removing the default closes an internal API footgun. It cannot prove a caller is honest: the production controller already passes the reader observation; all non-network synthetic callers now label their in-memory timestamp explicitly. Native finish/TLS initialization must not renew the original cutoff.

UI guards, code disposal and reservation observation retain the caller parent Job but use the explicit UI dispatcher. Worker/native I/O remains separate. Atomic Stop/reference visibility does not make the entire controller or cleanup owner safe for arbitrary concurrent calls. Cleanup failure keeps handles and root ownership; fatal VM errors are not disguised as successful cleanup.

No wire/vault format, KDF, provider, nonce/salt, TOTP parameter, network permission, consent, retry budget or stored-state change is introduced. There is no data migration or recovery change. This is a Watch-internal source signature change: JVM, Android instrumentation and native host smoke callers are updated together. Desktop wire peers require no format/API update.

## Validation

The initial focused command below passed before the final reservation-context
binding. The full command then passed on the final implementation in **6m 11s**:
**604 tests, zero failures/errors, two skips**, plus both the debug application
APK and Android instrumentation-test APK. The full suite includes the focused
regressions on the final implementation, crypto/storage failure cases and TOTP
vectors. The skips are unavailable Windows symlink creation and the opt-in actual
pinned Python bridge; hosted Android CI enables that bridge separately.

`python native/poc/verify_android_poc.py app/build/outputs/apk/debug/app-debug.apk
--watch-app --without-native --offline` passed. The ordinary APK remains offline
without native payload/notices. All 49 inventory links were accounted for and
all relative source/document links exist; `git diff --check` passed.

Hosted checks for the follow-up commit, including the updated real native host
harness, are reported on the PR rather than inferred from older commits.
Historical device reports and prior PR green checks are not current-change
evidence. No new physical Watch/radio, Android lifecycle or product-JNI device
run is claimed; JVM thread/loopback tests do not replace those checks.

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*TransferNativeChannelTest' --tests '*VaultReceiveControllerTest' --tests '*VaultTransferChannelTest' --tests '*TransferCleanupOwnerTest' --tests '*TransferStartupSocketTest' --stacktrace
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest --stacktrace
```
