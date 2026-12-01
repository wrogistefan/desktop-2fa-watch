# Explicit Wi-Fi lease checks — 2026-11-30

Base `26ae737`, local `feature/watch-wifi-lease` in the existing isolated worktree.
Adds a platform-neutral request/binding owner and the Android ConnectivityManager
adapter, neither connected to an app receiver entry point. No Desktop, storage,
KDF, native source, wire format or manifest/permission change.

Threat boundaries: no default-network fallback or automatic network replacement,
stale binding after cancellation/loss, callback resurrection after cleanup,
provider-input diagnostics or false release while registration/cleanup remains
unfinished. Unknown unregister failure retains ownership. These boundaries do
not authenticate Desktop or replace native TLS, root UI/consent guards, socket
worker closure or receive-slot acknowledgment.

Executed checks:

- Initial focused `TransferWifiLeaseTest` and ordinary app build passed.
- Full `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
  :app:assembleDebugAndroidTest --max-workers=2 --stacktrace` passed: 562 cases,
  no failures/errors, two optional Desktop-vault bridge skips. Both APKs built
  and ordinary offline/no-native packaging guard passed. This run preceded the
  final handling of platform best-network replacement.
- Final focused run repeated `TransferWifiLeaseTest` and both APK builds after
  replacement handling and the strict cellular/Bluetooth/VPN exclusion:
  13 cases passed with no failures/errors/skips; compilation and ordinary
  offline/no-native packaging guard passed. The Android capability-filter
  branches are compiled here, not exercised by a real framework callback.
- Thirteen scripted-port cases cover one request, duplicate availability,
  selected-network loss/replacement, fixed acquisition deadline, binding after
  acquisition, denial/provider errors, stop before/during registration, retained
  cleanup failures/retry, stale binders, loss during bind, binding failure and
  blocked/unavailable terminal callbacks. They open only unconnected host sockets
  and do not invoke Android networking or transmit data.

Android APIs were checked against primary
[ConnectivityManager](https://developer.android.com/reference/android/net/ConnectivityManager),
[NetworkCallback](https://developer.android.com/reference/android/net/ConnectivityManager.NetworkCallback)
and [Network](https://developer.android.com/reference/android/net/Network) documentation.
In particular a new best network stops callback tracking of the old network;
the final implementation ends the lease instead of leaving an unmonitored old
binder or silently switching. No location-bearing callback flags are requested.

Actual Network.bindSocket/radio/phone-off/permission tests, Android 37 picker/LAN
behavior and paired Desktop remain NOT RUN. App/test compilation is not evidence
of those platform behaviors; no complete receiver or real-secret acceptance is
claimed. Existing physical JNI, fake Main-dispatcher reservation and real
encrypted-v2 preparation samples remain separate reports.

## Merge-review follow-up

Logical Stop now preserves the first terminal failure reason, while still
rejecting bindings and permitting explicit physical cleanup. The caller retains
socket ownership if platform binding finishes concurrently with Stop: the
post-bind check throws, and startup closes that socket before connect/write.
No fallback network or implicit rebinding is introduced.

After this fix, `.\gradlew.bat :app:testDebugUnitTest --tests
'*TransferWifiLeaseTest' --tests '*TransferStartupSocketTest' --stacktrace`
passed **23 tests, zero failures, errors or skips** (14 lease and nine startup
cases). These are synthetic JVM/loopback checks, not a rerun of device evidence.
