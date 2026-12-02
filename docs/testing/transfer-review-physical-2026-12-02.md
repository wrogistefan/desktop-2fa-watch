# Physical Watch transfer review checks (#107), 2026-12-02

Baseline: main 8e24491, including the review component (#104) and route (#106).
Device: Samsung SM-L705F, Android 16 / API 36, physical 480x480 round display.
This is local UI/storage evidence, not paired Desktop or network acceptance.

## Isolation and reproduction

The installed user application and its vault were not opened, updated or read.
Before installation, `pm list packages` confirmed the separate test ID was absent.
A local Gradle init script added an ID suffix to debug only:

```groovy
allprojects { p ->
    p.pluginManager.withPlugin('com.android.application') {
        p.extensions.getByName('android').buildTypes.getByName('debug').applicationIdSuffix = '.reviewcheck20261202'
    }
}
```

Build with the repository Wrapper (the init script is local, not a product change):

```powershell
.\gradlew.bat --gradle-user-home <local-gradle-cache> -I <local-isolation.gradle> :app:assembleDebug :app:assembleDebugAndroidTest --stacktrace
```

`aapt2 dump badging` confirmed app ID
`org.desktop2fa.desktop.watch.reviewcheck20261202` and test ID ending `.test`.
After installing only these two new APKs, `pm list instrumentation` confirmed
that the runner targets that separate application. Each route case uses a newly
created allowlisted synthetic cache directory and an empty encrypted Watch v2
vault. All passwords, account labels, identifiers and keys are public synthetic
fixtures. No native provider, socket, discovery or Desktop process is involved.

```powershell
adb -s <test-watch> shell input keyevent 224
adb -s <test-watch> shell am instrument -w -r -e class org.desktop2fa.desktop.watch.presentation.TransferReviewDeviceTest,org.desktop2fa.desktop.watch.presentation.TransferReviewRouteDeviceTest org.desktop2fa.desktop.watch.reviewcheck20261202.test/androidx.test.runner.AndroidJUnitRunner
```

## Executed cases

Final combined result: **9/9 passed, zero failures, 241.908 seconds**.
The complete on-device runner output was pulled to the ignored local artifact
`app/build/physical-results/review-final.log` before cleanup.

| Component | Assertion |
| --- | --- |
| Literal metadata and scrolling | Names and exact TOTP settings are reachable; no keys in semantics; only an explicit tap approves |
| All-skipped batch | Still requires an explicit approval tap |
| Incomplete preview | Approval disabled; cancellation remains available |
| Component Lock | Calls Lock without approval |
| Routed approval | Actual MainActivity review; encrypted file unchanged before tap; one account and one receipt after save and authenticated reload |
| Routed Cancel | Review disappears, vault remains open, exact encrypted bytes unchanged; queued approval cannot save |
| System Back | Same preservation guarantees through injected Android Back |
| Routed Lock | Session/review disappear; queued approval cannot save; exact encrypted bytes unchanged |
| Screen off / wake | Injected sleep/wake clears session/review; resumed Activity does not restore approval; queued approval cannot save; exact encrypted bytes unchanged |

The local protocol peer drains output and supplies PING every five seconds through
MainActivity.networkAction with the captured UI token. It never renews local
inactivity, grants approval, changes the clock or extends production deadlines.
Peer jobs are cancelled before transport closure/fixture disposal. This keeps a
responsive peer during expensive authenticated storage work without weakening
the 15-second frame budget or 60-second inactivity policy.

## Initial failures and corrections

- First combined run: **9 executed, 5 failures, 276.973 s**. Four component cases
  lacked a Compose hierarchy while the device was Dozing. The four non-approval
  route cases passed (Cancel, Back, Lock, screen-off/wake).
- The component host now explicitly wakes the device and keeps its own test
  window awake. It changes no global AOD, screen timeout, keyboard or credential
  setting. Its next run passed all four component cases.
- The diagnostic run (**5 executed, 1 failure, 106.365 s**) reproduced the approval
  failure as `screen=MAIN, busy=false, phase=DISCONNECTED, uiOwner=true,
  unlocked=true, error=null`. The original synthetic peer sent no further frames
  during the real multi-KDF commit, exceeding the normal frame budget. This is
  not reported as a vault reset, cryptographic failure or proof of network behavior.
- With the responsive local peer, the isolated approval case passed **1/1 in
  86.342 s**, including fixture creation, unlock, prepare, commit and reload.
  That total is not an isolated commit/KDF measurement or a performance guarantee.
- An intermediate combined run lost its host ADB output. Its own-process TestRunner
  log recovered seven completed passing cases and a Cancel-case failure at the
  initial unlock-screen wait, before REVIEW (`STORAGE_ERROR`, no owner, no active
  vault). The last Lock case had no completed result when this test-only process
  was stopped for a clean rerun. This is not counted as 9/9. Fixture KDF work can
  outlast the display timeout between cases; each route case now wakes and checks
  the display immediately before Activity launch, without changing production
  locking. Final output is written on-device with `nohup` before collection, so
  a dropped host ADB stream cannot erase its result.
- ADB disconnected before initial installation and later between runs; a local
  reconnect to the same Watch restored it. No unrelated device was used.
- An intermediate battery sample was 87%, 35.1 C; it is context, not a benchmark.

## Build checks and limits

Isolated app and test APK compilation passed. The standard command
`./gradlew.bat --gradle-user-home <local-gradle-cache> :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest --stacktrace`
also passed. Gradle reused the JVM task as UP-TO-DATE because production/JVM
sources are unchanged: the cached report has 609 cases, zero failures/errors and
two expected skips (Windows symlink and opt-in actual pinned Python). This is not
a new JVM execution; hosted exact-head CI remains required. Both standard APKs
built, and the ordinary APK guard passed with
`python native/poc/verify_android_poc.py app/build/outputs/apk/debug/app-debug.apk --watch-app --without-native --offline`.
Standard-ID APKs were never installed on the Watch. `git diff --check` passed.
After the final run, both session-created `.reviewcheck20261202` app/test
packages were uninstalled successfully, removing their synthetic fixtures and
any earlier failed-run artifacts. The session-created on-device log was removed
and its now-empty directory removed non-recursively. Package inspection then
listed only the two pre-existing original app/test package IDs. The original
app/test packages were not uninstalled, updated or cleared. No production source, vault format, wire profile,
KDF, permission, Desktop contract or migration changes are made by this issue.

Compose semantics/scroll/callback assertions ran on the physical display. No
human readability, complete round-edge/glyph clipping, screen capture, recents,
accessibility or OEM ambient matrix is certified here. The screen-off test does
not replace an AOD on/off matrix. No PIN, AOD or keyboard setting was changed.
No radio/TLS/JNI/reconnect/process-death/paired Desktop or complete T0–T12 result
is claimed. #13 and its remaining physical/platform gates remain open.

## Kilo follow-up

The 803393d review raised two warnings about passing a possibly absent shell
descriptor directly to AutoCloseInputStream, one in each test helper. Both are
accepted: checkNotNull now reports a fixed, secret-free test failure before
opening the stream. The successful wake/key-event path and all production code
are unchanged. Both standard APK tasks passed after this correction;
exact-head CI and re-review remain required before merge. The physical 9/9 result
above precedes these two failure-path guards; no new physical execution is
claimed for the follow-up, and the test packages have already been removed.
