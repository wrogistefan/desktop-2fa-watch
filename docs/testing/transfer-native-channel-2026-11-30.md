# Native-channel worker checks — 2026-11-30

Dependency: the locally tested Watch startup codec branch (`911cfef`). The worker
adds no network entry point, permission, vault/KDF/storage change or new native
cryptography. The actual JNI port is app-specific and compiled only with
`d2faTransferNative=true`; the shared native source and PoC binding are unchanged.

## Threat and compatibility analysis

The wrapper must not treat PAKE or RESUME_OK as authentication, publish data after
an exact monotonic cutoff, reuse an old channel callback for a replacement, replace
a pending write, or release a failed-cleanup owner as if resources were gone.
Original START/session lifetime cannot be renewed by reconnect, packets or UI
ticks. Explicit Lock remains the UI/session owner's immediate invalidation path;
this blocking worker does not replace that policy or implement the three-PAKE
receive-screen budget. Cleanup failures remain observable and retryable.

One pending plaintext copy is bounded to 16 KiB and cleared on completion/closure;
there is no secure-erasure claim for every JVM/JNI/library/OS copy. Public point
fixtures in scripted-API tests are not real PAKE/authentication evidence.
Default builds stay offline/native-disabled. No existing user migration or
Desktop vault/native ABI change is needed.

## Executed checks and remaining limits

Scripted native-port JVM tests cover code/ID byte ownership, leading zeros,
PAKE/TLS application-I/O gates, context mismatch, native errors, exact code/
handshake/session cutoffs, slow completions, pending write ownership/retry,
partial/oversized results, graceful versus fatal loss, transport-close ack,
stale callbacks, TCP-inclusive reconnect counting/spacing, fresh TLS, close
failure/retry and fixed diagnostics without provider input/cause.

- Focused scripted-port/startup tests passed, followed by the final full command
  `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
  -Pd2faTransferNative=false --stacktrace`: 500 cases, 0 failures/errors,
  2 optional Python vault-bridge skips. This includes 18 new worker cases. No
  local full Python vault-bridge result is inferred from those skips.
- `.\gradlew.bat :app:compileDebugKotlin -Pd2faTransferNative=true
  -Pd2faBoringSSLSource=<clean pinned source> --stacktrace` passed, including the
  real app-specific JNI port. This is compilation, not a new three-ABI APK/runtime
  result. Final ordinary APK offline/no-native/no-notices verification passed.
- `.\gradlew.bat -p native/poc/owner jar --stacktrace` passed. The versioned
  [host harness](../../native/poc/owner/README.md) compiles the actual worker,
  codec, real app JNI port and production NativeCore binding. Linux/WSL with
  Temurin 17.0.21.1+2 passed 100 fresh Watch-owner authentications, 100 fresh-TLS
  reconnects, bidirectional public markers and fatal altered-record rejection.
  Both roles run in one JVM through real JNI, with no UI, network, vault or
  test-key API. Scripted backpressure/cleanup/late-callback tests remain distinct
  from these actual-native success/tamper cases.
- The host run reused the production-configuration Linux library from the earlier
  checkpoint; it is not a fresh upstream native build. Non-test/private export
  verification passed. Its SHA-256 is
  `b81e7f6b985f0b6493dce3e06cacb3982d2f8c7a4cd39c1ca92dcc241e5d0fb2`.
  Native source/C ABI/BoringSSL pin remain unchanged. An initial PowerShell JVM
  launch misparsed the unquoted library property before tests; quoting the entire
  argument fixed setup. The versioned harness run then passed.
- Both changed workflows parsed as YAML; relative links and `git diff --check`
  passed. Native CI is configured to build/run the host harness after the
  non-test export guard on Linux/Windows/macOS, and its path filters include the
  app worker/port. Those new hosted runs have not executed for this local branch.

Actual Android JNI-owner runtime composition, socket/Wi-Fi/permissions, physical
lifecycle, paired Desktop behavior and previously incomplete Keystore/KDF
diagnosis remain NOT RUN in this change. Prior direct-JNI Watch smoke is not a
result for this wrapper. Windows/macOS host checks and a new sanitizer/upstream
run are not claimed. The actual Watch may be disconnected for this local stage;
it is needed again for the platform and paired acceptance gates above.
