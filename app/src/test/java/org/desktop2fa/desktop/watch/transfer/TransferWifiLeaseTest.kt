package org.desktop2fa.desktop.watch.transfer

import org.junit.Assert.*
import org.junit.Test
import java.net.Socket

class TransferWifiLeaseTest {
    private class Binding : TransferWifiBinding {
        var calls = 0
        var action: () -> Unit = {}
        override fun bind(socket: Socket) { assertFalse(socket.isConnected); calls++; action() }
    }
    private class Port : TransferWifiPort {
        lateinit var events: TransferWifiPort.Events
        var requests = 0
        var closes = 0
        var closeResult = true
        var closeThrows = false
        var requestAction: () -> Unit = {}
        override fun request(events: TransferWifiPort.Events): TransferWifiRegistration {
            this.events = events; requests++; requestAction()
            return object : TransferWifiRegistration {
                override fun close(): Boolean {
                    closes++
                    if (closeThrows) throw IllegalStateException("Synthetic provider detail")
                    return closeResult
                }
            }
        }
    }
    private class Fixture {
        var time = 0L
        val port = Port()
        val lease = TransferWifiLease(port) { time }
        fun start() { lease.start(5_000) }
        fun ready(binding: Binding = Binding()): Pair<Binding, TransferWifiBinding> {
            start(); port.events.available(binding)
            return binding to (lease.state.value as TransferWifiLease.State.Ready).binding
        }
    }
    private fun failure(block: () -> Unit) {
        try { block(); fail("Invalid synthetic Wi-Fi operation accepted") }
        catch (e: TransferWifiFailure) { assertEquals("Transfer Wi-Fi operation failed", e.message); assertNull(e.cause) }
    }
    @Test fun exactlyOneExplicitRequestPublishesABoundedOpaqueBindingAndClosesOnce() {
        val f = Fixture(); val (raw, safe) = f.ready()
        Socket().use { safe.bind(it) }; assertEquals(1, raw.calls)
        f.port.events.available(raw)
        assertEquals("Ready(redacted)", f.lease.state.value.toString())
        assertEquals("TransferWifiBinding(redacted)", safe.toString())
        failure { f.start() }; failure { f.lease.start(0) }; assertEquals(1, f.port.requests)
        assertTrue(f.lease.state.value is TransferWifiLease.State.Ready)
        assertTrue(f.lease.close()); assertTrue(f.lease.close()); assertEquals(1, f.port.closes)
        Socket().use { failure { safe.bind(it) } }; assertEquals(1, raw.calls)
    }
    @Test fun cancellationBeforeStartNeverRequestsANetwork() {
        val f = Fixture(); f.lease.requestStop(); failure { f.start() }
        assertEquals(0, f.port.requests); assertTrue(f.lease.close())
    }
    @Test fun lossCannotSelectAnotherNetworkOrReuseTheOldBinding() {
        val f = Fixture(); val (raw, safe) = f.ready()
        f.port.events.lost(Binding()); assertTrue(f.lease.state.value is TransferWifiLease.State.Ready)
        f.port.events.lost(raw)
        assertEquals(TransferWifiLease.Reason.LOST, (f.lease.state.value as TransferWifiLease.State.Failed).reason)
        val other = Binding(); f.port.events.available(other)
        Socket().use { failure { safe.bind(it) } }; assertEquals(0, other.calls)
        assertTrue(f.lease.close())
    }
    @Test fun aNewBestNetworkEndsTheLeaseInsteadOfLeavingAnUnmonitoredOldBinding() {
        val f = Fixture(); val (raw, safe) = f.ready(); val other = Binding()
        f.port.events.available(other)
        assertEquals(TransferWifiLease.Reason.LOST, (f.lease.state.value as TransferWifiLease.State.Failed).reason)
        Socket().use { failure { safe.bind(it) } }; assertEquals(0, raw.calls); assertEquals(0, other.calls)
        f.lease.close()
    }
    @Test fun lateOrMissingAvailabilityCannotRenewTheFixedAcquisitionDeadline() {
        val f = Fixture(); f.start(); f.time = 5_000; f.port.events.available(Binding())
        assertEquals(TransferWifiLease.Reason.EXPIRED, (f.lease.state.value as TransferWifiLease.State.Failed).reason)
        f.lease.close()
        val g = Fixture(); g.start(); g.time = 5_000; g.lease.tick()
        assertEquals(TransferWifiLease.Reason.EXPIRED, (g.lease.state.value as TransferWifiLease.State.Failed).reason)
        g.lease.close()
    }
    @Test fun aSelectedNetworkOutlivesItsAcquisitionWindowWithoutChangingTheSessionClock() {
        val f = Fixture(); val (raw, safe) = f.ready(); f.time = 50_000; f.lease.tick()
        Socket().use { safe.bind(it) }; assertEquals(1, raw.calls)
        f.lease.close()
    }
    @Test fun permissionAndProviderFailuresAreFixedStatesWithoutProviderInput() {
        val f = Fixture(); f.port.requestAction = { throw SecurityException("Synthetic permission detail") }; f.start()
        assertEquals(TransferWifiLease.Reason.DENIED, (f.lease.state.value as TransferWifiLease.State.Failed).reason)
        assertTrue(f.lease.close())
        val g = Fixture(); g.port.requestAction = { throw IllegalStateException("Synthetic platform detail") }; g.start()
        assertEquals(TransferWifiLease.Reason.PLATFORM, (g.lease.state.value as TransferWifiLease.State.Failed).reason)
        assertTrue(g.lease.close())
    }
    @Test fun cancellationDuringRegistrationRetainsTheLateHandleForWorkerCleanup() {
        val f = Fixture(); var during = true
        f.port.requestAction = {
            f.port.events.available(Binding())
            during = f.lease.close()
            f.port.events.available(Binding())
        }
        f.start(); assertFalse(during); assertTrue(f.lease.cleanupFailed)
        assertSame(TransferWifiLease.State.Closed, f.lease.state.value)
        assertTrue(f.lease.close()); assertEquals(1, f.port.closes); assertFalse(f.lease.cleanupFailed)
    }
    @Test fun cleanupFailureRetainsItsRegistrationAndCanBeRetriedWithoutReopening() {
        val f = Fixture(); f.ready(); f.port.closeResult = false
        assertFalse(f.lease.close()); assertTrue(f.lease.cleanupFailed)
        f.port.events.available(Binding()); assertSame(TransferWifiLease.State.Closed, f.lease.state.value)
        f.port.closeResult = true; assertTrue(f.lease.close()); assertEquals(2, f.port.closes)
        assertFalse(f.lease.cleanupFailed)
    }
    @Test fun aThrowingCleanupIsAlsoObservableAndRetryable() {
        val f = Fixture(); f.ready(); f.port.closeThrows = true
        assertFalse(f.lease.close()); assertTrue(f.lease.cleanupFailed)
        f.port.closeThrows = false; assertTrue(f.lease.close())
    }
    @Test fun lossDuringBindingRejectsItsCompletionAndNeverFallsBack() {
        val f = Fixture(); val (raw, safe) = f.ready()
        raw.action = { f.port.events.lost(raw) }
        Socket().use { failure { safe.bind(it) } }; assertEquals(1, raw.calls)
        f.lease.close()
    }
    @Test fun bindingFailureInvalidatesTheOnlyNetworkAndDoesNotTryAnother() {
        val f = Fixture(); val (raw, safe) = f.ready()
        raw.action = { throw IllegalArgumentException("Synthetic binder detail") }
        Socket().use { failure { safe.bind(it) } }
        assertEquals(TransferWifiLease.Reason.BIND_FAILED, (f.lease.state.value as TransferWifiLease.State.Failed).reason)
        Socket().use { failure { safe.bind(it) } }; assertEquals(1, raw.calls)
        f.lease.close()
    }
    @Test fun blockedOrUnavailableCallbacksAreTerminalAndCannotRestoreReadiness() {
        for (reason in listOf(TransferWifiLease.Reason.BLOCKED, TransferWifiLease.Reason.UNAVAILABLE)) {
            val f = Fixture(); f.start(); f.port.events.failed(reason); f.port.events.available(Binding())
            assertEquals(reason, (f.lease.state.value as TransferWifiLease.State.Failed).reason)
            assertTrue(f.lease.close())
        }
    }
    @Test fun stopAndSuccessfulCleanupPreserveTheOriginalTerminalFailureWithoutRestoringBinding() {
        val f = Fixture(); val (raw, safe) = f.ready()
        f.port.events.lost(raw)
        f.lease.requestStop(); assertTrue(f.lease.close())
        f.port.events.available(Binding())
        assertEquals(TransferWifiLease.Reason.LOST, (f.lease.state.value as TransferWifiLease.State.Failed).reason)
        Socket().use { failure { safe.bind(it) } }
        assertEquals(0, raw.calls); assertEquals(1, f.port.closes)
    }
}
