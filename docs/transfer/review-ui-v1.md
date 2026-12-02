# Transfer review component (#103)

The planner retains an immutable display snapshot of every incoming account:
issuer, account, algorithm, digits, period and add/skip decision. This snapshot
contains no secret, current code, digest or payload reference; diagnostic rendering
is redacted. Incoming labels are shown literally, without HTML interpretation,
truncation or renaming existing entries.

The internal Compose screen requires a local approval tap even for an all-skipped
batch. Missing/inconsistent preview counts disable approval. Cancel, Back and Lock
are separate callbacks. No automatic approval, save or network action occurs.

This component is not routed from MainActivity. The future caller must retain the
exact reviewed candidate and bind approval to VaultTransferOwner.approve(candidate),
count local interactions through the existing session activity guard, remove stale
review on phase/session change and bind Cancel/Lock to their existing owners.
Protocol exact-identity checks, writer serialization, deadlines and immediate Lock
remain authoritative. Heartbeats never extend inactivity. This component alone
cannot establish lifecycle integration or reception readiness.

No wire, vault, KDF, TOTP, permissions or Desktop contract changes; no migration.
Device, paired Desktop and final T0–T12 acceptance remain required.
