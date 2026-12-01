# Physical transfer pump and isolated Keystore checkpoint

Owner reconnected the authorized test Watch on 2026-11-30. SM-L705F, API 36,
security patch 2026-07-05; ABIs `armeabi-v7a,armeabi`. Initial battery 79%,
temperature 32.8 C, not charging. Desktop code and real user vaults were not
accessed or modified. APK updates used `adb install -r -t`, never uninstall or
app-data clearing.

## Product JNI/frame composition

`NativeTransferPumpDeviceTest` initially failed because the harness read from
its server before that endpoint completed TLS. Client completion alone does not
mean its queued Finished reached the server. The fixture now separately requires
server `tlsStep == 1` before server application I/O. The product library correctly
rejected the premature read. No production authentication/profile/deadline rule
or native source changed.

After native-enabled test APK rebuilding/reinstallation, the explicit
`-e d2faNativePump synthetic` invocation passed 1/1 in 2.951 s: ten fresh
PAKE/TLS pairs, fragmented round trips including 256 KiB, credential retention
and reconnect reservation. Both roles run locally on Watch, not across Wi-Fi.
See [pump report](transfer-tls-pump-2026-11-30.md) and retained local raw reports
under ignored `build/validation/pump-device-*.txt`.

## Isolated historical-key-loss case

An initial selector invocation produced no final instrumentation result. The
quoted-method retry started but also ended without a test verdict. Android's
package exit history recorded `finished inst state=empty` / force stop, not an
assertion verdict or evidence of OOM. A sampled process used 93.3% CPU and 264 MiB
resident memory; these are samples, not peaks. A Java trace attempt required root
and yielded no usable stack. No root access was enabled.

The test-only harness now emits fixed phase names without payload/alias/password
and holds a bounded 180-second partial wake lock, released in its cleanup finally.
The existing app permission was unchanged; no production wake-lock behavior was
added. A detached `nohup am instrument` writes an owned `/data/local/tmp` report
so that the result does not depend on a continuously connected host ADB command.

The isolated method
`KeystoreLossDeviceTest#deletingOnlyAnOwnedSyntheticKeystoreKeyPreservesVaultAndAllowsManualUnlock`
then passed 1/1 in 77.963 s. Its phases confirmed synthetic vault creation,
owned cache creation/key deletion, manual unlock and owned fixture cleanup.
Assertions verify unchanged encrypted vault bytes, failure to use the deleted
key, manual access using the original synthetic password and cache recreation.
The test touches only its random alias and synthetic context, never the default
production alias or user credential stores. Earlier interrupted fixture cleanup
is not claimed and no broad alias/cache deletion was attempted.

This is one whole test with several operations, not a standalone KDF benchmark.
Argon2 parameters are unchanged. Persistence and wake residency were changed
together; this successful run does not establish the cause of earlier incomplete
runs, or natural sleep/ambient behavior. It does not make the old 17-case suite
a pass or close #27/#30/#37/#13.

## Restoration and remaining verification

Ordinary native-disabled offline app and matching diagnostic test APK compiled,
passed ordinary APK packaging/permission verification and installed successfully
before the passing isolated Keystore run. Screen timeout was read as 30000 ms;
it was not changed. A single wake key event was used; device credentials and
keyboard selection were not changed. Last intermediate battery measurement was
77%, 33.5 C, before the successful bounded-wake test.

ADB disconnected during the initial final-state checks. After the owner woke the
Watch and ADB reconnected, the optional pump test correctly skipped (status -4)
on the ordinary native-disabled app; this is not a passed native test. Both own
package processes were force-stopped. Screen timeout read back as 30000 ms;
final battery was 76%, 33.0 C. The complete Keystore report was copied locally
as `build/validation/keystore-wake-device-20261130.txt` before disconnect. Its
exact owned device path was absent at final cleanup; no broader deletion occurred.

Android session/socket bridge lifecycle, Wi-Fi/routing/permissions, paired
Desktop, full lifecycle suite and natural ambient remain NOT RUN for these changes.
No real-secret receiver is enabled by this checkpoint.

## PR #86 review follow-up — 2026-12-01

The synthetic pump test now names TLS_AUTHENTICATED and cites the pinned C ABI
core.h d2fa_tls_step contract: 1 is full profile-checked authentication, 0 needs
I/O and -1 fails. The application-I/O gate and numeric value are unchanged.
The ordinary debug Android test APK compiled successfully with the repository
Wrapper in 56 seconds (`:app:assembleDebugAndroidTest --stacktrace`). This is
compilation of the clarified test, not a new physical pump execution. The
historical physical result and its limitations above remain unchanged.
