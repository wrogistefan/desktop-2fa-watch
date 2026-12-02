# Transfer review component (#103)

The planner retains an immutable display snapshot of every incoming account:
issuer, account, algorithm, digits, period and add/skip decision. This snapshot
contains no secret, current code, digest or payload reference; diagnostic rendering
is redacted. Incoming labels are shown literally, without HTML interpretation,
truncation or renaming existing entries.

The internal Compose screen requires a local approval tap even for an all-skipped
batch. Missing/inconsistent preview counts disable approval. Cancel, Back and Lock
are separate callbacks. No automatic approval, save or network action occurs.

MainActivity routes this component only when transferUiEnabled and the session's
bound protocol owner exposes a live REVIEW candidate (#105). The route retains
that exact candidate, resets scroll state for a replacement candidate and binds
approval to VaultTransferOwner.approve(candidate). All callbacks pass through the
existing local userAction guard. Cancel/Back and Lock additionally require that
same review identity, so an old callback cannot cancel or lock a fresh review.
Binding happens at the validated reservation-to-protocol handoff, before native
authentication; the route remains absent until authenticated protocol preparation
reaches REVIEW. Lock/disposal clears the UI owner immediately. Logical owner close
also clears it by identity; stale cleanup cannot detach a successor. Disconnect,
saving and terminal phases expose no review. Physical resource cleanup still
owns its existing reservation until transportClosed acknowledgement.
Protocol exact-identity checks, writer serialization, deadlines and immediate Lock
remain authoritative. Heartbeats never extend inactivity. This component alone
cannot establish reception readiness. No receive entry or network wiring is
introduced by this routing step; ordinary builds keep the route disabled.

No wire, vault, KDF, TOTP, permissions or Desktop contract changes; no migration.
Device, paired Desktop and final T0–T12 acceptance remain required.
