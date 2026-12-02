# Transfer review component — 2026-12-01

Scope: issue #103, branch feature/103-transfer-review, baseline main e426691.
All fixtures are disposable synthetic data; no personal vault or credentials used.

## Checks

- Command: `./gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest --stacktrace`.
  Uses repository AGP 9.4.1 and SDK 37; the owner's main-checkout AGP 9.5.3 is untouched.
  Result: BUILD SUCCESSFUL, 606 JVM cases, zero failures/errors, two skips (Windows symlink and opt-in actual pinned Python bridge). Both APKs built.
- Both debug APKs compiled successfully, including four prepared UI tests.
- Ordinary APK verification passed:
  `python native/poc/verify_android_poc.py app/build/outputs/apk/debug/app-debug.apk --watch-app --without-native --offline`.
- ADB returned no attached devices. Instrumented UI/device/round-screen/Back and
  lifecycle integration checks: NOT RUN. Compiling test APK is not a device result.
- Initial sandbox invocation could not access Gradle cache; rerun used the existing
  local Gradle cache outside the sandbox. APK verifier required ANDROID_HOME.

## Evidence boundaries

JVM regressions cover literal Unicode/markup labels, exact TOTP parameters,
add/skip decisions, baseline preservation and defensive preview-list copies.
Prepared UI cases cover metadata visibility, absence of separate key values,
explicit approval including all-skipped batches, disabled incomplete preview,
cancellation and independent Lock callback. They have not run on Android.

No app routing, network permission, wire/vault format or crypto change. Screen
callbacks alone do not prove immediate session locking, stale-view rejection or
safe reception; future integration must use the existing exact-candidate guards.
Paired Desktop/device and final release gates remain pending.

## Kilo disposition for 4f1ac4a

Read the actual summary and inline comment, not only the successful check.
One suggestion: https://github.com/wrogistefan/desktop-2fa-watch/pull/104#discussion_r4754968756

Retained behavior for owner review: do not replace requireNotNull with empty labels.
TransferOffer has a private constructor. Its parser requires string issuer/account
fields and rejects absent, null and non-string values before constructing incoming
entries. TransferPlanner builds preview exclusively from offer.accounts, never
from nullable historical baseline labels. TotpEntry fields are immutable. Therefore
this suggestion describes a hypothetical future contract change, not a reachable
null path in the current flow. A future parser/source change must preserve this
invariant or explicitly reject invalid input; silent fallback would obscure it.
requireNotNull throws IllegalArgumentException, not the IllegalStateException
named by the comment. Existing exact-identity/session guards are unchanged.
The summary recommends addressing the suggestion before merge despite a green
check; this rationale remains subject to explicit owner acceptance.
