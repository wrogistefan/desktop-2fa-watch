# Watch pre-TLS codec checks — 2026-11-30

Base: Watch `4b0d1326f1c84dc9a505e3da1a0a3ebe4ba08389` (merged native lifecycle
fix #81). Scope: internal schemas/context checks only; no receiver activation,
network permission, socket, cryptography, vault format, KDF or Desktop changes.

Synthetic JVM regressions cover exact Watch message shapes/manual null, discovery
sid and wid binding, profile mismatch, canonical Base64/trailing bits/point size,
PAKE/RESUME context mixing, caller buffer ownership, wrong direction/response type,
missing/extra/duplicate/escaped-duplicate fields, version syntax, malformed UTF-8,
BOM/trailing content, 2048-byte boundary and fragmented PAKE_B followed by TLS.
The frame test rejects an oversized prefix before consuming the following body.
Static errors are checked without including input or original exceptions.

Seven public fixtures are generated and checked by the actual Desktop codec at
`d625a70723850668a8edebf556b0d4741e8937d4`. Source Git-blob SHA-256 provenance is
stored with them; Windows checkout line endings do not change it. Kotlin compares
all four outbound variants and validates all three inbound messages. CI checks
fixture regeneration against that separate pinned checkout; the older Desktop
vault-interoperability pin remains unchanged. The codec imports only the pure
Desktop protocol modules and uses no vault or native library.

Reproduce with `python tools/interop/generate_transfer_preflight.py
--desktop-source <clean pinned checkout> --check`. The check does not rewrite the
fixture and normalizes text-file line endings. A wrong revision or dirty Desktop
source is rejected before module import.

The codec does not establish authentication; point fixtures are parser-only
synthetic bytes. Timing, attempt enforcement, native/socket ownership and composed
Desktop-to-Watch transport are NOT RUN here. Physical Watch evidence from #81 does
not substitute for testing this future composed transport. Wire signatures,
formats, KDF and existing users' data remain unchanged; no migration is needed.

Executed on Windows with the repository Wrapper and Android SDK 37:

- `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug --stacktrace` passed:
  482 cases, 0 failures/errors, 2 optional Desktop-vault bridge skips. Existing
  vault/crypto/TOTP/session regression suites ran; this is not a local full
  Python vault-bridge result. The existing nullable-receiver compiler warning in
  MigrationRecoveryTest is unrelated to this codec.
- After the final negative Base64 vectors, `.\gradlew.bat :app:testDebugUnitTest
  --tests '*TransferPreflightTest' --tests '*TransferWireTest' --stacktrace`
  passed: 19 cases, no failures/errors/skips (8 startup, 11 existing wire cases).
- Actual Desktop fixture generation and `--check` both passed. SHA-256 source
  provenance uses Git blobs; fixture text comparison normalizes line endings.
- Relative documentation links and `git diff --check` passed. An initial build
  caught a helper name colliding with Kotlin context-parameter syntax; the helper
  was renamed, without enabling experimental compiler features.

CI is configured to verify the fixtures with a separate exact Desktop source pin
before the existing full interoperability/build runner. That workflow change
has not yet executed for this local branch. Native/sanitizer/platform/device
checks are not reclassified as passing tests of this future composed transport.
