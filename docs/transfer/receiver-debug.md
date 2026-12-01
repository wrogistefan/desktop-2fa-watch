# Synthetic receiverDebug packaging

Owner decision: use the same Watch application ID and debug signing key for an
explicit synthetic network test variant. Install with `adb install -r`; never
uninstall, clear data or read a user vault for these checks.

```powershell
.\gradlew.bat :app:assembleReceiverDebug :app:assembleReceiverDebugAndroidTest `
  -Pd2faTransferReceiver=true -Pd2faTransferNative=true `
  -Pd2faBoringSSLSource=<clean pinned checkout> --stacktrace
```

The receiver build type exists only with the explicit receiver flag. It requires
the optional native implementation, whose CMake verification enforces the pinned
source and disables test-key exports. It inherits debug signing, shares the
non-exported synthetic debug fixture hosts and uses a visible SYNTHETIC label
and version suffix. Only its manifest adds INTERNET, ACCESS_NETWORK_STATE,
CHANGE_NETWORK_STATE and ACCESS_LOCAL_NETWORK. Existing backup exclusions,
vault format and manual unlock policy still apply.

This is packaging and a platform smoke test, not a complete receiver UI. It does
not start discovery, TCP or reception on launch. Android 37 runtime LAN consent
still needs explicit handling before a future controller starts network work.
Real-secret reception and release remain gated by final acceptance.

Verify this APK with `native/poc/verify_android_poc.py --watch-app --receiver-debug`.
Rebuild ordinary debug without either flag and use `--watch-app --without-native
--offline` to verify the existing boundary. The receiver flags are not needed by
ordinary debug/release builds.

The opt-in `TransferWifiBindingDeviceTest` uses `-e d2faWifiBinding synthetic`.
It requests explicit Wi-Fi, binds an unconnected socket, closes it and unregisters
the request. It never connects, sends data or opens storage. A pass does not prove
LAN connectivity, Android 37 permission behavior, peer authentication, revocation
handling or full transfer correctness.
