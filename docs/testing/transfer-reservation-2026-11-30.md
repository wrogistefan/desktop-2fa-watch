# Single receive reservation checks — 2026-11-30

Base `b14ad46`; isolated `feature/watch-receive-reservation`. Owner explicitly
accepted one slot reserved before TCP, then bound to SID after CHALLENGE. The
implementation changes only internal Watch session/lease orchestration and tests;
no storage/KDF/native/wire format, migration, Desktop source or permission change.

The slot must survive logical closure and canceled UI scopes until the resource
coordinator acknowledges physical cleanup. Pre-SID callbacks cannot bypass local
unlock/v2/epoch/deadline gates; stale reservations cannot release replacements.
Binding does not prove TLS or approve data. Before binding, observation starts
undispatched on the UI caller to ensure cancellation cleanup is entered; after
binding, the existing serialized owner handles storage/protocol events. The
known-SID convenience helper preserves validation-before-acquisition behavior.

Executed checks:

- Focused owner/channel regressions passed: 29 cases, no failures/errors/skips.
- Full Wrapper command `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
  :app:assembleDebugAndroidTest --max-workers=2 --stacktrace` passed: 549 cases,
  zero failures/errors, two optional Desktop-vault bridge skips; both APKs built.
  This run preceded the final post-observer binding guard and strengthened
  fresh-scope assertion in the cancellation case.
- Final focused command repeated `VaultTransferOwnerTest` and
  `VaultTransferChannelTest` with both APK builds after those refinements:
  29 cases, no failures/errors/skips; app/test builds and ordinary
  offline/no-native APK packaging guard passed.
- Ten new owner cases cover a held pre-SID slot, one-time bind without
  authentication, invalid SID, Lock/disposal/scope cancellation before binding,
  denied locked/v1 entry, original START deadline, stale callback/release and
  expired local inactivity. Cancellation is tested against a fresh live scope
  and manually opened fake session: scope cancellation alone cannot release the
  slot; explicit cleanup acknowledgment must precede new acquisition.
- `TransferReservationDeviceTest` passed 1/1 in 0.421 s on SM-L705F/API 36. It uses
  actual Android `Dispatchers.Main.immediate`, external-thread cancellation and
  an Unconfined metadata observer to detect off-Main session notifications.
  In-memory fake storage, synthetic password and a never-created cache filename
  isolate this from real user files. It verifies retained pre-SID ownership,
  binding after acknowledgment and harmless stale callbacks. It creates no
  native/socket resources and is not a real manual-unlock or LAN test.

Ordinary app and test APKs installed with `-r -t` successfully; own package
processes were force-stopped after completion. Earlier hardware crypto/frame,
historical key-loss and real encrypted-v2 preparation measurements remain
separate reports, not results for a complete receiver. No receive UI or network
entry point is enabled; actual platform Wi-Fi/permissions and paired bridge
acceptance remain pending.
