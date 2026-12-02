package org.desktop2fa.desktop.watch.transfer

import java.security.SecureRandom

internal class TransferPairingFailure : Exception("Transfer pairing unavailable")

/** Serialized UI owner for one receive-screen opening. Only usedAttempts may survive recreation. */
internal class TransferPairingScreen(
    private val now: () -> Long,
    restoredAttempts: Int = 0,
    private val random: SecureRandom = SecureRandom(),
) {
    companion object { const val MAX_ATTEMPTS = 3 }
    var usedAttempts: Int = restoredAttempts
        private set
    private var active: Code? = null
    private var closed = false
    init { require(restoredAttempts in 0..MAX_ATTEMPTS) }

    /** Invoke only after validated CHALLENGE and local receive/session guards. Does not perform PAKE. */
    fun issue(): Code {
        if (closed || active != null || usedAttempts >= MAX_ATTEMPTS) throw TransferPairingFailure()
        val at = now()
        if (at < 0 || at > Long.MAX_VALUE - 180_000) throw TransferPairingFailure()
        val digits = ByteArray(8)
        try {
            // nextInt(bound) uses rejection sampling: no modulo bias; leading zeros remain significant.
            for (index in digits.indices) digits[index] = (48 + random.nextInt(10)).toByte()
            return Code(digits, at).also { active = it }
        } catch (_: Exception) { digits.fill(0); throw TransferPairingFailure() }
    }

    inner class Code internal constructor(private val digits: ByteArray, val displayedAt: Long) {
        val deadline = displayedAt + 180_000
        private var consumed = false
        private var destroyed = false
        override fun toString() = "PairingCode(redacted)"
        private fun guard() {
            val time = now()
            if (closed || destroyed || active !== this || time < displayedAt || time >= deadline) {
                destroy(); throw TransferPairingFailure()
            }
        }
        /** UI owns this transient copy. Hide on focus loss; never save it in Android state or logs. */
        fun display(): CharArray {
            guard()
            return CharArray(9) { index ->
                if (index == 4) ' ' else digits[if (index < 4) index else index - 1].toInt().toChar()
            }
        }
        /** Count conservatively before entering native PAKE; failure cannot refund or repeat an attempt. */
        fun takeForPake(): ByteArray {
            guard()
            if (consumed || usedAttempts >= MAX_ATTEMPTS) { destroy(); throw TransferPairingFailure() }
            consumed = true
            usedAttempts++
            return digits.copyOf() // Native start consumes/clears its own copy; display survives until TLS.
        }
        /** Call on authentication, failure, cancellation, Lock or expiration. Cannot destroy a successor. */
        fun destroy() {
            digits.fill(0); destroyed = true
            if (active === this) active = null
        }
    }
    fun close() { closed = true; active?.destroy() }
}
