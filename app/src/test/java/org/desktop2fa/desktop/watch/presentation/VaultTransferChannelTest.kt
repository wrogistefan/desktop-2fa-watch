package org.desktop2fa.desktop.watch.presentation

import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import org.desktop2fa.desktop.watch.model.VaultData
import org.desktop2fa.desktop.watch.transfer.*
import org.desktop2fa.desktop.watch.vault.*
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
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Real loopback + actual protocol/session, with scripted crypto and synthetic in-memory storage. */
class VaultTransferChannelTest {
    private class Api : TransferNativeApi {
        private val incoming = ArrayDeque<ByteArray>()
        private val outgoing = ArrayDeque<ByteArray>()
        var beforeWrite: () -> Unit = {}
        var closeFailures = 0
        override fun create(sid: ByteArray, wid: ByteArray, code: ByteArray) = 1L
        override fun message(handle: Long) = ByteArray(32)
        override fun finish(handle: Long, point: ByteArray) = 1
        override fun tlsStart(handle: Long) = 1
        override fun tlsStep(handle: Long) = 1
        override fun feed(handle: Long, data: ByteArray): Int { incoming.add(data.copyOf()); return data.size }
        override fun drain(handle: Long, capacity: Int) = outgoing.poll() ?: ByteArray(0)
        override fun write(handle: Long, data: ByteArray): Int { beforeWrite(); outgoing.add(data.copyOf()); return data.size }
        override fun read(handle: Long, capacity: Int) = incoming.poll() ?: ByteArray(0)
        override fun disconnect(handle: Long) = 1
        override fun close(handle: Long) {
            if (closeFailures > 0) { closeFailures--; throw IllegalStateException("Synthetic close failure") }
            incoming.forEach { it.fill(0) }; outgoing.forEach { it.fill(0) }; incoming.clear(); outgoing.clear()
        }
    }
    private class Storage : VaultSessionStorage(File("synthetic-channel-unused"), { true }) {
        var current = Vault(VaultData(2)); var writes = 0
        override fun unlock(password: String) = current
        override fun prepareTransfer(offer: TransferOffer, password: String) = TransferPlanner.prepare(current.data, offer)
        override fun commitTransfer(candidate: TransferAdditionCandidate, password: String, approval: TransferSaveGate): TransferCommitResult =
            commitApprovedTransfer(candidate, File("synthetic-channel-unused"), password, approval, object : TransferCommitIO() {
                override fun load(file: File, password: String) = current
                override fun inspect(file: File) = VaultPresence.PRESENT
                override fun mainPresent(file: File) = true
                override fun save(vault: Vault, file: File, password: String): VaultSaveOutcome {
                    current = vault; writes++; return VaultSaveOutcome.COMMITTED
                }
            })
    }
    private class Fixture : AutoCloseable {
        val ui = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        val io = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        val job = SupervisorJob(); val scope = CoroutineScope(job + ui)
        val storage = Storage(); val session = VaultSession(scope, storage, io)
        val start = System.nanoTime()
        fun now() = (System.nanoTime() - start) / 1_000_000
        val sid = "1".repeat(32); val wid = "2".repeat(32)
        val api = Api()
        val native = TransferNativeChannel(api, sid, wid, 0, 0, ::now)
        val token = native.channelToken()
        val server = ServerSocketChannel.open().apply { bind(InetSocketAddress(InetAddress.getLoopbackAddress(), 0)) }
        var socket = SocketChannel.open(server.localAddress)
        var peer = server.accept().apply { configureBlocking(false) }
        val owner: VaultTransferOwner
        var task: Deferred<VaultTransferChannel.Result>? = null
        lateinit var channel: VaultTransferChannel
        var rejectAfterAction = false
        var throwAfterAction = false
        fun <T> ui(action: () -> T): T = runBlocking { withContext(ui) { action() } }
        init {
            ui { session.passwordInput = "Synthetic-Channel-42!"; session.unlock() }
            runBlocking { withTimeout(5_000) { while (ui { session.operationPending }) delay(1) } }
            owner = ui { requireNotNull(VaultTransferOwner.open(session, scope, sid, 900_000, ::now) { session.activeVault != null }) }
            native.start(token, "00001234".toByteArray())
            native.pakeB(token, """{"v":1,"type":"PAKE_B","sid":"$sid","wid":"$wid","message":"${Base64.getEncoder().encodeToString(ByteArray(32))}"}""".toByteArray(), receivedAt = now())
        }
        fun launch(cancelBeforeDispatch: Boolean = false) {
            channel = VaultTransferChannel(owner, native, native.channelToken(), ::now, { action ->
                if (session.activeVault == null) false else {
                    action()
                    if (throwAfterAction) error("Synthetic UI guard failure")
                    !rejectAfterAction
                }
            }, ui)
            task = scope.async {
                if (cancelBeforeDispatch) currentCoroutineContext().cancel()
                channel.run(socket)
            }
        }
        private fun exact(buffer: ByteBuffer, reading: Boolean) {
            val end = now() + 5_000
            while (buffer.hasRemaining() && now() < end) {
                val n = if (reading) peer.read(buffer) else peer.write(buffer)
                check(n >= 0) { "Synthetic loopback unexpectedly closed" }
                if (n == 0) Thread.sleep(1)
            }
            check(!buffer.hasRemaining()) { "Synthetic loopback deadline elapsed" }
        }
        fun send(bytes: ByteArray) {
            val packet = ByteBuffer.allocate(bytes.size + 4).putInt(bytes.size).put(bytes)
            packet.flip(); exact(packet, false)
        }
        fun receive(): JsonObject {
            val header = ByteBuffer.allocate(4); exact(header, true); header.flip()
            val length = header.int; check(length in 1..262144)
            val body = ByteBuffer.allocate(length); exact(body, true)
            return try { Json.parseToJsonElement(body.array().decodeToString()).jsonObject } finally { body.array().fill(0) }
        }
        fun type() = receive().getValue("type").jsonPrimitive.content
        fun ready() {
            assertEquals("HELLO", type())
            send("""{"v":1,"type":"READY","session_id":"$sid","max_accounts":50,"max_frame":262144}""".toByteArray())
        }
        fun result() = runBlocking { withTimeout(5_000) { requireNotNull(task).await() } }
        override fun close() {
            runBlocking { withTimeout(5_000) { task?.cancelAndJoin() } }
            peer.close(); socket.close(); server.close(); native.close()
            ui { owner.transportClosed(); session.dispose() }
            runBlocking { withTimeout(5_000) { job.cancelAndJoin() } }; io.close(); ui.close()
        }
    }

    @Test fun framedOfferReachesReviewAndOnlyALocalApprovalProducesDurableResult() = Fixture().use { f ->
        f.launch(); f.ready(); f.send(OFFER.toByteArray())
        assertEquals("REVIEW", f.type()); assertEquals(0, f.storage.writes)
        f.ui { f.owner.approve(requireNotNull(f.owner.review)) }
        assertEquals("RESULT", f.type()); assertEquals(1, f.storage.writes)
        f.peer.close()
        val result = f.result(); assertTrue(result.transportClosed); assertTrue(result.reconnectAllowed)
        assertFalse(result.credentialClosed); assertEquals(TransferProtocol.Phase.DISCONNECTED, f.owner.transportState.value.phase)
        assertTrue(f.channel.retryTransportClose())
        assertTrue(f.channel.retryTransportClose())
        assertEquals(TransferNativeChannel.Phase.DISCONNECTED, f.native.phase)
        assertNotNull(f.native.beginReconnect()) // Transport cleanup cannot destroy the retained credential.
        assertTrue(f.channel.retryTransportClose())
        assertEquals(TransferNativeChannel.Phase.RESUME, f.native.phase)
    }
    @Test fun terminalProtocolErrorIsWrittenBeforeTheSocketCloses() = Fixture().use { f ->
        f.launch(); assertEquals("HELLO", f.type())
        f.send(TransferWire.ping()) // READY is mandatory, even for a valid heartbeat.
        val error = f.receive(); assertEquals("ERROR", error.getValue("type").jsonPrimitive.content)
        assertEquals("INVALID_MESSAGE", error.getValue("code").jsonPrimitive.content)
        val result = f.result(); assertTrue(result.transportClosed); assertTrue(result.credentialClosed)
        assertFalse(result.reconnectAllowed)
    }
    @Test fun replacementTlsIgnoresOldDisconnectStopAndOutputUntilFreshAuthentication() = Fixture().use { f ->
        f.launch(); f.ready()
        f.peer.close(); assertTrue(f.result().reconnectAllowed)
        assertNotNull(f.native.beginReconnect())
        val replacement = f.native.channelToken()
        f.native.resumeOk(replacement, """{"v":1,"type":"RESUME_OK","profile":"${TransferPreflight.PROFILE}","sid":"${f.sid}","wid":"${f.wid}"}""".toByteArray())
        f.socket = SocketChannel.open(f.server.localAddress)
        f.peer = f.server.accept().apply { configureBlocking(false) }
        f.launch()
        assertEquals("HELLO", f.type())
        f.send(TransferWire.ping())
        assertEquals("ERROR", f.type())
        assertTrue(f.result().credentialClosed)
    }
    @Test fun lockHidesSessionImmediatelyWhileANativeCallFinishesAndThenJoinsCleanup() = Fixture().use { f ->
        val entered = CountDownLatch(1); val release = CountDownLatch(1)
        f.api.beforeWrite = { entered.countDown(); check(release.await(5, TimeUnit.SECONDS)) }
        f.launch(); assertTrue(entered.await(5, TimeUnit.SECONDS))
        try {
            f.ui { f.session.lock(); f.channel.requestStop(); assertNull(f.session.activeVault) }
            assertFalse(requireNotNull(f.task).isCompleted)
            assertFalse(f.channel.retryTransportClose()) // Never race close against the blocked native worker.
        } finally { release.countDown() }
        val result = f.result(); assertTrue(result.transportClosed); assertTrue(result.credentialClosed)
        assertFalse(result.reconnectAllowed)
        f.peer.configureBlocking(true)
        assertEquals(-1, f.peer.read(ByteBuffer.allocate(16))) // Blocked HELLO was never written after stop.
    }
    @Test fun coroutineCancellationClosesNativeAndSocketBeforeCompletion() = Fixture().use { f ->
        f.launch(); f.ready()
        runBlocking { withTimeout(5_000) { requireNotNull(f.task).cancelAndJoin() } }
        assertFalse(f.socket.isOpen)
        assertEquals(TransferNativeChannel.Phase.CLOSED, f.native.phase)
        assertEquals(TransferProtocol.Phase.CLOSED, f.owner.transportState.value.phase)
    }
    @Test fun cancelledCallerStillClosesResourcesBeforeIoDispatch() = Fixture().use { f ->
        f.launch(cancelBeforeDispatch = true)
        runBlocking { withTimeout(5_000) { requireNotNull(f.task).join() } }
        assertFalse(f.socket.isOpen); assertEquals(TransferNativeChannel.Phase.CLOSED, f.native.phase)
    }
    @Test fun nativeCleanupFailureIsReportedWithoutReleasingTheReceiveLease() = Fixture().use { f ->
        f.api.closeFailures = 1
        f.launch(); assertEquals("HELLO", f.type()); f.send(TransferWire.ping())
        assertEquals("ERROR", f.type())
        val result = f.result(); assertTrue(result.transportClosed); assertFalse(result.credentialClosed)
        assertFalse(result.reconnectAllowed); assertTrue(f.native.cleanupFailed)
        f.ui { assertNull(VaultTransferOwner.open(f.session, f.scope, f.sid, 900_000, f::now) { true }) }
        assertTrue(f.native.close())
    }
    @Test fun rejectedAuthenticationCannotAuthorizeReconnectEvenIfGuardInvokedItsAction() = Fixture().use { f ->
        f.rejectAfterAction = true; f.launch()
        val result = f.result()
        assertFalse(result.reconnectAllowed); assertTrue(result.transportClosed); assertTrue(result.credentialClosed)
    }
    @Test fun failingUiGuardStillClosesSocketAndNativeBeforeCallerObservesFailure() = Fixture().use { f ->
        f.throwAfterAction = true; f.launch()
        try { f.result(); fail("Synthetic UI failure swallowed") }
        catch (failure: IllegalStateException) { assertEquals("Synthetic UI guard failure", failure.message) }
        assertFalse(f.socket.isOpen)
        assertEquals(TransferNativeChannel.Phase.CLOSED, f.native.phase)
    }
    @Test fun processCleanupRetriesFailedCredentialAfterJoinedChannelWithoutRepeatingTransfer() = Fixture().use { f ->
        f.api.closeFailures = 1
        f.launch(); assertEquals("HELLO", f.type()); f.send(TransferWire.ping())
        assertEquals("ERROR", f.type())
        assertFalse(f.result().credentialClosed)
        val cleanupJob = SupervisorJob()
        val cleanup = TransferCleanupOwner(CoroutineScope(cleanupJob + f.ui), f.io)
        try {
            f.api.closeFailures = 1
            val ticket = f.ui {
                cleanup.adopt(object : TransferCleanupResources {
                    override fun requestStop() = f.channel.requestStop()
                    override suspend fun close(): Boolean = f.channel.retryTransportClose() && f.native.close()
                }) { f.owner.transportClosed() }!!
            }
            runBlocking { withTimeout(5_000) {
                while (cleanup.status.value != TransferCleanupOwner.Status.PENDING) delay(1)
            } }
            f.ui { assertNull(VaultTransferOwner.open(f.session, f.scope, f.sid, 900_000, f::now) { true }) }
            f.ui { assertTrue(cleanup.retry(ticket)) }
            runBlocking { withTimeout(5_000) {
                while (cleanup.status.value != TransferCleanupOwner.Status.IDLE) delay(1)
            } }
            assertEquals(0, f.storage.writes)
            assertEquals(TransferNativeChannel.Phase.CLOSED, f.native.phase)
            f.ui {
                val replacement = VaultTransferOwner.open(f.session, f.scope, f.sid, 900_000, f::now) { true }
                assertNotNull(replacement)
                replacement!!.close(); replacement.transportClosed()
            }
        } finally { runBlocking { cleanupJob.cancelAndJoin() } }
    }
    companion object {
        private const val OFFER = """{"v":1,"type":"OFFER","transfer_id":"11111111111111111111111111111111","accounts":[{"item_id":"22222222222222222222222222222222","kind":"totp","issuer":"synthetic","account":"synthetic account","secret":"AA","algorithm":"SHA1","digits":6,"period":30}]}"""
    }
}
