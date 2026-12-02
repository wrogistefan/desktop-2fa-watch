package org.desktop2fa.desktop.watch.presentation

import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import org.desktop2fa.desktop.watch.model.VaultData
import org.desktop2fa.desktop.watch.transfer.*
import org.desktop2fa.desktop.watch.vault.Vault
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.ServerSocketChannel
import java.nio.channels.SocketChannel
import java.util.ArrayDeque
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class VaultReceiveControllerTest {
    private class Api : TransferNativeApi {
        val creates = AtomicInteger()
        var createGate: CountDownLatch? = null
        val incoming = ArrayDeque<ByteArray>()
        val outgoing = ArrayDeque<ByteArray>()
        override fun create(sid: ByteArray, wid: ByteArray, code: ByteArray): Long {
            creates.incrementAndGet()
            check(createGate?.await(10, TimeUnit.SECONDS) != false)
            return 1
        }
        override fun message(handle: Long) = ByteArray(32)
        override fun finish(handle: Long, point: ByteArray) = 1
        override fun tlsStart(handle: Long) = 1
        override fun tlsStep(handle: Long) = 1
        override fun feed(handle: Long, data: ByteArray): Int { incoming.add(data.copyOf()); return data.size }
        override fun drain(handle: Long, capacity: Int) = outgoing.poll() ?: ByteArray(0)
        override fun write(handle: Long, data: ByteArray): Int { outgoing.add(data.copyOf()); return data.size }
        override fun read(handle: Long, capacity: Int) = incoming.poll() ?: ByteArray(0)
        override fun disconnect(handle: Long) = 1
        override fun close(handle: Long) { incoming.clear(); outgoing.clear() }
    }
    private class Fixture : AutoCloseable {
        val ui = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        val io = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        val screenJob = SupervisorJob(); val processJob = SupervisorJob()
        val scope = CoroutineScope(screenJob + ui)
        val cleanup = TransferCleanupOwner(CoroutineScope(processJob + ui), io)
        val api = Api()
        val factoryCalls = AtomicInteger()
        val origin = System.nanoTime()
        val clockAdvance = AtomicLong()
        fun now() = (System.nanoTime() - origin) / 1_000_000 + clockAdvance.get()
        val pairing = TransferPairingScreen(::now)
        val registrationCloses = AtomicInteger()
        val wifiRequests = AtomicInteger()
        var rejectNetworkGate = false
        var expectedGateThread: Thread? = null
        var failUnregister = false
        val wifi = object : TransferWifiPort {
            override fun request(events: TransferWifiPort.Events): TransferWifiRegistration {
                wifiRequests.incrementAndGet()
                events.available(object : TransferWifiBinding { override fun bind(socket: java.net.Socket) {} })
                return object : TransferWifiRegistration {
                    override fun close(): Boolean { registrationCloses.incrementAndGet(); return !failUnregister }
                }
            }
        }
        val session = VaultSession(scope, object : VaultSessionStorage(File("synthetic-controller-unused"), { true }) {
            override fun unlock(password: String) = Vault(VaultData(2))
        }, io)
        val server = ServerSocketChannel.open().apply {
            bind(InetSocketAddress(InetAddress.getLoopbackAddress(), 0)); configureBlocking(false)
        }
        var peer: SocketChannel? = null
        var controller: VaultReceiveController? = null
        val sid = "1".repeat(32)
        fun <T> ui(action: () -> T): T = runBlocking { withContext(ui) { action() } }
        init {
            ui { session.passwordInput = "Synthetic-Controller-42!"; session.unlock() }
            waitFor { ui { !session.operationPending } }
        }
        fun waitFor(condition: () -> Boolean) = runBlocking {
            withTimeout(5_000) { while (!condition()) delay(1) }
        }
        @Volatile var allowCode = true
        var afterProvider: (() -> Unit)? = null
        fun launch(receiveScope: CoroutineScope = scope, expectConnection: Boolean = true) {
            val endpoint = TransferSocketEndpoint.parse("127.0.0.1", (server.localAddress as InetSocketAddress).port)
            controller = ui { VaultReceiveController.open(session, receiveScope, endpoint, sid, ::now,
                { session.activeVault != null }, { action ->
                    expectedGateThread?.let { check(Thread.currentThread() === it) { "Synthetic UI gate thread" } }
                    if (rejectNetworkGate || session.activeVault == null) false else { action(); true }
                },
                { factoryCalls.incrementAndGet(); afterProvider?.invoke(); api }, wifi, pairing, cleanup, ui, io,
                canDisplayCode = { allowCode }) }
            assertNotNull(controller)
            if (expectConnection) waitFor { server.accept()?.also { peer = it.apply { configureBlocking(false) } } != null }
        }
        private fun exact(buffer: ByteBuffer, reading: Boolean) {
            val socket = requireNotNull(peer)
            val deadline = now() + 5_000
            while (buffer.hasRemaining()) {
                check(now() < deadline) { "Synthetic peer deadline" }
                val count = if (reading) socket.read(buffer) else socket.write(buffer)
                check(count >= 0) { "Synthetic peer EOF" }
                if (count == 0) Thread.sleep(1)
            }
        }
        fun receive(): JsonObject {
            val header = ByteBuffer.allocate(4); exact(header, true); header.flip()
            val length = header.int; check(length in 1..262144)
            val body = ByteBuffer.allocate(length); exact(body, true)
            return try { Json.parseToJsonElement(body.array().decodeToString()).jsonObject }
                finally { body.array().fill(0) }
        }
        fun send(payload: String) {
            val bytes = payload.toByteArray()
            val packet = ByteBuffer.allocate(4 + bytes.size).putInt(bytes.size).put(bytes)
            packet.flip(); exact(packet, false)
        }
        fun challenge(sessionId: String = sid): String {
            val start = receive(); assertEquals("START", start["type"]!!.jsonPrimitive.content)
            val wid = start["wid"]!!.jsonPrimitive.content
            send("""{"v":1,"type":"CHALLENGE","profile":"${TransferPreflight.PROFILE}","sid":"$sessionId","wid":"$wid"}""")
            return wid
        }
        fun authenticate(): String {
            val wid = challenge()
            assertEquals("PAKE_A", receive()["type"]!!.jsonPrimitive.content)
            val point = Base64.getEncoder().encodeToString(ByteArray(32))
            send("""{"v":1,"type":"PAKE_B","sid":"$sid","wid":"$wid","message":"$point"}""")
            assertEquals("HELLO", receive()["type"]!!.jsonPrimitive.content)
            send("""{"v":1,"type":"READY","session_id":"$sid","max_accounts":50,"max_frame":262144}""")
            waitFor { ui { controller!!.owner!!.phase == TransferProtocol.Phase.IDLE } }
            return wid
        }
        fun reconnect(wid: String) {
            peer!!.close()
            waitFor { server.accept()?.also { peer = it.apply { configureBlocking(false) } } != null }
            val resume = receive(); assertEquals("RESUME", resume["type"]!!.jsonPrimitive.content)
            assertEquals(wid, resume["wid"]!!.jsonPrimitive.content)
            send("""{"v":1,"type":"RESUME_OK","profile":"${TransferPreflight.PROFILE}","sid":"$sid","wid":"$wid"}""")
        }
        fun join() = runBlocking { withTimeout(5_000) { requireNotNull(controller).task.join() } }
        override fun close() {
            api.createGate?.countDown()
            ui { controller?.stop(); pairing.close() }; controller?.let { join() }
            peer?.close(); server.close()
            // Fixture-owned synthetic failures can be retried before destroying the test process scope.
            failUnregister = false
            ui { cleanup.pendingTicket()?.let { cleanup.retry(it) } }
            waitFor { cleanup.status.value == TransferCleanupOwner.Status.IDLE }
            ui { session.dispose() }
            runBlocking { screenJob.cancelAndJoin(); processJob.cancelAndJoin() }
            ui.close(); io.close()
        }
    }

    @Test fun startupPairsAndOnlyThenRoutesAuthenticatedProtocolWhileHidingCode() = Fixture().use { f ->
        f.launch(); val wid = f.challenge()
        assertEquals("PAKE_A", f.receive()["type"]!!.jsonPrimitive.content)
        f.ui { assertEquals(9, f.controller!!.pairingCode!!.size); assertEquals(1, f.pairing.usedAttempts) }
        val point = Base64.getEncoder().encodeToString(ByteArray(32))
        f.send("""{"v":1,"type":"PAKE_B","sid":"${f.sid}","wid":"$wid","message":"$point"}""")
        assertEquals("HELLO", f.receive()["type"]!!.jsonPrimitive.content)
        f.ui { assertNull(f.controller!!.pairingCode) }
        f.send("""{"v":1,"type":"PING"}""") // READY is mandatory; exercise terminal flush and cleanup.
        assertEquals("ERROR", f.receive()["type"]!!.jsonPrimitive.content)
        f.join()
        f.ui { assertEquals(VaultReceiveController.Phase.CLOSED, f.controller!!.phase) }
        assertEquals(1, f.api.creates.get()); assertEquals(1, f.registrationCloses.get())
    }
    @Test fun wrongChallengeContextNeverGeneratesCodeOrCallsNative() = Fixture().use { f ->
        f.launch(); f.challenge("2".repeat(32)); f.join()
        f.ui { assertNull(f.controller!!.pairingCode); assertEquals(0, f.pairing.usedAttempts) }
        assertEquals(0, f.api.creates.get()); assertEquals(0, f.factoryCalls.get())
        assertEquals(1, f.registrationCloses.get())
    }
    @Test fun focusLostBeforeProviderInitializationCannotLoadNativeOrIssueCode() = Fixture().use { f ->
        f.allowCode = false
        f.launch(); f.challenge(); f.join()
        f.ui { assertNull(f.controller!!.pairingCode); assertEquals(0, f.pairing.usedAttempts) }
        assertEquals(0, f.factoryCalls.get()); assertEquals(0, f.api.creates.get())
        assertEquals(1, f.registrationCloses.get())
    }
    @Test fun focusLostDuringProviderInitializationCannotIssueOrPublishACode() = Fixture().use { f ->
        f.afterProvider = { f.allowCode = false }
        f.launch(); f.challenge(); f.join()
        f.ui { assertNull(f.controller!!.pairingCode); assertEquals(0, f.pairing.usedAttempts) }
        assertEquals(1, f.factoryCalls.get()); assertEquals(0, f.api.creates.get())
        assertEquals(1, f.registrationCloses.get())
    }
    @Test fun rejectedEmptySessionGateStopsBeforeWifiSocketCodeOrNativeWork() = Fixture().use { f ->
        f.rejectNetworkGate = true
        f.launch(expectConnection = false); f.join()
        assertEquals(0, f.wifiRequests.get()); assertEquals(0, f.factoryCalls.get())
        assertEquals(0, f.api.creates.get()); assertNull(f.server.accept())
        f.ui { assertNull(f.controller!!.pairingCode); assertEquals(0, f.pairing.usedAttempts) }
    }
    @Test fun receiveScopeWorkerDispatcherCannotMoveSessionGuardsOffUiAndRepeatedStopClosesOnce() = Fixture().use { f ->
        f.expectedGateThread = f.ui { Thread.currentThread() }
        f.launch(receiveScope = CoroutineScope(f.screenJob + f.io)); f.authenticate()
        f.ui { f.controller!!.stop(); f.controller!!.stop() }; f.join()
        assertEquals(1, f.registrationCloses.get())
        f.ui { assertNull(f.controller!!.pairingCode); assertEquals(VaultReceiveController.Phase.CLOSED, f.controller!!.phase) }
    }
    @Test fun codeExpiresOnUiWhileNativeWorkerIsBlockedWithoutReleasingOwnershipEarly() = Fixture().use { f ->
        f.api.createGate = CountDownLatch(1)
        f.launch(); f.challenge()
        f.waitFor { f.api.creates.get() == 1 }
        val display = f.ui { requireNotNull(f.controller!!.pairingCode) }
        f.clockAdvance.addAndGet(180_001)
        f.waitFor { f.ui { f.controller!!.pairingCode == null } }
        assertTrue(display.all { it == '\u0000' })
        f.ui { assertNull(VaultTransferOwner.reserve(f.session, f.scope) { true }) }
        assertFalse(f.controller!!.task.isCompleted)
        f.api.createGate!!.countDown(); f.join()
        assertEquals(1, f.registrationCloses.get())
    }
    @Test fun authenticatedSessionSurvivesFormerPairingCodeDeadline() = Fixture().use { f ->
        f.launch(); f.authenticate()
        // Keep the authenticated channel alive while crossing the former code deadline.
        // A single three-minute jump also expires the independent inbound-idle budget.
        repeat(19) {
            f.clockAdvance.addAndGet(10_000)
            f.send("""{"v":1,"type":"PING"}""")
            assertEquals("PONG", f.receive()["type"]!!.jsonPrimitive.content)
        }
        runBlocking { delay(1_100) }
        f.ui {
            assertNull(f.controller!!.pairingCode)
            assertEquals(TransferProtocol.Phase.IDLE, f.controller!!.owner!!.phase)
        }
        assertFalse(f.controller!!.task.isCompleted)
    }
    @Test fun lockWhileWaitingForCodeSubmissionWakesSocketAndCannotReopenSession() = Fixture().use { f ->
        f.launch(); f.challenge(); assertEquals("PAKE_A", f.receive()["type"]!!.jsonPrimitive.content)
        val display = f.ui { f.controller!!.pairingCode!! }
        f.ui { f.session.lock() }; f.join()
        assertTrue(display.all { it == '\u0000' })
        f.ui { assertNull(f.session.activeVault); assertNull(f.controller!!.pairingCode) }
        assertEquals(1, f.api.creates.get()); assertEquals(1, f.registrationCloses.get())
    }
    @Test fun canceledScreenStillJoinsAndClosesStartupBeforeTaskCompletes() = Fixture().use { f ->
        f.launch(); f.challenge(); f.receive()
        runBlocking { withTimeout(5_000) { f.controller!!.task.cancelAndJoin() } }
        assertEquals(1, f.registrationCloses.get())
        f.ui { assertNull(f.controller!!.pairingCode); assertEquals(VaultReceiveController.Phase.CLOSED, f.controller!!.phase) }
    }
    @Test fun failedWifiCloseMovesExactHandlesToProcessCleanupAndBlocksReplacement() = Fixture().use { f ->
        f.failUnregister = true
        f.launch(); f.challenge("2".repeat(32)); f.join()
        f.waitFor { f.cleanup.status.value == TransferCleanupOwner.Status.PENDING }
        f.ui { assertNull(VaultTransferOwner.reserve(f.session, f.scope) { true }) }
        f.failUnregister = false
        f.ui { assertTrue(f.cleanup.retry(requireNotNull(f.cleanup.pendingTicket()))) }
        f.waitFor { f.cleanup.status.value == TransferCleanupOwner.Status.IDLE }
        f.ui {
            val replacement = VaultTransferOwner.reserve(f.session, f.scope) { true }
            assertNotNull(replacement); replacement!!.transportClosed()
        }
        assertEquals(0, f.api.creates.get())
    }
    @Test fun authenticatedDisconnectUsesFreshTlsWithoutAnotherCodeOrPake() = Fixture().use { f ->
        f.launch(); val wid = f.authenticate()
        f.reconnect(wid)
        assertEquals("HELLO", f.receive()["type"]!!.jsonPrimitive.content)
        f.ui { assertNull(f.controller!!.pairingCode); assertEquals(1, f.pairing.usedAttempts) }
        assertEquals(1, f.api.creates.get())
        assertEquals(1, f.factoryCalls.get())
        f.send("""{"v":1,"type":"PING"}""")
        assertEquals("ERROR", f.receive()["type"]!!.jsonPrimitive.content)
        f.join(); assertEquals(1, f.registrationCloses.get())
    }
    @Test fun preAuthenticationDisconnectNeverAutomaticallyStartsAnotherPake() = Fixture().use { f ->
        f.launch(); f.challenge(); f.receive(); f.peer!!.close(); f.join()
        assertEquals(1, f.api.creates.get())
        assertNull(f.server.accept())
        f.ui { assertNull(f.controller!!.pairingCode); assertEquals(1, f.pairing.usedAttempts) }
    }
    @Test fun lockDuringReconnectPauseStopsWithoutOpeningAnotherSocket() = Fixture().use { f ->
        f.launch(); f.authenticate(); f.peer!!.close()
        f.waitFor { f.ui { f.controller!!.owner!!.phase == TransferProtocol.Phase.DISCONNECTED } }
        f.ui { f.session.lock() }; f.join()
        assertNull(f.server.accept())
        assertEquals(1, f.api.creates.get()); assertEquals(1, f.registrationCloses.get())
    }
    @Test fun explicitNewAttemptUsesSameScreenBudgetAndOldStopCannotDestroyItsCode() = Fixture().use { f ->
        f.launch(); f.challenge(); assertEquals("PAKE_A", f.receive()["type"]!!.jsonPrimitive.content)
        val old = f.controller!!
        f.peer!!.close(); f.join()
        f.launch(); f.challenge(); assertEquals("PAKE_A", f.receive()["type"]!!.jsonPrimitive.content)
        f.ui {
            val replacementDisplay = f.controller!!.pairingCode!!
            old.stop()
            assertTrue(replacementDisplay.any { it != '\u0000' })
            assertEquals(2, f.pairing.usedAttempts)
        }
        f.ui { f.controller!!.stop() }; f.join()
        assertEquals(2, f.api.creates.get()); assertEquals(2, f.registrationCloses.get())
    }
}
