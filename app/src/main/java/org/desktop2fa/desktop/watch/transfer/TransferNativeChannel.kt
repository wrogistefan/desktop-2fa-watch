package org.desktop2fa.desktop.watch.transfer

/** Blocking native boundary; implementations must not log inputs or use another crypto provider. */
internal interface TransferNativeApi {
    fun create(sid: ByteArray, wid: ByteArray, code: ByteArray): Long
    fun message(handle: Long): ByteArray?
    fun finish(handle: Long, point: ByteArray): Int
    fun tlsStart(handle: Long): Int
    fun tlsStep(handle: Long): Int
    fun feed(handle: Long, data: ByteArray): Int
    fun drain(handle: Long, capacity: Int): ByteArray?
    fun write(handle: Long, data: ByteArray): Int
    fun read(handle: Long, capacity: Int): ByteArray?
    fun disconnect(handle: Long): Int
    fun close(handle: Long)
}

internal class TransferNativeFailure : Exception("Transfer native operation failed")
internal class TransferNativeStaleChannel : Exception("Obsolete transfer channel")
internal class TransferNativeChannelLost(val reconnectable: Boolean) : Exception("Transfer channel closed")

/**
 * One Watch PAKE/imported credential, used only by blocking transport workers.
 * The caller retains this owner even if start fails, and closes it in finally.
 * UI invalidation must hide data immediately without waiting for this monitor.
 */
internal class TransferNativeChannel(
    private val api: TransferNativeApi,
    private val sid: String,
    private val wid: String,
    private val startedAt: Long,
    codeDisplayedAt: Long,
    private val now: () -> Long,
) {
    enum class Phase { NEW, WAIT_PAKE_B, TLS, AUTHENTICATED, DISCONNECTED, RESUME, CLOSED }
    @Volatile var phase = Phase.NEW
        private set
    @Volatile var cleanupFailed = false
        private set
    val sessionDeadline: Long
    private val codeDeadline: Long
    private var handshakeDeadline = Long.MAX_VALUE
    private var handle = 0L
    private var token = Any()
    private var authenticatedOnce = false
    private var channelClosed = false
    private var reconnects = 0
    private var lastReconnect: Long? = null
    private var pending: ByteArray? = null

    init {
        if (!Regex("[0-9a-f]{32}").matches(sid) || !Regex("[0-9a-f]{32}").matches(wid) ||
            startedAt < 0 || startedAt > Long.MAX_VALUE - 900_000 ||
            codeDisplayedAt !in startedAt..(Long.MAX_VALUE - 180_000) || codeDisplayedAt > now())
            throw TransferNativeFailure()
        sessionDeadline = startedAt + 900_000
        codeDeadline = codeDisplayedAt + 180_000
    }

    @Synchronized fun channelToken(): Any = token
    @Synchronized fun nextDeadline(): Long = minOf(sessionDeadline,
        if (authenticatedOnce) Long.MAX_VALUE else codeDeadline,
        if (phase == Phase.TLS || phase == Phase.WAIT_PAKE_B) handshakeDeadline else Long.MAX_VALUE)

    private fun clearPending() { pending?.fill(0); pending = null }
    /** Returns false if bridge teardown threw; retain the owner and retry cleanup before releasing its lease. */
    @Synchronized fun close(): Boolean {
        clearPending(); phase = Phase.CLOSED; token = Any()
        if (handle == 0L) return !cleanupFailed
        return try {
            api.close(handle); handle = 0; cleanupFailed = false; true
        } catch (_: Exception) { cleanupFailed = true; false }
        catch (_: LinkageError) { cleanupFailed = true; false }
    }
    private fun fail(): Nothing { close(); throw TransferNativeFailure() }
    private fun checkDeadline() {
        val time = now()
        if (phase == Phase.CLOSED || time < startedAt || time >= nextDeadline()) fail()
    }
    private fun guard(channel: Any, vararg allowed: Phase) {
        // Late callbacks must not destroy a replacement channel's credential.
        if (channel !== token) throw TransferNativeStaleChannel()
        checkDeadline()
        if (phase !in allowed) fail()
    }
    private fun <T> call(operation: () -> T): T {
        checkDeadline()
        return try { operation() }
        catch (_: Exception) { fail() }
        catch (_: LinkageError) { fail() }
    }
    private fun rawId(value: String) = ByteArray(16) { value.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    /** Consumes/clears code, including on failure. The UI may own a separate display copy until authentication ends. */
    @Synchronized fun start(channel: Any, code: ByteArray): ByteArray {
        try {
            guard(channel, Phase.NEW)
            if (code.size != 8 || code.any { it !in 48.toByte()..57.toByte() }) fail()
            val owned = code.copyOf()
            val s = rawId(sid); val w = rawId(wid)
            try { handle = call { api.create(s, w, owned) } }
            finally { owned.fill(0); s.fill(0); w.fill(0) }
            if (handle <= 0) fail()
            checkDeadline()
            val point = call { api.message(handle) } ?: fail()
            try {
                checkDeadline()
                if (point.size != 32) fail()
                val frame = TransferPreflight.pakeA(sid, wid, point)
                checkDeadline()
                phase = Phase.WAIT_PAKE_B
                return frame
            } finally { point.fill(0) }
        } finally { code.fill(0) }
    }

    /** Required local first-byte observation, never peer data or the later parse/call time.
     * In-memory synthetic peers explicitly pass the time their complete response becomes available.
     */
    @Synchronized fun pakeB(channel: Any, payload: ByteArray, receivedAt: Long) {
        guard(channel, Phase.WAIT_PAKE_B)
        val began = receivedAt
        if (began < codeDeadline - 180_000 || began > now() || now() >= boundedHandshake(began)) fail()
        // Establish the cutoff before native work, not after parsing/processing the frame.
        handshakeDeadline = boundedHandshake(began)
        val point = try { TransferPreflight.pakeB(payload, sid, wid) }
            catch (_: TransferPreflightFailure) { fail() }
        try {
            if (call { api.finish(handle, point) } != 1) fail()
            checkDeadline()
            if (call { api.tlsStart(handle) } != 1) fail()
            phase = Phase.TLS
            checkDeadline()
        } finally { point.fill(0) }
    }
    private fun boundedHandshake(time: Long) = minOf(sessionDeadline,
        if (time > Long.MAX_VALUE - 15_000) Long.MAX_VALUE else time + 15_000)

    @Synchronized fun step(channel: Any): Boolean {
        guard(channel, Phase.TLS)
        val result = call { api.tlsStep(handle) }
        checkDeadline() // First Finished arriving at code expiry cannot bypass that expiry.
        if (result !in 0..1) fail()
        if (result == 1) { authenticatedOnce = true; phase = Phase.AUTHENTICATED }
        return result == 1
    }
    @Synchronized fun feed(channel: Any, data: ByteArray) {
        guard(channel, Phase.TLS, Phase.AUTHENTICATED)
        if (data.size !in 1..16384) fail()
        val result = call { api.feed(handle, data) }
        checkDeadline()
        if (result < 0) lost()
        if (result != data.size) fail()
    }
    private fun output(capacity: Int, operation: () -> ByteArray?): ByteArray {
        val data = call(operation)
        try {
            checkDeadline()
            if (data == null) lost()
            if (data.size > capacity) fail()
            return data
        } catch (failure: Exception) { data?.fill(0); throw failure }
    }
    @Synchronized fun drain(channel: Any): ByteArray {
        guard(channel, Phase.TLS, Phase.AUTHENTICATED)
        return output(16384) { api.drain(handle, 16384) }
    }
    @Synchronized fun read(channel: Any, capacity: Int = 16384): ByteArray {
        guard(channel, Phase.AUTHENTICATED)
        if (capacity !in 1..16384 || pending != null) fail()
        return output(capacity) { api.read(handle, capacity) }
    }
    @Synchronized fun write(channel: Any, data: ByteArray): Int {
        guard(channel, Phase.AUTHENTICATED)
        if (pending != null || data.size !in 1..16384) fail()
        pending = data.copyOf()
        return writePending()
    }
    @Synchronized fun retryWrite(channel: Any): Int {
        guard(channel, Phase.AUTHENTICATED)
        if (pending == null) fail()
        return writePending()
    }
    private fun writePending(): Int {
        val data = pending ?: fail()
        val result = call { api.write(handle, data) }
        checkDeadline()
        if (result < 0) lost()
        if (result != 0 && result != data.size) fail()
        if (result > 0) clearPending()
        return result
    }
    private fun lost(): Nothing {
        // A negative handshake result never gets a recoverable-channel interpretation.
        if (phase != Phase.AUTHENTICATED) fail()
        throw TransferNativeChannelLost(connectionLost(token))
    }
    /** Close the physical socket/its workers and then acknowledgeChannelClosed in the transport finally block. */
    @Synchronized fun connectionLost(channel: Any): Boolean {
        if (channel !== token || phase == Phase.CLOSED) return false
        clearPending()
        val time = now()
        if (!authenticatedOnce || time < startedAt || time >= sessionDeadline) { close(); return false }
        if (phase == Phase.DISCONNECTED) return true
        if (call { api.disconnect(handle) } != 1) { close(); return false }
        phase = Phase.DISCONNECTED; channelClosed = false
        return true
    }
    @Synchronized fun acknowledgeChannelClosed(channel: Any) {
        if (channel === token && phase == Phase.DISCONNECTED) channelClosed = true
    }
    /** Reserves an attempt before TCP connection; null means wait/closure still pending or attempts exhausted. */
    @Synchronized fun beginReconnect(): ByteArray? {
        if (phase == Phase.CLOSED) return null
        checkDeadline()
        if (phase != Phase.DISCONNECTED) fail()
        if (reconnects >= 2) { close(); return null }
        if (!channelClosed || lastReconnect?.let { now() - it < 2_000 } == true) return null
        val frame = TransferPreflight.resume(sid, wid)
        checkDeadline()
        lastReconnect = now(); reconnects++; token = Any(); phase = Phase.RESUME; channelClosed = false
        return frame
    }
    @Synchronized fun resumeOk(channel: Any, payload: ByteArray) {
        guard(channel, Phase.RESUME)
        val began = now()
        try { TransferPreflight.resumeOk(payload, sid, wid) }
        catch (_: TransferPreflightFailure) { fail() }
        if (call { api.tlsStart(handle) } != 1) fail()
        phase = Phase.TLS; handshakeDeadline = boundedHandshake(began)
        checkDeadline()
    }
    @Synchronized fun tick(channel: Any) { guard(channel, phase) }
}
