# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [0.4.1 investigation] - 2026-12-31 — deferred, not released

- Owner rejected both candidates: Samsung touch input still stops at one letter;
  suggestions returned with the URI candidate. Keep #115 open for other-device
  feedback; the proposed corrections below are not a verified product fix.

- Preserve the initial text/selection supplied by Compose to the IME. Clearing
  that context in 0.4.0 broke multi-character service/account input on the owner's
  Samsung keyboard. Keep the no-suggestions/literal-input and Autofill policy.
- Choose the non-prose literal mode in Compose itself for names/revealed keys;
  do not override a different Compose input type with visible-password in EditorInfo.
- Add an actual input-connection regression for incremental names and refocus;
  it fails on 0.4.0 before the fix. No vault or protocol change.

## [0.4.0] - 2026-12-30 — experimental pre-release

### d2FA Watch visual implementation

- Disable prediction/correction/completion and Autofill throughout manual
  account setup, using literal-entry IME variations also for visible fields.

- Apply the accepted graphite/blue visual direction in Compose with larger code
  typography, countdown tracks, read-only account detail, shared pill actions and
  shape-aware scrolling. Use the unchanged ecosystem logo in launcher and splash.
- Publish an explicitly labeled synthetic-only receiverDebug test APK. Ordinary
  builds stay offline. Owner-run 50-account transfer: 49 added / 1 skipped;
  unexpected termination errors and remaining acceptance checks stay open.
  See [release notes](docs/releases/0.4.0.md) for current scope and limitations;
  the incremental implementation entries below do not waive those gates.

### Private receiver test usability

- Keep the visible screen on during manual receiving and vault work; show an
  animated indeterminate indicator and the current operation instead of static
  loading text. Lock and write-outcome safeguards remain available.
- Owner-approved receiverDebug-only test policy: 15-minute local idle sessions,
  RAM-only retention of an idle main vault across display sleep on securely
  locked devices that Android still reports unlocked, and no generic inactivity
  interruption during a bounded active receive attempt. Ordinary builds and all
  protocol deadlines remain unchanged; no remembered-password storage is added.

### Vault setup

- Require a matching password confirmation before creating a vault. The first
  keyboard action moves to confirmation instead of submitting setup; Lock and
  submission clear both fields. Existing vault passwords and formats are unchanged.

### Experimental manual receive integration

- Connect the manual target form to the guarded receiver in receiverDebug only,
  with explicit LAN permission handling, pairing/progress/result screens and
  close-only cleanup recovery. Permission results never start a connection.
- Preserve Lock, stale-view rejection, three-attempt budgets and separate account
  approval. Ordinary debug/release remain offline; real-secret release is gated
  on final security/platform and paired Desktop acceptance.

### Internal manual transfer address form

- Add a guarded two-step IPv4/port form with explicit Connect, Cancel/Back and
  Lock actions. IME Next/Done never starts a connection. Receiver routing and
  platform permission/network integration remain pending.

### Transfer review routing

- Route the exact live protocol review in the experimental Watch UI. Guard
  Approve, Cancel/Back and Lock against stale session/candidate callbacks;
  clear review on phase change or Lock. Receive entry remains pending.

### Internal transfer review component

- Add complete secret-free incoming account metadata and a scrollable review screen
  with explicit approval, cancellation and Lock callbacks.

### Kilo review reconciliation

- Require an explicit locally observed first-byte timestamp at every native
  PAKE_B call; update synthetic JVM, Android and host callers together.
- Keep controller/reservation observation on the explicit UI dispatcher with
  the original parent lifetime, make Stop publication explicit, and retain
  failed transport-close handles for retry. Record every Kilo disposition from
  PRs #82–#100 with evidence in the follow-up for #101.

### Pull-request CI scheduling

- Run Android CI for every PR base, including dependent stages; keep main
  post-merge checks and manual dispatch. Supersede obsolete runs per PR/workflow
  and avoid duplicate feature-push/PR executions.

### Receive attempt ownership

- Preserve the pairing screen's used-attempt budget across explicit new attempts;
  stale controller Stop destroys only its own code. Initialize the optional native
  API off UI after root reservation and strict CHALLENGE validation.

### Explicit activation review UI

- Add experimental receiver-build-only Watch v2 consent with older-reader,
  original-password and no-backup recovery warnings. Decline/Back/Lock preserve
  v1; confirming the reviewed snapshot does not start receiving or approve accounts.

### Internal receive controller

- Compose explicit receive reservation, Wi-Fi binding, startup, code/native
  pairing, guarded channel input and bounded fresh-TLS reconnect. Keep Lock
  immediate and retain failed resource cleanup across screen destruction.
  App permission/activation/preview UI and final platform acceptance remain pending.

### Replacement channel integration

- Wait for fresh guarded TLS before consuming replacement-channel output; old
  disconnect metadata cannot abort its handshake. Detach UI callbacks after
  joined completion and notify the UI when full authentication permits code disposal.

### Pairing startup deadline

- Bound PAKE_B completion from its first locally observed prefix byte and carry
  that time into native PAKE/TLS, preserving code/session expiry and exact socket
  handoff. A partial response cannot reuse the full code-entry waiting budget.

### Process-owned receiver cleanup

- Expose a joined channel's retained transport close for explicit cleanup retry,
  without closing a credential transferred to reconnect or repeating a transfer.
- Retain one failed cleanup record across screen destruction; retry only close
  and UI acknowledgment, preserve the root reservation until complete and reject
  stale/concurrent retries. Add a receiver-only physical lifecycle smoke fixture.

### Pairing-screen attempt budget

- Add internal CSPRNG eight-digit code ownership with a fixed three-minute
  lifetime, at most three native attempts per screen opening, one-time code
  consumption, stale-owner isolation and a restorable non-secret counter.
  Receiver UI/controller integration is still pending.

### Explicit synthetic network packaging

- Add opt-in native `receiverDebug` with a visible synthetic marker and network
  permissions confined to its manifest. Preserve ordinary offline builds and
  add a gated platform Wi-Fi socket-binding smoke test without vault access.

### Explicit transfer Wi-Fi ownership

- Add an internal one-network lease and Android adapter with fixed acquisition
  deadline, guarded socket binding, terminal loss/replacement and retryable
  registration cleanup. Ordinary app permissions and entry points are unchanged.

### Receive reservation before startup

- Reserve one process-wide receive slot before TCP knows SID, bind it once after
  CHALLENGE and retain it through canceled scopes until resource acknowledgment.
  Preserve existing known-SID actor entry and local unlock/v2/idle guards.

### Transfer startup socket

- Add numeric IPv4 startup connection with a mandatory explicit network binder,
  2048-byte exact framing, absolute deadlines, cancellation and socket handoff
  without consuming following TLS bytes. No network permission/receiver is enabled.

### Transfer channel/session integration

- Link one internal socket/native channel to the serialized transfer session,
  with guarded input, arrival-based deadlines, completed output before normal
  closure and immediate Lock abort. Join cancellation and retain the receive
  lease until final resource acknowledgment. No receiver UI/permission is added.

### Transfer TLS framing and socket worker

- Add bounded authenticated framing, partial SocketChannel I/O, fixed deadlines,
  bounded frame handoff and selector cancellation joined before cleanup returns.
  Extend real-JNI host checks with fragmented frames and loopback transport;
  prepare an explicitly gated synthetic device pump check. No receiver entry
  point or new network permission is enabled.

### Transfer native channel owner

- Add a blocking worker-owned Watch JNI context adapter with full-TLS I/O gating,
  fixed code/session/handshake deadlines, stale-channel tokens, owned pending
  writes and bounded fresh-TLS reconnect after transport closure. Expose cleanup
  failures for retry. The real JNI port is compiled only with explicit optional
  native packaging; socket/UI/session wiring remains pending.

### Transfer startup schemas

- Add strict Watch-side START/CHALLENGE, PAKE_A/PAKE_B and RESUME/RESUME_OK
  encoding/context checks with the v1 2048-byte pre-TLS limit and canonical
  public-point encoding. These are internal foundations; no socket, pairing
  code, permission, native invocation or receiver entry point is enabled.

### Native transfer lifecycle

- Keep an authenticated peer's imported credential after TLS close_notify until
  explicit disconnect/close, while authentication failures still invalidate it.
  Retain a bounded native write buffer across TLS retries and expose disconnect
  in the shared Android binding. Add real TLS backpressure/JNI regressions and
  an opt-in synthetic product-binding device smoke. Receiver integration and
  coordinated Desktop adapter/source-pin updates remain pending.

### Optional transfer native packaging

- Add explicit default-off native core packaging to the Watch app, reusing the
  pinned shared JNI binding with test API disabled, licenses and APK export/ABI
  guards. Ordinary builds remain offline without transfer-native libraries.

### Transfer session adapter

- Connect protocol effects to authenticated session reads and approved writes,
  with lifecycle invalidation, bounded output, reconnect settlement and a
  process-wide receive lease. Add a deadline-only Activity network action.
  Native/socket and receiver UI callers remain pending.

### Transfer protocol foundations

- Add one-batch authenticated protocol ordering, consent/cancellation effects,
  reconnect STATUS gating and monotonic budgets. Add read-only authenticated
  STATUS to the password session without writes or implicit migration. The
  serialized effect adapter and network/UI receiver remain pending.

### Transfer wire foundations

- Add strict Desktop-to-Watch message schemas and metadata-only Watch replies,
  with bounded exact framing and monotonic read deadlines. No network receiver
  or protocol ordering controller is enabled.

### Transfer activation foundations

- Add session-owned, explicit v1-to-v2 migration consent with a private reviewed
  baseline, shared writer ownership and Lock/late-save handling. Unlock never
  migrates. The confirmation UI and receiver entry point remain pending.

### Transfer session foundations

- Connect internal transfer planning/approval to the password session and shared
  writer mutex, reject stale consent, block competing manual additions and hide
  pending data on Lock/disposal. No receiver UI or network permission is enabled.

### Transfer commit foundations

- Add a local approval/cancellation boundary and receipt-verified publication
  backend using the existing encrypted atomic writer. Recheck stale snapshots,
  reconcile uncertain outcomes, preserve recovery warnings and prevent automatic
  write retries. Session/network/UI integration remains separate.

### Transfer validation foundations

- Add strict offline OFFER parsing and pure v2 batch/receipt preparation with
  exact-byte digests, whole-batch conflict rejection, historical duplicate
  checks and shared synthetic Desktop handoff vectors. No network receiver,
  approval UI or save integration is enabled.

### Isolated transport experiment

- Add a standalone synthetic Watch Wi-Fi smoke APK and Python/CFFI peer using
  the approved native PAKE/importer/TLS profile. Keep the product app offline;
  no vault/account access or receiver UI is enabled. Record host/Android build
  evidence and required physical-watch gates before real-secret reception.

### Storage foundations

- Discover retained Watch migration copies during startup/recovery, block empty
  initialization if main is missing with migration artifacts, and offer explicitly
  selected password-authenticated read-only v1 viewing after unlock errors.
  Keep healthy main unlock behavior and leave all recovery files untouched.


- Add an explicit-consent migration backend that retains/verifies an encrypted
  v1 safety copy and reconciles uncertain v2 publication by authenticated read.
  No app entry point or automatic migration is enabled. Archive recovery,
  lifecycle/consent UI and device durability checks remain prerequisites.

- Add a separate Watch vault v2 codec with authenticated header and strict
  encrypted receipt validation. Preserve v1 output and existing v2 receipts
  through manual additions, including stale-baseline checks. No automatic
  migration, transfer receiver, network permission or migration UI is enabled.

### Documentation

- Import the owner-provided transfer specification v0.3 and document the accepted
  Watch v2 storage/receipt, opt-in migration and recovery design. Explain the
  distinction between transfer wire compatibility and direct vault-file
  compatibility with Desktop. No receiver, format migration or v2 implementation
  is included in this documentation change.

## [0.3.0] - 2026-11-11

Local foundations for future transfer; no transport or receiver is implemented. Vault v1 and KDF parameters are unchanged. Keep the existing vault password: remembered-password auto-unlock has been removed. No automatic vault migration is required. Roadmap #13 and outstanding device/platform checks remain open.

### ✨ Changed

- Request secure-window capture protection on every app screen and disable
  recents screenshots on API 33+. Document capture/accessibility tradeoffs and
  independently unverified OEM/ambient behavior (#27).

- Resolve exact account names before issuer fallback; reject ambiguous lookup or
  removal without changing data, independent of entry order. Preserve historical
  duplicate/null records without an ID or format migration (#35).

- Lock on screen off/device lock, Activity stop or 60 seconds without user input.
  Pause/focus loss hides codes without discarding an unexpired editing session;
  native IME edits renew the deadline. Returning always requires a password
  after a genuine lock. Refresh TOTP from current wall time on resume (#26).

- Route manual and internal batch additions through one lifecycle-owned commit
  operation; validate the entire privately copied candidate, reject stale data
  and write all additions once. No batch receiver or vault migration is added (#36).

- Require explicit vault-password sessions for new and existing users; remove
  Remember and cached auto-unlock. Startup/Lock remove old credential stores;
  failed cleanup warns about leftover data and older builds, without resetting
  the vault. Keep the original password before updating (#24/#25).

- Replace the account form with a three-step wizard: service name, account name,
  and setup key, each with a heading and one input per screen.
- Add Back/Cancel, secret visibility, keyboard submission, and validation after
  keyboard dismissal. Disable autofill and request no suggestions.
- Accept whitespace-formatted and unpadded Base32 keys, validate decoding and
  trailing bits, and store canonical padding for desktop-compatible readers.
- Guard repeated saves, retain drafts on errors, and scroll to the new account
  with confirmation on its card.

### 🧪 Testing

- Record physical SM-L705F evidence: 16 core cases passed and one emulator-only PIN case skipped; five KDF runs (90 samples), native Samsung keyboard, device Lock, recents and AOD observations. Include real-save/Lock record preservation and a bounded partial-write failure model. Actual OOM/full-volume and broader platform coverage remain unverified (#64).

- Record 15 integrated Wear emulator regressions for lock, actual owned-key loss,
  native fullscreen IME, late I/O and process termination. The later physical
  evidence records the completed subset and remaining limitations; #37 stays open.

- Add a pinned actual Desktop Python ↔ Kotlin runner for fields, ordering,
  duplicate/null names, fixed-time TOTP codes, safe rejection and both round-trip
  directions; CI uses pinned Python/dependencies and verifies the bridge ran (#29).

- Add immutable public synthetic fixtures pinned to Desktop v0.10.0 and full
  commit, source/dependency hashes, deterministic reproduction and explicit
  historical/negative/size-limit expectations. Cross-language execution remains
  separate (#28/#29); no vault format or KDF migration is introduced.

- Verify all RFC 6238 vectors for three algorithms, 6/7/8 digits, leading zeroes,
  independent boundary/large-counter cases and controlled countdown rollover (#16).
- Cover Base32 normalization/padding, invalid input, wizard navigation, duplicate
  names, save claiming, and retries with unit tests.
- Validate wizard entry, native Samsung keyboard actions, draft retention,
  duplicate-name checks, normalization, save/cancel, legacy entries, and locking
  on a physical Galaxy Watch Ultra; add screenshots and a device report.
- Samsung's fullscreen editor still hides the wizard heading despite IME hints.

### 🐛 Fixed

- Reconcile actual window focus before input and I/O publication after Activity
  recreation, so an explicitly reopened vault can display codes again. Keep
  pause/focus-loss hiding and all session-lock triggers (#37).

- Invalidate session ownership before Lock/disposal, reject late I/O publication,
  clear sensitive drafts, serialize old/new Activity I/O, and require storage
  review for writes completed after locking. Add Lock during loading/saving (#25).
- Reject stale manual-add snapshots without replacing newer accounts; retain
  non-secret review outcomes across Activity recreation until explicit Retry,
  and show recovery guidance after 30 seconds of pending I/O (#25).

- Distinguish unavailable remembered credentials from an empty cache at startup,
  preserve manual password recovery, and exclude all three known credential
  stores from backup/transfer; exercise immediate Lock and owned key loss (#23).
- Refuse symlink-following vault opens and changed recovery selections; tighten
  the debug process-test directory boundary (review follow-up to #21/#46).
- Report explicit update/verification outcomes and require storage review after
  uncertain or post-commit errors instead of inviting duplicate additions (#22).
- Detect backup/fixed/legacy pending writes at startup and offer authenticated
  read-only code recovery without replacing or deleting any candidate (#21).
- Require atomic existing-vault replacement without a non-atomic fallback or
  destructive restore; retain failed-write evidence and test I/O faults (#20).
- Keep startup routing independently testable: only confirmed absence allows
  setup; cache/load failures require unlock and cancellation is propagated (#19).
- Enforce the vault read limit on bytes actually consumed, including files that
  grow after the size check; close streams and reject partial/oversized input (#18).
- Require explicit integer payload version 1 and reject unsupported write
  snapshots; preserve rejected version/extension data without silent migration (#17).
- Report controlled TOTP generation failures and render an unavailable state
  without a code/countdown, instead of substituting SHA1/30 seconds or dashes (#15).
- Share ASCII Base32 and TOTP parameter validation across wizard/load/add/save,
  reject invalid snapshots before I/O, and preserve valid historical key text,
  nullable names and duplicate labels (#14).
- Surface password-cache write and deletion failures, preserve immediate Lock,
  and clear unreadable secure/legacy stores without decrypting them (#4).
- Refuse setup on uncertain storage or leftover recovery backups, and publish
  new vaults without replacing a competing existing file (#5).
- Reject unknown vault/entry JSON fields before modification instead of losing
  them on save; supported v1 vaults need no migration (#6).
- Keep input text readable on the dark wizard background in error/disabled states.

## [0.2.0] - 2026-10-28

### 🆕 Added

- Wear OS MVP workflow: create and unlock a vault, manually add TOTP accounts,
  display live codes and countdowns, and lock the vault.
- Optional password storage in encrypted preferences protected by Android Keystore.
- Native Wear OS `TransformingLazyColumn` account list with rounded cards.
- User, security, cryptography, UX, compatibility, and development documentation,
  with emulator screenshots captured using synthetic accounts.

### 🐛 Fixed

- List keys no longer collide for duplicate account names or secrets, including
  unnamed entries loaded from legacy vaults.
- List header and footer now each have a single layout container, keeping the
  title and Add Account / Lock Vault actions visible and reachable.
- Non-positive TOTP periods use a 30-second UI fallback to avoid division by zero.
  Strict validation remains planned in issue #10.

### 🛡️ Security

- Lock clears active UI state and requests credential-cache removal off the main
  thread; plaintext fallback credential stores are removed when clearing.
- Credential preference initialization handles unavailable/corrupted storage and
  attempts preference recreation before falling back to manual unlock.
- Android backup/transfer rules exclude the vault and credential preferences.

### 📦 Versioning

- Bump `versionName` from `0.1.0` to `0.2.0` and `versionCode` from 2 to 3.
  The minor increment reflects new MVP functionality during pre-1.0 development.
- The `.d2fa` binary format and JSON payload version remain 1.
- Full desktop interoperability verification and watch import/export are deferred
  to [issue #10](https://github.com/wrogistefan/desktop-2fa-watch/issues/10).

## [0.1.0] - 2025-02-19

### Added
- Core encrypted vault storage matching desktop-2fa binary file format (`D2FA` magic header + version `0x01` + 16-byte salt).
- Argon2id password-based key derivation (`t=4`, `m=128MiB`, `p=2`) via Bouncy Castle.
- AES-256-GCM authenticated encryption and decryption utilities.
- Pydantic-compatible `TotpEntry` and `VaultData` models with `kotlinx.serialization`.
- Vault lifecycle management (create, load, save, addEntry, getEntry, removeEntry) with atomic file updates and `.bak` recovery.
- Robust error handling hierarchy (`InvalidPasswordException`, `CorruptedVaultException`, `UnsupportedFormatException`, `VaultIOException`).
- Unit test suite (`VaultTest`) covering persistence, crypto, and versioning.
- GitHub Actions CI pipeline (`Android CI`) for automated testing and building.
- Initial Wear OS UI integration in `MainActivity` with vault initialization action.
