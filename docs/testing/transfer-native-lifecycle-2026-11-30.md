# Native lifecycle and physical regression checkpoint — 2026-11-30

Base: Watch `ff387fb6aaf3fa4316d4f10de3d0b6a24a7521d7`, isolated branch
`fix/transfer-native-lifecycle`. Desktop inspected read-only at `d625a70723`.
BoringSSL remains `594a44291086dcc7cef06cabec4c0b47afd674c0`.
Local main's AGP upgrade, IDE files and other worktrees/conflicts were preserved.

## Change and compatibility analysis

- Shared product Android binding now declares the already-exported disconnect.
- Core stores one bounded 16 KiB pending plaintext write at a stable native
  address. Identical bytes/length are required on retry. Completion, fatal error,
  disconnect and destruction cleanse this controlled buffer.
- Authenticated close_notify ends the old channel without destroying its imported
  credential. Application operations remain rejected until explicit disconnect
  and a fresh full profile-checked TLS. Authentication/record/profile errors
  invalidate the credential. No session or reconnect budget is extended.
- Test-only bounded BIO/shutdown drivers exercise actual SSL_write WANT_WRITE
  and encrypted close_notify; production exports and APK guards reject these
  helpers. The JNI/CFFI peer exercises fresh JNI caller buffers.
- CMake's build-time source check reuses its configured Git executable, retaining
  the exact-HEAD and clean-source checks. This supports Windows Git when WSL's
  NTFS status scan is excessively slow; it does not skip source validation.

No vault/KDF/storage-format/protocol change or migration is introduced. Ordinary
builds remain native-disabled and offline; no receiver entry point is enabled.
The shared source differs from Desktop's manifest/pin and needs a coordinated
reviewed import. In particular Desktop NativeChannel currently calls close on
every negative native I/O result: core retention alone does not make its
close_notify path reconnectable. A future adapter must handle a successful
explicit disconnect as recoverable channel loss and preserve the original
session/credential deadlines; fatal disconnect failures still close the owner.

Threat analysis: only a fully authenticated/profile-checked channel may retain
credentials after close_notify. Altered records and failed authentication must
not acquire reconnect rights. A changed pending write must fail rather than
publish mixed plaintext. The new bounded buffer adds up to 16 KiB per live native
context (maximum 64 contexts); lifecycle ownership must still close handles.
Tests do not establish erasure of all copies, an independent audit, completeness
of malicious TLS-profile tests, or release readiness.

## Executed host checks

- Repository Wrapper on Windows:
  `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug --stacktrace`
  passed on the unchanged base: 474 tests, 0 failures, 2 skipped (optional Desktop
  bridge). The Kotlin nullable-receiver warning in MigrationRecoveryTest remains.
- `.\gradlew.bat :app:assembleDebugAndroidTest --stacktrace` passed for the base.
- `.\gradlew.bat -p native/poc/kotlin jar --stacktrace` passed with the extended peer.
- `D2FA_TEST_CMAKE=<SDK CMake> python -m unittest discover -s native/poc -p
  'test_*.py' -v`: 16 cases, 14 passed, 2 expected skips on Windows. Initial
  invocation failed because CMake was absent from PATH; explicit SDK CMake fixed
  the environment, without weakening the clean/dirty/staged/untracked/pin guard.
- Final Linux/WSL Clang 18.1.3 CTest: 1/1 passed (7.80 s), including 1000
  exchanges, actual bounded-BIO WANT_WRITE with a different caller buffer,
  rejection of changed retry bytes/length, close_notify in both directions,
  altered-record rejection and fresh TLS after recoverable disconnect.
- Extended Kotlin/JNI peer with Python 3.12, CFFI 2.0.0, pycparser 2.23 and
  Temurin 17.0.21.1+2: 1000 exchanges passed, including repeated JNI writes,
  bidirectional close_notify, reconnect, negative cases and absent keylog.
- Real-core Python loopback smoke: 9 cases, 8 passed, 1 Windows-only skip on Linux.
- Separate ASan/UBSan wrapper + pinned BoringSSL build, leak detection and
  halt-on-error: CTest 1/1 passed (20.97 s). Rebuilt interop library with test API
  OFF; private BoringSSL/test API export guard passed.
- Three-ABI native app and instrumentation APK builds passed. Final command:
  `.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest
  -Pd2faTransferNative=true -Pd2faBoringSSLSource=<clean pinned checkout>
  --max-workers=2 --stacktrace`. APK identity/licenses/three ABIs/required JNI
  disconnect/private exports/no test API/offline permission guard passed.
- ON-to-OFF `.\gradlew.bat :app:assembleDebug -Pd2faTransferNative=false
  --stacktrace` and ordinary test APK assembly passed. Ordinary APK verifier
  confirmed no transfer library/notices and no network permission.

WSL clears `/tmp` at distribution shutdown in this environment. An initial
successful CTest build was lost there; final JNI/sanitizer verification used
`/var/tmp/d2fa-watch-native-20261130` and a clean local shared clone at the exact
pin. Failed setup attempts were not counted as tests. Local logs, generated
scripts, APKs and raw instrumentation status are retained under ignored `build/`.
Windows/macOS native execution, upstream test-suite reruns, full Desktop bridge,
full hostile TLS-profile matrix and paired receiver acceptance remain NOT RUN.

## Physical Watch checkpoint

Owner authorized debug installation on a test Watch; synthetic data only.
SM-L705F, API 36, security patch 2026-07-05; supported ABIs
`armeabi-v7a,armeabi` (not arm64). Initial battery 99%, 31.1 C, not charging.
Base debug app and instrumentation APK installed successfully.

An invocation of the seven-class regression subset writes only synthetic test
status to `/data/local/tmp/d2fa-20261130-core.txt`, so an ADB disconnect does not
lose its evidence. ScreenCaptureDeviceTest passed its one case. The following
Keystore-loss case did not report completion; there is no aggregate pass.
At a diagnostic checkpoint the test process used about 290 MiB RSS and the
Watch was dozing. Its elapsed duration greatly exceeds the historical workload;
cause is not established. The display timeout was temporarily changed from
30000 to 600000 ms while investigating, then restored and read back as 30000 ms.
The long invocation was explicitly force-stopped; its report remains incomplete.
At stopping, battery was 93%, temperature 37.2 C; the Watch was left to cool.
An attempted package ART speed compilation returned exit 1 without a result;
it is not recorded as successful optimization.

The opt-in NativeTransferDeviceTest runs both native endpoints locally on Watch,
100 full authentications and fresh-TLS reconnects, without accounts, sockets,
vault access or test-key API. Its median/p95 measure a local pair on one CPU,
not Desktop-to-Watch network authentication or the contract's paired timing gate.
It passed 1/1 in 22.974 s: 100 initial authentications and 100 fresh-TLS
reconnects; local-pair median 133 ms, p95 137 ms. The bounded 300-second partial
wake lock is instrumentation-only and released in finally; no production
wake-lock behavior changed.

Final native-enabled debug APK SHA-256:
`644125f4840e610083521f7801410dd5d4f589b53d86a730ca0e944572fd3b88`.
Corresponding test APK:
`1e127c93947649b2772bc9fbc2bd5502c8b04e57b69496aae345e6d2d34d7a8b`.
These identify local tested artifacts, not reproducible-build attestations.

A separate light regression invocation passed 2/2 in 2.598 s: packaged backup
exclusions and synthetic valid/invalid TOTP presentation. It performs no KDF.
Together with the initial capture case and product JNI smoke this is four
completed cases across separate invocations, not a passing 17-case session suite.

Current OEM keyboard/AOD/recents/device-lock observations, full lifecycle suite,
paired Wi-Fi/no-Internet/phone-off acceptance remain pending.
Historical reports are not substituted for this run. No issue is closed here.

## Restoration and retained evidence

Ordinary native-disabled app and matching test APK were restored. Streaming
installation initially returned an empty error; explicit non-streaming retry
succeeded. The opt-in native test was then correctly skipped (runner status -4),
not counted as a pass. Both package processes were force-stopped; no target
process remained. Display timeout read back as 30000 ms. Final battery 91%,
temperature 33.5 C, not charging. No device credential was read or changed.
Samsung HoneyBoard remained selected. The four owned `/data/local/tmp` status
files were removed only after their local copies were verified present.

Eight synthetic cache directories were listed without reading their contents
(seven restart directories and one capacity directory). A pre-run directory
snapshot is unavailable, so attribution to this invocation is not established;
they were preserved rather than deleted. Cleanup of interrupted-run preferences
or synthetic Keystore aliases is not claimed. Raw test reports are copied into
`build/device-results`; no personal vault was inspected or used as a fixture.

Next work: diagnose the incomplete KDF/Keystore run without reducing Argon2id;
coordinate the Desktop negative-I/O/disconnect adapter and shared-source pin;
then integrate the Watch transport and explicit consent UI in separate changes.
The evidence above does not close #27/#30/#37/#13 or Desktop T03/T05/T06/T07.
