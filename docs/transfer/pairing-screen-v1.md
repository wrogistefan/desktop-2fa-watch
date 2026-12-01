# Receive-screen code ownership

`TransferPairingScreen` is an internal, serialized UI owner, not a receiver entry
point. Create it once per explicit opening of the receive screen. Only its
non-secret used-attempt count may survive Activity recreation; never restore a
code, native credential or pending attempt. An explicit new opening creates a
new budget, as specified by the v0.3 profile.

After strict CHALLENGE validation and local session/receive guards, `issue`
generates eight ASCII digits using `SecureRandom.nextInt(10)`. Bounded sampling
avoids modulo bias; leading zeros remain significant. Issue and initial display
belong to the same UI action. The fixed three-minute clock starts at issuance
(conservatively earlier if rendering is delayed). It is never renewed by display,
incoming bytes or PAKE. Original START/session and inactivity budgets still apply.

The caller obtains a transient grouped CharArray for the UI. Before entering
native PAKE, `takeForPake` consumes exactly one of three attempts and returns one
owned byte copy. Counting before the native call is deliberately conservative:
native/start/write failure never refunds a trial. Pre-PAKE discovery/TCP failure
does not consume one. Destroy an issued code on failure before issuing another;
duplicate CHALLENGE cannot replace a live code. A second PAKE request for that
code fails closed and destroys it. No automatic retry is provided.

Threat boundary: the controller must enforce this budget against a malicious
computer and retain it across recreation without silently reopening the screen.
It must hide UI copies immediately on focus loss/Lock and destroy the owner on
authentication, termination or expiry. Stale code destruction cannot invalidate
a successor. This helper neither authenticates a peer nor limits an attacker
across explicit new screen openings, process restarts or compromised OS state.
Copy clearing is best effort; JVM/Compose cannot guarantee secret erasure.

The injectable dependency is still a `SecureRandom`; deterministic subclasses
appear only in synthetic JVM tests. There is no weak runtime RNG option, format
change, code persistence or Desktop change. Final lifecycle/UI/native integration
remains separate from these unit checks.
