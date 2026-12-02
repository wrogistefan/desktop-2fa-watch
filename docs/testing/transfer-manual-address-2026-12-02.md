# Manual Desktop address component (#109), 2026-12-02

Baseline: main 780135d. This change adds the internal
[manual IPv4/port form](../transfer/manual-address-ui-v1.md), not a receiver entry.

## Verification

Repository Wrapper:

```powershell
.\gradlew.bat --gradle-user-home <local-gradle-cache> :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest --stacktrace
```

Passed: **614 JVM cases, zero failures/errors, two expected skips** (Windows
symlink creation and opt-in actual pinned Python bridge); both APKs built.
Five new JVM cases exercise valid explicit ports, invalid numeric/address syntax,
hostname/IPv6/URI rejection, ASCII/range/length checks, overlong-input clearing,
Back state and redacted rendering. The existing endpoint parser remains unchanged.

Ordinary APK guard passed:

```powershell
python native/poc/verify_android_poc.py app/build/outputs/apk/debug/app-debug.apk --watch-app --without-native --offline
```

`git diff --check` passed. The first combined build caught three test compilation
errors caused by chaining performImeAction after text operations returning Unit.
Separating those calls corrected the test code; it is not counted as a passing
build. The complete successful Wrapper command above followed that correction.

## Executed emulator UI

Own Wear_OS_Large_Round instance, API 37, 454x454, port 5580, hidden/headless
SwiftShader, `-read-only -no-snapshot -no-window -no-audio`. No base AVD snapshot
or userdata was overwritten. A local Gradle init script added debug application
ID suffix `.manualcheck20261202`. Its previously absent app/test IDs and runner
target were checked before use. Only those separate packages were installed.

```powershell
.\gradlew.bat --gradle-user-home <local-gradle-cache> -I <local-isolation.gradle> :app:assembleDebug :app:assembleDebugAndroidTest --stacktrace
adb -s emulator-5580 shell am instrument -w -r -e class org.desktop2fa.desktop.watch.presentation.TransferManualAddressDeviceTest org.desktop2fa.desktop.watch.manualcheck20261202.test/androidx.test.runner.AndroidJUnitRunner
```

**5/5 passed in 36.989 seconds**:

- IME Next changes fields; Done does not connect; explicit Connect returns the
  exact synthetic numeric target.
- Invalid address/port and an overlong paste cannot submit another target.
- Back from port returns to address before cancelling; Lock is independent.
- Busy disables Connect/Edit while Cancel and Lock remain available.
- A rejected local-action guard prevents the callback despite a valid target.

The callback captures a TEST-NET synthetic address and never opens a connection.
No vault, code, secret, native provider or Desktop instance is used. Both new
packages were uninstalled successfully and only this emulator was closed with
`emu kill`. No physical Watch interaction, keyboard/AOD/credential setting change
or existing user application update occurred in this issue.

## Risk and compatibility boundaries

Rejecting malformed/overlong input rather than truncating it avoids requesting a
different target. Endpoint validity is neither permission nor peer identity.
All UI actions use a required caller-supplied local guard; the caller must still
bind the exact current screen/session and reject duplicate/stale requests before
permissions/Wi-Fi/reservation/controller startup. This component performs no I/O,
auto-connect, DNS resolution, migration or account approval. Drafts are in memory
only and diagnostic rendering is redacted. Ordinary builds remain offline.

No wire/vault/crypto/KDF/TOTP, permission, existing endpoint API or Desktop change;
no migration required. MainActivity routing, physical/native OEM IME checks,
permission/discovery/Wi-Fi/controller composition and full paired T0–T12 acceptance
remain **NOT RUN / pending**. Earlier physical review results cover a different
component and are not evidence for this new form. Hosted exact-head CI and actual
Kilo summaries/inline findings must be inspected before merge.

## Keyboard-hint follow-up

After the initial 5/5 run, the IPv4 field's keyboard hint was changed from Decimal
to Uri with autocorrection disabled, to allow literal periods rather than request
a locale-specific decimal keyboard. Numeric IPv4 validation remains unchanged;
URLs/hostnames are still rejected. On the same read-only/emulator isolation setup,
the complete five-case UI class passed again: **5/5, 43.319 seconds**. Both
session-created packages were removed and this second emulator was closed.
An initial install attempt before Package Manager was ready failed; installation
succeeded after sys.boot_completed=1 and service package readiness were confirmed.

The 614-case local JVM result above precedes this hint-only adjustment. Standard
app/test APK compilation and the ordinary offline/no-native guard were repeated
after it; exact-head hosted full JVM/Python/APK checks remain the merge gate.
The first hosted attempt on 3b5b3a5 failed resolving the unchanged Foojay 1.0.0
plugin before compilation/tests. A retry of that same commit passed without a
build-configuration or pin change. New-head CI and actual Kilo re-review must
still pass for the keyboard adjustment.
