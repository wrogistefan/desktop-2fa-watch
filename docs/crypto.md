# Cryptographic Design

The [accepted Watch v2 design](transfer/vault-v2-proposal.md) defines the
transfer-receipt format, header AAD, explicit opt-in migration, retained encrypted
v1 safety copy and read-only recovery. The v2 codec/receipt validation is now
implemented alongside the unchanged v1 format. Migration consent, read-only archive
recovery and the [experimental manual receiver](transfer/manual-receive-v1.md) are
implemented for receiverDebug; ordinary builds remain offline. Final paired and
security/platform acceptance remains pending. Design acceptance is not release approval;
Desktop wire compatibility does not imply direct v2 file compatibility.

Physical v1 KDF measurement remains #30. The opt-in
[measurement protocol](testing/kdf-measurement-protocol.md) prepares synthetic
unlock/manual/batch timing and memory evidence without changing parameters;
five physical SM-L705F runs are recorded in the [device report](testing/physical-watch-2026-11-11.md). Real write/Lock behavior was checked; actual OOM/full-volume exhaustion and frame profiling remain unverified. #30 stays open.

This document describes the 0.2.0 implementation. It is not an independent
audit, certification, or promise of compatibility with all future formats.

## Algorithms and parameters

| Parameter | Value |
|-----------|-------|
| KDF | Argon2id, version 19 (1.3), via Bouncy Castle |
| Password encoding | UTF-8, without application-level Unicode normalization |
| Time cost | 4 iterations |
| Memory cost | 131,072 KiB (128 MiB) |
| Parallelism | 2 |
| Derived key | 32 bytes |
| Salt | 16 random bytes per save |
| Encryption | AES-256-GCM through `javax.crypto` |
| Nonce | 12 random bytes per save |
| Authentication tag | 16 bytes |
| AAD | None |

Random salts and nonces are generated with `SecureRandom`. Derivation costs
vary by hardware; no fixed unlock time or real-watch benchmark is claimed.
The core API rejects empty passwords; the UI also rejects whitespace-only input.

## Vault format, version 1

| Offset | Size | Content |
|--------|------|---------|
| 0 | 4 bytes | ASCII `D2FA` |
| 4 | 1 byte | Binary format version `0x01` |
| 5 | 16 bytes | Argon2id salt |
| 21 | 12 bytes | AES-GCM nonce |
| 33 | Variable | Encrypted UTF-8 JSON followed by the 16-byte tag |

The shortest accepted blob is 49 bytes; a valid serialized vault is longer.
The header is parsed separately and is not supplied as GCM AAD. The salt
affects key derivation. There is no separate authenticated-header mechanism.

The decrypted JSON has this shape (example values are synthetic):

```json
{
  "version": 1,
  "entries": [
    {
      "issuer": "GitHub",
      "account_name": "demo@example.com",
      "secret": "JBSWY3DPEHPK3PXP",
      "digits": 6,
      "period": 30,
      "algorithm": "SHA1"
    }
  ]
}
```

`issuer` and `account_name` are nullable. Defaults are encoded; unknown fields
at the root or entry level are rejected during loading rather than silently
removed on a later save. No automatic format migration is performed.
Binary format version and JSON payload version are separate checks. Ordinary
v1 files retain both values as 1; v2 uses 2 in both positions as described below. They do not change with the application version bump to 0.2.0.
Both must be explicit and supported: the header byte is `0x01`, and the JSON
`version` is the integer literal `1`. Missing/null, quoted, Boolean, decimal,
exponent or out-of-range payload versions are rejected without coercion.
Other representable integer versions are unsupported. The serializer always
emits `version`, even when other defaults are omitted; the vault writer refuses
unsupported model versions before any write or KDF.

Normal Watch/Desktop v1 writers and the pinned historical fixture already emit
the version field, so supported generated files require no migration. Previously
accepted unversioned/mistyped JSON is now rejected intact. There is no automatic
guess, repair or metadata-stripping path. Unknown root/entry fields are also
rejected before a writable vault is exposed, rather than discarded on save.

## Watch vault format, version 2

The [accepted exact format](transfer/vault-v2-proposal.md) is implemented at the
codec boundary: `D2FA`, byte `0x02`, 16-byte salt, 12-byte nonce, ciphertext and
16-byte tag. KDF/password encoding and 10 MiB limit are unchanged. V2 uses the
five header bytes as AES-GCM AAD. V1 retains no AAD and its original JSON schema.
The reader never falls back between versions after authentication failure.

V2 payload fields are exactly `version:2`, `entries`, `transfer_receipts`; all
three are required. Receipts and entries are serialized/encrypted/replaced as
one snapshot through the existing atomic writer. At most 128 receipts are
accepted; malformed/duplicate receipt IDs, hashes, item IDs or overlapping item
lists fail before write and before exposing loaded data. V2 JSON additionally
rejects duplicate keys, malformed UTF-8, non-integer numbers and nesting beyond
eight containers. Strict parsing is not retroactively applied to v1.

Manual candidates defensively capture receipt lists, compare them with the
reloaded baseline, and preserve them when adding accounts. Stored historical
account spelling, nullable labels and parameters remain unchanged. V2 support
is not automatic migration: `Vault.create()` still creates v1, and normal v1
unlock/save continues to use v1. The explicit migration/safety-copy UI and
network receiver remain future steps. See [current test evidence](testing/vault-v2-regressions.md).

## Save and load

Manual and internal batch additions now share a lifecycle-owned commit operation
(#36). A privately copied, fully validated additive candidate is compared with
authenticated committed data under the session's process-wide I/O mutex. A stale
baseline is rejected unchanged; the complete batch uses one call to the existing
save/verification path. It never saves a valid prefix of an invalid batch. There
is no multi-process writer, automatic migration or transport. Manual additions
preserve existing v2 receipts as well as accounts.
Cancellation after publication remains a possible commit, not rollback. See
[writer assumptions](development.md#serialized-additions-36).

New-vault setup uses `saveNew`, separate from updating an existing vault. It
inspects the directory, target and possible `.bak` with error-reporting metadata
reads. Only confirmed absence allows creation. The encrypted
file is written through a channel opened with atomic `CREATE_NEW`; an existing
destination always causes failure, even if it appeared after the inspection.
The content is fully encrypted before creation and the completed file is synced.
If creation/write/sync fails, an incomplete or uncertain new file may remain;
it is not removed or treated as permission to run setup again. This prevents
replacement but does not make the entire new-file write atomic or claim
directory-sync/power-loss durability. Android's app sandbox can deny hard links,
so creation does not depend on them.

Startup inspection errors show a retry screen. Any fixed `.bak`/`.tmp` or old
random `.vault.*.tmp` blocks creation and writable unlock, even alongside a main
file. Backups/pending files are never automatically promoted or deleted. A failed
password/authentication/load never authorizes new setup.
The startup resolver only inspects storage and never authenticates via cache.
Every present file requires explicit password unlock; an inspection
error stays on retry. Cancellation propagates without producing a navigation result.
The create-only protection was introduced in #38; #19 tests its startup integration.

Updating requires an existing regular file. It serializes/encrypts the data,
rejects a result above 10 MiB, opens `vault.d2fa.tmp` with `CREATE_NEW`, writes,
flushes, syncs and closes it. It copies the old destination to `vault.d2fa.bak`
without overwriting an existing backup, then syncs the completed backup.
Publication requires `ATOMIC_MOVE`; there is no non-atomic fallback, including
when atomic moves are unsupported. Access/I/O errors are not a reason to weaken
replacement semantics. Successful return from the move is the commit point.

Failures retain any temporary/backup candidates; no automatic copy-back can
overwrite a possibly committed destination. Existing artifacts block another
update rather than being silently replaced. After a successful move, backup
cleanup failure returns an internal committed-with-artifacts result, preserving
the committed main file. The public update `save` API now returns
`VaultSaveOutcome`: `NOT_COMMITTED`, `COMMITTED`,
`COMMITTED_WITH_RECOVERY_ARTIFACTS` or `UNCERTAIN`. Pre-publication failures and
unsupported atomic moves are not committed; other move exceptions are uncertain.
Validation/preparation can still throw before publication. `saveNew` keeps its
create-only exception-based contract; no stored-format migration is involved.

Manual addition checks the result before verification. A successful reload must
match the complete candidate snapshot; reload failure/mismatch cannot erase a
known commit. Unknown writer exceptions are treated as uncertain. Only a clean
commit with matching verification publishes the new writable UI state. Other
results clear the draft and detach the active vault, directing the user to storage
review without an automatic write retry. A committed-but-unverified message says
the account was saved; uncertainty is not presented as proof of failure. Retry
rechecks existing storage, not the previous addition. See
[save-outcome checks](testing/save-outcome-regressions.md).
The conservative #21 restart path offers authenticated **read-only recovery**:
choose current/backup/pending data, provide its password, then view codes without
changing any file. Adding accounts is disabled and the recovery password is not
cached. Lock detaches the view and returns to recovery/storage selection.
No promotion, writable repair or cleanup is implemented, even after a successful
read: choosing one valid candidate does not prove the others are obsolete. Keep
independent service recovery methods. The format, password and
KDF are unchanged. Backup/transfer rules exclude the fixed temporary path too.

Android [Files.move](https://developer.android.com/reference/java/nio/file/Files#move(java.nio.file.Path,%20java.nio.file.Path,%20java.nio.file.CopyOption...))
specifies undefined file state after a failed non-atomic move, motivating this
fail-closed choice. Atomic replacement support is verified on disposable emulator
storage; unsupported devices fail safely instead of falling back. File syncing
does not establish directory-entry or physical power-loss durability. No hardware
power-cut result is claimed; see [replacement regression checks](testing/replacement-regressions.md).
The restart decision table, process-test scope and recovery limits are recorded
in [restart recovery checks](testing/recovery-regressions.md).

Loading may reject an oversized metadata hint early, then reads through a bounded
stream opened with `READ`/`NOFOLLOW_LINKS` and closes it on success/failure. A
final-component symbolic link is refused at open time, with no weaker fallback.
It consumes at most 10 MiB plus one
overflow sentinel byte, rejecting overflow before KDF/decryption even when the
file grows after the initial size check. Only a complete, accepted read proceeds
to header validation, key derivation, authenticated decryption and JSON parsing.
Both the binary version byte and JSON payload version must be supported.

Recovery selection also records size, modification/creation times and the
provider's optional file key. Re-inspection must match that temporary fingerprint
before and after authentication. Changed selections require a refresh; paths are
lexically normalized without resolving/deduplicating hard links. These are change
checks, not persistent account IDs or proof against a malicious same-UID/root
writer that can manipulate filesystem metadata. App-private parent directories
and a trustworthy OS remain assumptions. See
[recovery path follow-up](testing/recovery-path-regressions.md).

Authentication/decryption failures are reported as `InvalidPasswordException`;
this cannot distinguish a wrong password from encrypted-payload corruption.
Invalid or unknown-field JSON raises `CorruptedVaultException`. Account validation
also runs after decoding, before exposing a writable vault, and before saving an
entry-list snapshot. Invalid entries never cause an empty replacement vault.

## Account validation

The shared `model/SetupKey` and `model/AccountValidation` rules apply to loaded
entries, manual additions, the wizard and saved snapshots. Secrets use RFC 4648
ASCII Base32 (letters A–Z/a–z, digits 2–7), with correctly supplied padding or
omitted padding. ASCII space and U+0009–U+000D formatting whitespace are ignored
for validation/decoding. Unicode folding, other whitespace, invalid padding,
non-zero trailing bits and empty keys are rejected. Errors do not echo key data.

Known algorithms are exactly SHA1/SHA256/SHA512, digits are 6/7/8 and the period
is a positive Kotlin Int (up to 2,147,483,647 seconds). Nullable names and legacy
duplicate labels are valid stored data; new-name collision checks remain separate.
New additions store canonical uppercase padded keys. Loading/saving valid stored
entries preserves their original key text and all account parameters. Generation
canonicalizes only a temporary decoding value, never the stored entry.

Historical empty/non-generatable keys are rejected with the original file intact;
there is no automatic repair, silent deletion or format migration. See
[Compatibility](compatibility.md) for intentional differences from Desktop.

## TOTP

The generator uses a time-step counter, HMAC, dynamic truncation, and decimal
padding. SHA1, SHA256, and SHA512 are supported. Intended desktop-compatible
digit counts are 6, 7, and 8; vault boundaries enforce that range.
Generation independently applies the shared account rules and rejects negative
Unix times. Unknown algorithms, invalid digits/periods/keys and provider failures
raise a controlled `TotpGenerationException`, without key material or raw provider
diagnostics. There is no algorithm/period substitution or `------` placeholder.
The account card shows `Code unavailable` and no countdown on failure; other
valid cards still render. Successful countdowns use the account's actual period.
The default SHA1/6-digit/30-second arguments for newly created accounts remain
unchanged; they are not fallbacks for invalid supplied data.

Targeted fixed-time cases use public vectors from
[RFC 6238 Appendix B](https://www.rfc-editor.org/rfc/rfc6238.html#appendix-B).
The JVM suite covers all 18 published eight-digit results and their 6/7-digit
decimal suffixes, plus 162 independently generated boundary/parameter vectors.
Controlled countdown tests cover rollover without sleeps. Ten-digit generation
remains unsupported; these checks do not establish hardware/lifecycle behavior
or complete cross-platform vault interoperability.

## References

- [CryptoUtils.kt](../app/src/main/java/org/desktop2fa/desktop/watch/vault/CryptoUtils.kt)
- [Vault.kt](../app/src/main/java/org/desktop2fa/desktop/watch/vault/Vault.kt)
- [TotpGenerator.kt](../app/src/main/java/org/desktop2fa/desktop/watch/vault/TotpGenerator.kt)
- [Desktop cryptographic design](https://github.com/wrogistefan/desktop-2fa/blob/main/docs/crypto.md)

## Explicit migration backend (not yet user-accessible)

`migrateVaultToV2` authenticates the exact bounded v1 bytes, checks a private
baseline, and requires explicit per-user consent. It exclusively creates and
syncs `noBackupFilesDir/transfer-migration/vault-v1.d2fa`, verifies byte count and
SHA-256 locally, rechecks the source, and uses the existing atomic writer for v2.
A failed copy never authorizes replacement or cleanup. An existing/partial copy
blocks another migration. After uncertain publication, authenticated rereading
classifies the actual complete snapshot; no copy-back or automatic retry occurs.

The helper has **no application caller**. It must run under the existing session
writer mutex/non-cancellable mutation boundary. Startup must inventory the
retained archive and offer read-only recovery (including when main is missing)
before migration can be offered. Consent/lifecycle integration, Android backup
behavior and directory/power-loss durability are not established by these JVM
tests. See [backend regression evidence](testing/vault-migration-backend-2026-11-12.md).
