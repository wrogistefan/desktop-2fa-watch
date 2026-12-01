package org.desktop2fa.desktop.watch.transfer

import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.ServerSocketChannel
import java.nio.channels.SocketChannel
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class TransferStartupSocketTest {
    private class Fixture : AutoCloseable {
        val origin = System.nanoTime()
        fun now() = (System.nanoTime() - origin) / 1_000_000
        val server = ServerSocketChannel.open().apply { bind(InetSocketAddress(InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)), 0)) }
        val endpoint = TransferSocketEndpoint.parse("127.0.0.1", (server.localAddress as InetSocketAddress).port)
        val worker = Executors.newSingleThreadExecutor()
        val startup = TransferStartupSocket(::now)
        var bound = 0
        var peer: SocketChannel? = null
        fun connect() {
            startup.connect(endpoint, now() + 5_000) { assertFalse(it.isConnected); bound++ }
            peer = server.accept()
        }
        override fun close() {
            startup.requestStop(); worker.shutdownNow()
            assertTrue(worker.awaitTermination(5, TimeUnit.SECONDS))
            startup.close(); peer?.close(); server.close(); assertFalse(startup.cleanupFailed)
        }
    }
    private fun failure(block: () -> Unit) {
        try { block(); fail("Invalid synthetic startup accepted") }
        catch (e: TransferStartupIoFailure) { assertEquals("Transfer startup I/O failed", e.message); assertNull(e.cause) }
    }
    private fun write(socket: SocketChannel, bytes: ByteArray) {
        val buffer = ByteBuffer.wrap(bytes); while (buffer.hasRemaining()) socket.write(buffer)
    }
    private fun packet(bytes: ByteArray) = ByteBuffer.allocate(4 + bytes.size).putInt(bytes.size).put(bytes).array()

    @Test fun endpointParsingIsCanonicalNumericIpv4WithoutDnsOrAlternateSyntax() {
        val valid = TransferSocketEndpoint.parse("192.168.1.20", 65535)
        assertEquals("192.168.1.20", valid.address.address.hostAddress)
        assertEquals(65535, valid.address.port); assertEquals("TransferSocketEndpoint(redacted)", valid.toString())
        for (host in listOf("localhost", "example.com", "http://1.2.3.4", "1.2.3", "1.2.3.4 ", "01.2.3.4", "1.2.3.256", "1.2.3.-1", "0x7f.0.0.1", "::1", "０.1.2.3", "0.0.0.0", "224.1.2.3", "255.255.255.255"))
            failure { TransferSocketEndpoint.parse(host, 1234) }
        for (port in listOf(-1, 0, 65536)) failure { TransferSocketEndpoint.parse("1.2.3.4", port) }
    }
    @Test fun exactStartupReadsLeaveCoalescedTlsBytesForTheNextOwner() = Fixture().use { f ->
        f.connect(); assertEquals(1, f.bound)
        val response = "PUBLIC SYNTHETIC CHALLENGE".toByteArray()
        val tls = byteArrayOf(22, 3, 3, 0, 1, 99) // Public marker, not a real TLS record/profile check.
        write(requireNotNull(f.peer), packet(response) + tls)
        val got = f.startup.readFrame(f.now() + 5_000); assertArrayEquals(response, got); got.fill(0)
        val handed = f.startup.takeSocket(f.now() + 5_000)
        try {
            f.startup.requestStop(); f.startup.close(); assertTrue(handed.isOpen)
            handed.configureBlocking(true)
            val rest = ByteBuffer.allocate(tls.size); while (rest.hasRemaining()) assertTrue(handed.read(rest) > 0)
            assertArrayEquals(tls, rest.array())
        } finally { handed.close() }
    }
    @Test fun pairingFrameCarriesLocalArrivalAndLeavesFollowingTlsBytesUntouched() = Fixture().use { f ->
        f.connect()
        val payload = "PUBLIC SYNTHETIC PAKE_B".toByteArray()
        val tls = byteArrayOf(22, 3, 3, 0, 1, 99)
        write(requireNotNull(f.peer), packet(payload) + tls)
        val before = f.now()
        val frame = f.startup.readPairingFrame(f.now() + 180_000)
        assertArrayEquals(payload, frame.payload)
        assertTrue(frame.receivedAt in before..f.now())
        assertEquals("PairingFrame(redacted)", frame.toString())
        frame.payload.fill(0)
        val socket = f.startup.takeSocket(f.now() + 5_000)
        try {
            socket.configureBlocking(true)
            val rest = ByteBuffer.allocate(tls.size)
            while (rest.hasRemaining()) assertTrue(socket.read(rest) > 0)
            assertArrayEquals(tls, rest.array())
        } finally { socket.close() }
    }
    @Test fun firstPairingPrefixByteStartsShortDeadlineInsteadOfTheCodeEntryWait() = Fixture().use { f ->
        f.connect()
        write(requireNotNull(f.peer), byteArrayOf(0))
        val began = f.now()
        val task = f.worker.submit { failure { f.startup.readPairingFrame(f.now() + 180_000) } }
        // A partial prefix cannot hold the socket for the three-minute code-entry wait.
        task.get(20, TimeUnit.SECONDS)
        assertTrue(f.now() - began >= 15_000)
        assertFalse(f.startup.cleanupFailed)
        assertEquals(-1, requireNotNull(f.peer).read(ByteBuffer.allocate(1)))
    }
    @Test fun pairingWithoutAnyByteStillRespectsOriginalCodeExpiry() = Fixture().use { f ->
        f.connect()
        failure { f.startup.readPairingFrame(f.now() + 100) }
        failure { f.startup.takeSocket(f.now() + 5_000) }
    }
    @Test fun outgoingFramesRetainCallerBytesAndRejectEmptyOrOversizedPayloads() = Fixture().use { f ->
        f.connect(); val bytes = byteArrayOf(3, 4, 5)
        f.startup.writeFrame(bytes, f.now() + 5_000)
        val received = ByteBuffer.allocate(7)
        while (received.hasRemaining()) assertTrue(requireNotNull(f.peer).read(received) > 0)
        assertArrayEquals(packet(bytes), received.array()); assertArrayEquals(byteArrayOf(3, 4, 5), bytes)
        failure { f.startup.writeFrame(ByteArray(0), f.now() + 5_000) }
    }
    @Test fun oversizedAndUnsignedPrefixesFailWithoutWaitingForABody() {
        for (length in listOf(0, -1, Int.MIN_VALUE, 2049, Int.MAX_VALUE)) Fixture().use { f ->
            f.connect(); write(requireNotNull(f.peer), ByteBuffer.allocate(4).putInt(length).array())
            failure { f.startup.readFrame(f.now() + 5_000) }; assertFalse(f.startup.cleanupFailed)
        }
        Fixture().use { f -> f.connect(); failure { f.startup.writeFrame(ByteArray(2049), f.now() + 5_000) } }
    }
    @Test fun cancellationWakesAnIdleReaderAndClosesTheOldSocket() = Fixture().use { f ->
        f.connect(); val reading = CountDownLatch(1)
        val task = f.worker.submit {
            reading.countDown(); failure { f.startup.readFrame(f.now() + 5_000) }
        }
        assertTrue(reading.await(5, TimeUnit.SECONDS)); f.startup.requestStop(); task.get(5, TimeUnit.SECONDS)
        assertEquals(-1, requireNotNull(f.peer).read(ByteBuffer.allocate(1)))
    }
    @Test fun incompleteHeaderDoesNotRenewTheAbsoluteDeadline() = Fixture().use { f ->
        f.connect(); write(requireNotNull(f.peer), byteArrayOf(0, 0))
        failure { f.startup.readFrame(f.now() + 100) }
        failure { f.startup.takeSocket(f.now() + 5_000) }
    }
    @Test fun aFailingExplicitBinderNeverFallsBackToAnUnboundConnection() = Fixture().use { f ->
        var attempts = 0
        failure { f.startup.connect(f.endpoint, f.now() + 5_000) { attempts++; throw IllegalStateException("Synthetic provider input") } }
        assertEquals(1, attempts)
        failure { f.startup.connect(f.endpoint, f.now() + 5_000) { attempts++ } }
        assertEquals(1, attempts)
    }
    @Test fun stopBeforeConnectPreventsBindingAndSocketAdmission() = Fixture().use { f ->
        f.startup.requestStop()
        failure { f.startup.connect(f.endpoint, f.now() + 5_000) { f.bound++ } }
        assertEquals(0, f.bound)
    }
    @Test fun theLargestStartupFrameIsPreservedAndAnEofNeverBecomesAnEmptyFrame() {
        Fixture().use { f ->
            f.connect(); val bytes = ByteArray(2048) { (it % 251).toByte() }
            write(requireNotNull(f.peer), packet(bytes))
            assertArrayEquals(bytes, f.startup.readFrame(f.now() + 5_000))
        }
        for (bytes in listOf(byteArrayOf(0, 0), packet(byteArrayOf(1, 2, 3)).dropLast(1).toByteArray())) Fixture().use { f ->
            f.connect(); write(requireNotNull(f.peer), bytes); f.peer!!.close()
            failure { f.startup.readFrame(f.now() + 5_000) }
        }
    }
}
