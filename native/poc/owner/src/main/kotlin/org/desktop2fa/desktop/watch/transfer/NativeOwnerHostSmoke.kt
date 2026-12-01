package org.desktop2fa.desktop.watch.transfer

import kotlinx.serialization.json.*
import org.desktop2fa.transfer.NativeCore
import java.security.SecureRandom
import java.util.Base64
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.channels.ServerSocketChannel
import java.nio.channels.SocketChannel
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

private fun requirePass(value: Boolean) { check(value) { "Synthetic native-owner host check failed" } }
private fun fromWatch(owner: TransferNativeChannel, token: Any, bob: Long) {
    repeat(128) {
        val data = owner.drain(token)
        if (data.isEmpty()) return
        try { requirePass(NativeCore.feed(bob, data) == data.size) } finally { data.fill(0) }
    }
    requirePass(false)
}
private fun fromDesktop(bob: Long, owner: TransferNativeChannel, token: Any) {
    repeat(128) {
        val data = requireNotNull(NativeCore.drain(bob, 16384))
        if (data.isEmpty()) return
        try { owner.feed(token, data) } finally { data.fill(0) }
    }
    requirePass(false)
}
private fun handshake(owner: TransferNativeChannel, token: Any, bob: Long) {
    var watchDone = false
    repeat(128) {
        if (!watchDone) watchDone = owner.step(token)
        fromWatch(owner, token, bob)
        val server = NativeCore.tlsStep(bob)
        requirePass(server >= 0)
        fromDesktop(bob, owner, token)
        if (watchDone && server == 1) return
    }
    requirePass(false)
}
private fun marker(owner: TransferNativeChannel, token: Any, bob: Long) {
    val data = "PUBLIC SYNTHETIC OWNER HOST MARKER".toByteArray()
    try {
        requirePass(owner.write(token, data) == data.size)
        fromWatch(owner, token, bob)
        val received = requireNotNull(NativeCore.read(bob, 16384))
        try { requirePass(received.contentEquals(data)) } finally { received.fill(0) }
        requirePass(NativeCore.write(bob, data) == data.size)
        fromDesktop(bob, owner, token)
        val returned = owner.read(token)
        try { requirePass(returned.contentEquals(data)) } finally { returned.fill(0) }
    } finally { data.fill(0) }
}
private fun framedMarker(owner: TransferNativeChannel, token: Any, bob: Long, now: () -> Long) {
    val deadline = now() + 15_000
    val pump = TransferTlsPump(owner, token, now, { deadline })
    val payload = ByteArray(35_000) { (it % 251).toByte() } // Public synthetic bytes only.
    val expected = ByteBuffer.allocate(payload.size + 4).putInt(payload.size).put(payload).array()
    val received = ByteArrayOutputStream(expected.size)
    fun readBob() {
        repeat(128) {
            val bytes = requireNotNull(NativeCore.read(bob, 16384))
            if (bytes.isEmpty()) return
            try { requirePass(received.size() + bytes.size <= expected.size); received.write(bytes) }
            finally { bytes.fill(0) }
        }
        requirePass(false)
    }
    fun flush() {
        repeat(2000) {
            pump.advance()
            val view = pump.networkBuffer()
            if (view != null) {
                val bytes = ByteArray(minOf(317, view.remaining())); view.get(bytes)
                try { requirePass(NativeCore.feed(bob, bytes) == bytes.size); pump.consumedNetwork(bytes.size); readBob() }
                finally { bytes.fill(0) }
            } else if (!pump.writing) return
        }
        requirePass(false)
    }
    try {
        requirePass(pump.offerFrame(payload, deadline)); flush()
        val packet = received.toByteArray()
        try {
            requirePass(packet.contentEquals(expected))
            var offset = 0
            while (offset < packet.size) {
                val part = packet.copyOfRange(offset, minOf(offset + 16384, packet.size))
                try { requirePass(NativeCore.write(bob, part) == part.size) } finally { part.fill(0) }
                offset += part.size
                while (true) {
                    val wire = requireNotNull(NativeCore.drain(bob, 16384))
                    if (wire.isEmpty()) break
                    try { pump.receiveNetwork(wire); pump.advance() } finally { wire.fill(0) }
                }
            }
            pump.advance()
            val returned = requireNotNull(pump.takeFrame())
            try { requirePass(returned.contentEquals(payload)) } finally { returned.fill(0) }
        } finally { packet.fill(0) }
    } finally { pump.close(); payload.fill(0); expected.fill(0) }
}
private fun socketMarker(owner: TransferNativeChannel, token: Any, bob: Long, now: () -> Long) {
    val server = ServerSocketChannel.open()
    var client: SocketChannel? = null
    var peer: SocketChannel? = null
    val worker = Executors.newSingleThreadExecutor()
    var reactor: TransferSocketReactor? = null
    try {
        server.bind(InetSocketAddress(InetAddress.getLoopbackAddress(), 0))
        client = SocketChannel.open(server.localAddress); peer = server.accept(); peer.configureBlocking(false)
        val deadline = now() + 15_000
        val frames = LinkedBlockingQueue<ByteArray>(1)
        val pump = TransferSocketReactor(client, owner, token, now, { deadline }, { true }, { frames.offer(it) })
        reactor = pump
        val payload = "PUBLIC SYNTHETIC REAL SOCKET MARKER".toByteArray()
        requirePass(pump.offerFrame(payload, deadline))
        val task = worker.submit<TransferSocketReactor.Result> { pump.run() }
        val received = ByteArrayOutputStream()
        val network = ByteBuffer.allocate(317)
        val expected = ByteBuffer.allocate(4 + payload.size).putInt(payload.size).put(payload).array()
        var echoed = false
        while (now() < deadline && frames.isEmpty()) {
            network.clear()
            val count = peer.read(network)
            requirePass(count >= 0)
            if (count > 0) {
                val bytes = network.array().copyOf(count)
                try { requirePass(NativeCore.feed(bob, bytes) == bytes.size) } finally { bytes.fill(0) }
            }
            while (true) {
                val bytes = requireNotNull(NativeCore.read(bob, 16384))
                if (bytes.isEmpty()) break
                try { requirePass(received.size() + bytes.size <= expected.size); received.write(bytes) }
                finally { bytes.fill(0) }
            }
            if (!echoed && received.size() == expected.size) {
                val bytes = received.toByteArray()
                try { requirePass(bytes.contentEquals(expected)); requirePass(NativeCore.write(bob, bytes) == bytes.size) }
                finally { bytes.fill(0) }
                echoed = true
            }
            while (true) {
                val bytes = requireNotNull(NativeCore.drain(bob, 16384))
                if (bytes.isEmpty()) break
                try {
                    val output = ByteBuffer.wrap(bytes)
                    while (output.hasRemaining() && now() < deadline) peer.write(output)
                    requirePass(!output.hasRemaining())
                } finally { bytes.fill(0) }
            }
            Thread.yield()
        }
        val returned = requireNotNull(frames.poll())
        try { requirePass(returned.contentEquals(payload)) } finally { returned.fill(0); payload.fill(0); expected.fill(0) }
        pump.requestStop()
        val result = task.get(5, TimeUnit.SECONDS)
        requirePass(result.transportClosed && result.reconnectable)
    } finally {
        reactor?.requestStop(); peer?.close(); client?.close(); server.close()
        worker.shutdown(); requirePass(worker.awaitTermination(5, TimeUnit.SECONDS))
    }
}
fun main() {
    val random = SecureRandom()
    val origin = System.nanoTime()
    fun now() = (System.nanoTime() - origin) / 1_000_000
    repeat(100) { iteration ->
        val s = ByteArray(16).also(random::nextBytes)
        val w = ByteArray(16).also(random::nextBytes)
        val sid = s.joinToString("") { "%02x".format(it) }
        val wid = w.joinToString("") { "%02x".format(it) }
        val code = "00001234".toByteArray()
        val serverCode = code.copyOf()
        val start = now()
        val owner = TransferNativeChannel(WatchTransferNativeApi, sid, wid, start, start, ::now)
        val token = owner.channelToken()
        var bob = 0L
        try {
            bob = NativeCore.create(1, s, w, serverCode); requirePass(bob != 0L)
            val pakeA = owner.start(token, code)
            requirePass(code.all { it == 0.toByte() })
            val pointA = Base64.getDecoder().decode(Json.parseToJsonElement(pakeA.toString(Charsets.UTF_8)).jsonObject.getValue("message").jsonPrimitive.content)
            val pointB = requireNotNull(NativeCore.message(bob))
            try {
                requirePass(NativeCore.finish(bob, pointA) == 1)
                val pakeB = buildJsonObject {
                    put("v", 1); put("type", "PAKE_B"); put("sid", sid); put("wid", wid)
                    put("message", Base64.getEncoder().encodeToString(pointB))
                }.toString().toByteArray()
                // In-memory peer: response is available now; there is no socket/read delay to account for.
                val receivedAt = now()
                try { owner.pakeB(token, pakeB, receivedAt) } finally { pakeB.fill(0) }
            } finally { pointA.fill(0); pointB.fill(0); pakeA.fill(0) }
            requirePass(NativeCore.tlsStart(bob) == 1)
            handshake(owner, token, bob); marker(owner, token, bob)
            if (iteration == 0) { framedMarker(owner, token, bob, ::now); socketMarker(owner, token, bob, ::now) }
            requirePass(owner.connectionLost(token)); owner.acknowledgeChannelClosed(token)
            requirePass(NativeCore.disconnect(bob) == 1)
            val resume = requireNotNull(owner.beginReconnect()); resume.fill(0)
            val next = owner.channelToken()
            val ok = buildJsonObject {
                put("v", 1); put("type", "RESUME_OK"); put("profile", TransferPreflight.PROFILE)
                put("sid", sid); put("wid", wid)
            }.toString().toByteArray()
            try { owner.resumeOk(next, ok) } finally { ok.fill(0) }
            requirePass(NativeCore.tlsStart(bob) == 1)
            handshake(owner, next, bob); marker(owner, next, bob)
            if (iteration == 99) {
                val publicData = "PUBLIC SYNTHETIC TAMPER MARKER".toByteArray()
                try { requirePass(NativeCore.write(bob, publicData) == publicData.size) }
                finally { publicData.fill(0) }
                val wire = requireNotNull(NativeCore.drain(bob, 16384))
                requirePass(wire.isNotEmpty())
                wire[wire.lastIndex] = (wire.last().toInt() xor 1).toByte()
                try { owner.feed(next, wire) } finally { wire.fill(0) }
                var rejected = false
                try { owner.read(next).fill(0) }
                catch (failure: TransferNativeChannelLost) { rejected = !failure.reconnectable }
                requirePass(rejected && owner.phase == TransferNativeChannel.Phase.CLOSED)
            }
        } finally {
            val closed = owner.close()
            try { if (bob != 0L) NativeCore.close(bob) }
            finally { s.fill(0); w.fill(0); code.fill(0); serverCode.fill(0) }
            requirePass(closed)
        }
    }
    println("PASS: 100 real JNI handshakes/reconnects, fragmented frames, loopback socket and fatal tamper rejection")
}
