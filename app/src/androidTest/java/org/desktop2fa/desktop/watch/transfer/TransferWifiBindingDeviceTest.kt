package org.desktop2fa.desktop.watch.transfer

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Build
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.net.Socket

/** Explicit receiver-only platform smoke. No connection, payload, vault or process-wide route. */
class TransferWifiBindingDeviceTest {
    @Test fun bindsAnUnconnectedSocketAndReleasesRequest() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        assumeTrue(InstrumentationRegistry.getArguments().getString("d2faWifiBinding") == "synthetic")
        val context = instrumentation.targetContext
        assumeTrue(context.packageManager.checkPermission(Manifest.permission.CHANGE_NETWORK_STATE,
            context.packageName) == PackageManager.PERMISSION_GRANTED)
        // Permission grant belongs to explicit receiver UI/test setup, never silently to this test.
        if (Build.VERSION.SDK_INT >= 37) assumeTrue(context.checkSelfPermission(
            "android.permission.ACCESS_LOCAL_NETWORK") == PackageManager.PERMISSION_GRANTED)
        val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val lease = TransferWifiLease(AndroidTransferWifiPort(connectivity), SystemClock::elapsedRealtime)
        try {
            lease.start(SystemClock.elapsedRealtime() + 5_000)
            val state = withTimeout(7_000) {
                lease.state.first { it is TransferWifiLease.State.Ready || it is TransferWifiLease.State.Failed }
            }
            assertTrue("Explicit Wi-Fi acquisition failed", state is TransferWifiLease.State.Ready)
            Socket().use { socket ->
                (state as TransferWifiLease.State.Ready).binding.bind(socket)
                assertTrue("Binding must not connect the socket", !socket.isConnected)
            }
        } finally {
            assertTrue("Wi-Fi request cleanup failed", lease.close())
        }
    }
}
