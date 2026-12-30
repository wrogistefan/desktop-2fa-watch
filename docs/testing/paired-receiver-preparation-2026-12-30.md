# Private Desktop → Watch preparation — 2026-12-30

The APK below records the first preparation stage. A subsequent owner-reported
setup typo/unknown password led to a local confirmation-field fix and replacement
APK at the same build path; see [the follow-up](password-confirmation-2026-12-30.md)
for the current source, APK hash, physical UI test and authorized second reset.

## Source and scope

Receiver source: `feature/manual-receive-integration`, commit
`3a3a0f023c14731cf0277fcd2676e217f8375a0c`, existing worktree
`.worktrees/transfer-review-routing`. Initially clean. No product code changes
were needed. Main checkout remains `cbaa7788ff1a6e178260ee236fb3eda5c0e9a664`;
its Gradle and IDE changes were left untouched. Live remote main remains
`7033b0874e7612ace9e3ef32b12ad0f4e2df32b3`.

PR #112 and issue #111 remain OPEN. Live final-head Android CI run 46948420595,
native packaging 46948420590, and native transfer run 46948420661 succeeded
(interop, sanitizers, Windows/macOS). Sourcery was skipped. Kilo's actual updated
summary says No Issues Found; all three inline threads are resolved:

- Check focus before provider initialization and again after the worker returns.
- Share MAX_ATTEMPTS; the limit remains three.
- Keep explicit Connect after LAN permission: permission grants no receive consent
  and retains no endpoint/start continuation. No automatic retry was introduced.

These dispositions are presented for owner acceptance before any merge. No merge,
publication, release or distribution-channel change was performed.

All 12 Watch HEAD Git blobs match the Desktop native source manifest SHA256s.
The v0.3 contract Git blobs in Watch and Desktop HEAD are identical. Desktop was
read only. Its existing installer SHA256 was rechecked:
`dc0e3d9328ff35ba088e8ade868d61e3733d84b9b165465d6fc5c7853ba32843`.

## Local checks

Commands run from the receiver worktree using the repository Wrapper and existing
`--gradle-user-home C:/Users/lukas/.gradle`:

```powershell
.\gradlew.bat --gradle-user-home C:/Users/lukas/.gradle :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest --stacktrace
python native/poc/verify_android_poc.py app/build/outputs/apk/debug/app-debug.apk --watch-app --without-native --offline
python -m unittest discover -s native/poc -p 'test_verify_*.py' -v
```

Wrapper check: BUILD SUCCESSFUL, 8m 2s; 628 cases, zero failures/errors, two
expected skips (Windows symlink and opt-in actual pinned Python bridge).
Offline/no-native APK guard passed before the native build. Verifier regression:
9/9 passed after adding installed SDK CMake to PATH. First invocation failed
because CMake was absent from PATH; that failure is not counted as a pass.
The actual pinned Python bridge was not executed in this preparation.

Pinned native checkout is clean at
`594a44291086dcc7cef06cabec4c0b47afd674c0`, under
`.worktrees/transfer-v03/build/transfer-poc/boringssl`.
Toolchain: SDK 37, NDK 28.2.13676358, CMake 3.22.1. JAVA_HOME was set to local
JBR 17 for Wrapper launch; repository daemon criteria select Java 25.

```powershell
.\gradlew.bat --gradle-user-home C:/Users/lukas/.gradle :app:assembleDebug :app:assembleReceiverDebug :app:assembleReceiverDebugAndroidTest -Pd2faTransferReceiver=true -Pd2faTransferNative=true -Pd2faBoringSSLSource=C:/Users/lukas/AndroidStudioProjects/desktop-2fa-watch/.worktrees/transfer-v03/build/transfer-poc/boringssl --stacktrace
python native/poc/verify_android_poc.py app/build/outputs/apk/receiverDebug/app-receiverDebug.apk --watch-app --receiver-debug
python native/poc/verify_android_poc.py app/build/outputs/apk/debug/app-debug.apk --watch-app --offline
.\gradlew.bat --gradle-user-home C:/Users/lukas/.gradle -Pd2faTransferNative=false :app:assembleDebug --stacktrace
python native/poc/verify_android_poc.py app/build/outputs/apk/debug/app-debug.apk --watch-app --without-native --offline
```

Native build: BUILD SUCCESSFUL in 18m 44s, all three ABIs and receiver AndroidTest
APK built. Both native-enabled APK guards passed. D2FA_TEST_API is OFF. Generated
BuildConfig before turning the option off confirmed receiver=true only for
receiverDebug and false for ordinary debug. Final option-off rebuild succeeded
in 1m 36s and offline/no-native guard passed, excluding stale native/notice payload.
No instrumentation test was run during this preparation.

Final receiver artifact (relative to this worktree):
`app/build/outputs/apk/receiverDebug/app-receiverDebug.apk`.
Absolute path:
`C:\Users\lukas\AndroidStudioProjects\desktop-2fa-watch\.worktrees\transfer-review-routing\app\build\outputs\apk\receiverDebug\app-receiverDebug.apk`.
SHA256: `cc962b56f11a82d4824399f0a87a962e57bf9bc9d1615bdffbd1ca8cce3dc493`.
Package `org.desktop2fa.desktop.watch`, versionCode 4,
versionName `0.3.0-receiver-synthetic`, label `2FA Receiver SYNTHETIC`, target 37.
Native ABIs: armeabi-v7a, arm64-v8a, x86_64. Packaging guard checks permissions,
legal assets, private exports, required JNI entry points and no test-key API.

`apksigner.bat verify --print-certs` passed for installed previous APK and the
receiver. Both have the same certificate SHA256:
`942a934b187aad9a273eb64dc6bb46c77d73310a94978cffa4305145406caaa9`.
The matching application ID, debug certificate, unchanged versionCode and
supported device ABI permit an in-place update without downgrade flags.

## Physical device and first trial

ADB initially listed no devices. A single paired TLS-connect service was found;
explicit connection identified Samsung SM-L705F, API 37, watch characteristics,
ABI `armeabi-v7a,armeabi`. Installed package is
`org.desktop2fa.desktop.watch`, versionCode 4, versionName 0.3.0, debuggable.
Only its APK and package metadata were read, never private application data.
No uninstall, data clear, reset or vault read was performed.

Installation used explicit device serial and `adb install -r` with the receiver
APK above. ADB returned exit 1 with an empty failure reason after streamed
installation. This ambiguous host result was investigated instead of blindly
repeating installation: the device package reports `0.3.0-receiver-synthetic`
and `sha256sum` of its installed base.apk exactly matches the final artifact
SHA256 above. The update is therefore confirmed by installed bytes, despite the
failed host acknowledgment. No second install was attempted. Explicit
`am start -n org.desktop2fa.desktop.watch/.presentation.MainActivity` succeeded.
This confirms package installation/start request, not visual UI or vault health.
ADB endpoint was discovered through the one paired TLS-connect service; no
pairing code, account secret, otpauth URI or TOTP code was captured.

The separate Desktop Transfer Lab executable exists in its documented per-user
installation folder. No Desktop files, configuration, firewall rules or running
application state were changed by this preparation. Attempted Windows interface
enumeration was denied by the sandbox; select the interface using Lab itself.
Final `git diff --check` and whitespace review cover only the new report/index
documentation. Product sources remain at the recorded commit, with local report
and index changes uncommitted.

Before a paired trial, use the separate Desktop2FA Transfer Lab shortcut and
shared private Wi-Fi. Select one synthetic account, select the LAN IPv4 adapter,
preview and start its transfer. Use the Desktop endpoint shown in Lab; the ADB
port is unrelated to the transfer port.

On Watch manually unlock the synthetic vault. It must be writable v2. If still
v1, the separate Enable Watch v2 screen explains older-reader incompatibility,
the encrypted v1 safety copy and recovery limitations; owner must explicitly
approve activation. Do not reset storage. Open Receive from Desktop, enter the
Desktop IPv4/port and tap Connect. Grant LAN permission if requested, then tap
Connect again (unlock/reopen if lifecycle locked the app). No discovery or
automatic connection is used. Enter the displayed pairing code directly in Lab;
do not copy it into reports, chat or logs. Review the single account on Watch and
approve locally. Confirm the verified save result, then lock/reopen/unlock and
check persistence locally without capturing codes.

| Physical scenario | Status |
| --- | --- |
| One account, consent and durable save | NOT RUN |
| Decline without save | NOT RUN |
| 50 accounts and preserved parameters | NOT RUN |
| Connection loss, status before retry | NOT RUN |
| Lock, screen-off, ambient, process recreation | NOT RUN |

An unknown result is not proof of no save. Check status through the existing
session mechanism before retrying; do not start a new session to resolve it.
No real-secret, final T0–T12, radio/OEM or security-audit acceptance is claimed.

## Owner-authorized synthetic vault reset

After preparation, the owner confirmed that the old vault contained only agent
test data, its password was unknown to them, and explicitly authorized deleting
it and starting from scratch. ADB again identified the single SM-L705F device.
`adb -s <verified-device> shell pm clear org.desktop2fa.desktop.watch` returned
Success. This deletes the old vault, private migration copies and preferences;
the APK remains installed. MainActivity start then succeeded. Earlier no-reset
statements above describe the installation stage before this separate consent.
The owner must now create a vault with their own password entered locally on
the Watch, then explicitly activate Watch v2 for synthetic reception. No password
was read, generated, entered remotely or logged by the agent. LAN permission
must be checked again after the reset. New-vault creation and paired transfer
remain NOT RUN until the owner performs and confirms them.
