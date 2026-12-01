# One explicitly requested Wi-Fi network

`TransferWifiLease` owns one platform registration and publishes only bounded
non-secret lifecycle state and an opaque socket binder. Acquire the existing
receive reservation before starting it. `start(deadline)` runs on a registration
worker; only `requestStop` and state observation are nonblocking control paths.
The controller joins registration/bind workers before physical close and root
lease acknowledgment. There is no vault/password/code/native dependency.

The trusted `TransferWifiPort` must provide only validated Wi-Fi bindings. The
Android implementation requests Wi-Fi and NOT_VPN, rejects cellular/Bluetooth/
VPN transport indicators even in a mixed capability set, without requiring Internet
validation. Capabilities are taken from the ordered callback arguments rather
than synchronous queries in `onAvailable`, following the
[Android callback contract](https://developer.android.com/reference/android/net/ConnectivityManager.NetworkCallback).
No SSID/location information or process-wide network binding is requested.

The binder applies [Network.bindSocket](https://developer.android.com/reference/android/net/Network#bindSocket(java.net.Socket))
to an unconnected caller-owned socket. The safe wrapper rejects connected/closed
sockets, stale binders, cancellation/loss during binding and platform exceptions.
It never retries on another network or the default route. A platform replacement
ends the lease: requestNetwork callbacks start tracking the replacement and no
longer reliably monitor the previous network. Repeated availability of the same
binding is harmless; a different binding cannot replace it silently.

Acquisition has an absolute controller cutoff and Android's five-second timed
request. Partial progress cannot renew the cutoff. After successful acquisition,
that cutoff is not a new session deadline: the root owner/native layer retains
the original START, code, inactivity and credential budgets. Loss, blocking,
denial, timeout and binding failure are fixed terminal states. No automatic
Wi-Fi re-acquisition or phone/LTE/VPN fallback occurs in this class.

Logical stop invalidates capabilities immediately but does not close existing
sockets. The controller stops and joins their workers, then calls worker-only
`close`. A registration still being established or a failed unregister cannot
claim successful cleanup. The handle is retained and close can be retried; root
ownership must stay held. Late callbacks cannot restore readiness. Android's
documented [automatic timeout release](https://developer.android.com/reference/android/net/ConnectivityManager#requestNetwork(android.net.NetworkRequest,android.net.ConnectivityManager.NetworkCallback,int))
is recognized; unknown close failures are not guessed successful.

No app entry point invokes these classes yet and ordinary app permissions remain
unchanged/offline. The controller must implement explicit consent and permission
flow before invoking them. Android 37 LAN permission/system-picker behavior,
network-scoped discovery, physical binding/loss and paired transfer remain
separate integration/acceptance work. See [checks](../testing/transfer-wifi-lease-2026-11-30.md).

Later evidence: the explicitly enabled [receiverDebug carrier](receiver-debug.md)
passed one physical Wi-Fi request/socket-binding/unregister smoke on API 36.
This does not cover loss/revocation, LAN peer connection or Android 37 consent;
see the [separate execution report](../testing/receiver-debug-2026-11-30.md).
