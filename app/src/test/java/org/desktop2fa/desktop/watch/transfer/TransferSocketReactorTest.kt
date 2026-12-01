package org.desktop2fa.desktop.watch.transfer

import org.junit.Assert.*
import org.junit.Test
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
import kotlinx.coroutines.*

/** Loopback transport checks with a scripted native port, not cryptographic evidence. */
class TransferSocketReactorTest {
    private class Api : TransferNativeApi {
        val input = ArrayDeque<ByteArray>()
        val output = ArrayDeque<ByteArray>()
        override fun create(sid: ByteArray, wid: ByteArray, code: ByteArray) = 1L
        override fun message(handle: Long) = ByteArray(32)
        override fun finish(handle: Long, point: ByteArray) = 1
        override fun tlsStart(handle: Long) = 1
        override fun tlsStep(handle: Long) = 1
        override fun feed(handle: Long, data: ByteArray): Int { input.add(data.copyOf()); return data.size }
        override fun drain(handle: Long, capacity: Int) = output.poll() ?: ByteArray(0)
        override fun write(handle: Long, data: ByteArray): Int { output.add(data.copyOf()); return data.size }
        override fun read(handle: Long, capacity: Int) = input.poll() ?: ByteArray(0)
        override fun disconnect(handle: Long) = 1
        override fun close(handle: Long) { input.forEach { it.fill(0) }; output.forEach { it.fill(0) }; input.clear(); output.clear() }
    }
    private class Fixture : AutoCloseable {
        val origin = System.nanoTime()
        fun now() = (System.nanoTime() - origin) / 1_000_000
        val native = TransferNativeChannel(Api(), "1".repeat(32), "2".repeat(32), 0, 0, ::now)
        val token = native.channelToken()
        val server = ServerSocketChannel.open().apply { bind(InetSocketAddress(InetAddress.getLoopbackAddress(), 0)) }
        val client = SocketChannel.open(server.localAddress)
        val peer = server.accept()
        val executor = Executors.newSingleThreadExecutor()
        init {
            native.start(token, "00001234".toByteArray())
            native.pakeB(token, """{"v":1,"type":"PAKE_B","sid":"${"1".repeat(32)}","wid":"${"2".repeat(32)}","message":"${Base64.getEncoder().encodeToString(ByteArray(32))}"}""".toByteArray(), receivedAt = now())
        }
        fun reactor(deadline: Long = 10_000, auth: () -> Boolean = { true }, frame: (ByteArray) -> Boolean = { it.fill(0); true }, written: () -> Unit = {}) =
            TransferSocketReactor(client, native, token, ::now, { deadline }, auth, frame, onFrameWritten = written)
        override fun close() { peer.close(); client.close(); server.close(); executor.shutdownNow(); assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS)); native.close() }
    }

    @Test fun cancellationWakesAnIdleSelectorAndAcknowledgesClosureBeforeReconnect() = Fixture().use { f ->
        val authenticated = CountDownLatch(1)
        val r = f.reactor(auth = { authenticated.countDown(); true })
        val task = f.executor.submit<TransferSocketReactor.Result> { r.run() }
        try {
            assertTrue(authenticated.await(5, TimeUnit.SECONDS))
        } finally { r.requestStop() }
        val result = task.get(5, TimeUnit.SECONDS)
        assertEquals(TransferSocketReactor.Reason.STOPPED, result.reason)
        assertTrue(result.transportClosed); assertTrue(result.reconnectable); assertFalse(f.client.isOpen)
        assertNotNull(f.native.beginReconnect())
    }

    @Test fun fragmentedAndCoalescedInputAndQueuedOutputTravelThroughRealSockets() = Fixture().use { f ->
        val frames = java.util.concurrent.LinkedBlockingQueue<ByteArray>()
        val written = CountDownLatch(1)
        val r = f.reactor(frame = { frames.offer(it) }, written = { written.countDown() })
        val one = byteArrayOf(11, 12); val two = byteArrayOf(21, 22, 23)
        assertTrue(r.offerFrame(two, 8_000))
        val task = f.executor.submit<TransferSocketReactor.Result> { r.run() }
        try {
            val encoded = ByteBuffer.allocate(4 + one.size + 4 + two.size).putInt(one.size).put(one).putInt(two.size).put(two).array()
            for (b in encoded) { val part = ByteBuffer.wrap(byteArrayOf(b)); while (part.hasRemaining()) f.peer.write(part) }
            assertArrayEquals(one, frames.poll(5, TimeUnit.SECONDS)); assertArrayEquals(two, frames.poll(5, TimeUnit.SECONDS))
            f.peer.configureBlocking(false)
            val received = ByteBuffer.allocate(4 + two.size)
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
            while (received.hasRemaining() && System.nanoTime() < deadline) { if (f.peer.read(received) == 0) Thread.yield() }
            assertFalse(received.hasRemaining()); assertArrayEquals(ByteBuffer.allocate(7).putInt(3).put(two).array(), received.array())
            assertTrue(written.await(5, TimeUnit.SECONDS))
        } finally { r.requestStop(); task.get(5, TimeUnit.SECONDS) }
    }

    @Test fun rejectedDeliveryClosesCredentialAndDoesNotAllowReconnect() = Fixture().use { f ->
        val r = f.reactor(auth = { false })
        val result = f.executor.submit<TransferSocketReactor.Result> { r.run() }.get(5, TimeUnit.SECONDS)
        assertEquals(TransferSocketReactor.Reason.BUSY, result.reason)
        assertFalse(result.reconnectable); assertTrue(result.transportClosed)
        assertEquals(TransferNativeChannel.Phase.CLOSED, f.native.phase)
    }

    @Test fun stoppedQueueIsBoundedAndDoesNotChangeCallerBuffers() = Fixture().use { f ->
        val r = f.reactor(); val bytes = byteArrayOf(1, 2, 3)
        repeat(4) { assertTrue(r.offerFrame(bytes, 8_000)) }
        assertFalse(r.offerFrame(bytes, 8_000)); r.requestStop(); assertFalse(r.offerFrame(bytes, 8_000))
        val result = r.run(); assertTrue(result.transportClosed); assertFalse(result.reconnectable)
        assertArrayEquals(byteArrayOf(1, 2, 3), bytes)
    }

    @Test fun absoluteReadDeadlineClosesIdleConnectionWithoutAnotherByte() = Fixture().use { f ->
        val r = f.reactor(deadline = 150)
        val result = f.executor.submit<TransferSocketReactor.Result> { r.run() }.get(5, TimeUnit.SECONDS)
        assertTrue(result.transportClosed); assertTrue(result.reconnectable)
        assertEquals(TransferNativeChannel.Phase.DISCONNECTED, f.native.phase)
    }

    @Test fun coroutineCancellationJoinsAndClosesAnIdleWorker() = runBlocking {
        Fixture().use { f ->
            val authenticated = CompletableDeferred<Unit>()
            val r = f.reactor(auth = { authenticated.complete(Unit); true })
            val worker = launch { r.runOwned() }
            withTimeout(5_000) { authenticated.await(); worker.cancelAndJoin() }
            assertTrue(r.closed); assertFalse(f.client.isOpen)
            assertEquals(TransferNativeChannel.Phase.DISCONNECTED, f.native.phase)
            assertNotNull(f.native.beginReconnect())
        }
    }

    @Test fun cancellationBeforeIoDispatchStillClosesTheOwnedSocket() = runBlocking {
        Fixture().use { f ->
            val r = f.reactor()
            val worker = launch(start = CoroutineStart.UNDISPATCHED) {
                currentCoroutineContext().cancel()
                r.runOwned()
            }
            withTimeout(5_000) { worker.join() }
            assertTrue(r.closed); assertFalse(f.client.isOpen)
            assertEquals(TransferNativeChannel.Phase.CLOSED, f.native.phase)
        }
    }
}
