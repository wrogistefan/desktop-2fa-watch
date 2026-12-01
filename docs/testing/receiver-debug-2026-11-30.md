# receiverDebug packaging — 2026-11-30

Scope: explicit synthetic network test carrier in the existing Watch application.
Desktop code, storage format, KDF and production receiver entry points are unchanged.

## Checks

- `python -m unittest discover -s native/poc -p 'test_verify_*.py' -v`:
  SDK CMake must be present on PATH for the source-pin regression. The initial
  invocation lacked that executable; rerun with SDK CMake passed all seven
  pre-existing tests. Final run including two permission-boundary regressions:
  **9 tests passed**.
- First `:app:assembleReceiverDebug` exposed an application-label manifest merge
  conflict. The receiver manifest now explicitly overrides only that label.
- `:app:assembleReceiverDebug :app:assembleReceiverDebugAndroidTest` with both
  explicit flags and pinned BoringSSL: **passed**, all three native ABIs.
- `python native/poc/verify_android_poc.py app/build/outputs/apk/receiverDebug/app-receiverDebug.apk --watch-app --receiver-debug`:
  **passed**, identity, permissions, visible marker, notices and private export
  guards including absence of test-key API.
- Physical SM-L705F, API 36, `TransferWifiBindingDeviceTest` with
  `d2faWifiBinding=synthetic`: **1/1 passed, 0.21 seconds**. Explicit Wi-Fi request,
  binding of an unconnected socket and successful registration cleanup.
- Ordinary debug APK rebuilt without both flags; `--watch-app --without-native
  --offline` guard **passed**. Generated release manifests contain none of the
  four network permissions; no release APK was built in this check.
- Ordinary app and test APK restored with `adb install -r`, both **Success**;
  own app/test packages force-stopped. No uninstall or data clearing.
- `gradlew.bat help -Pd2faTransferReceiver=true -Pd2faTransferNative=false
  --stacktrace`: **expected rejection**, specifically requiring the native flag.
- After the first session ended without a final JVM result, rerun on December 1:
  `gradlew.bat :app:testDebugUnitTest :app:assembleDebug --stacktrace` **passed**,
  **562 cases, zero failures/errors, two optional external-interop skips**.
  This run covers the receiver packaging baseline, before the later pairing-screen
  helper was compiled; its additional checks are reported separately.

## Limits

The physical smoke only binds an unconnected socket and unregisters its Wi-Fi
request. It sends no payload, creates no peer session and accesses no vault.
It cannot establish end-to-end transfer correctness or Android 37 LAN permission
behavior on the API 36 test Watch. No receiver UI is enabled by this packaging.
