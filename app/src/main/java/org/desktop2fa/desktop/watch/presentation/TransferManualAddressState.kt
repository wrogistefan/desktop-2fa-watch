package org.desktop2fa.desktop.watch.presentation

import org.desktop2fa.desktop.watch.transfer.TransferSocketEndpoint
import org.desktop2fa.desktop.watch.transfer.TransferStartupIoFailure

/** Local draft only. Never resolves DNS, opens a socket or restores a receive attempt. */
internal data class TransferManualAddressState(
    val step: Step = Step.ADDRESS,
    val host: String = "",
    val port: String = "",
    val error: String? = null,
) {
    enum class Step { ADDRESS, PORT }
    override fun toString() = "TransferManualAddressState(redacted)"

    fun edit(value: String): TransferManualAddressState = when (step) {
        Step.ADDRESS -> if (value.length > 15) copy(host = "", error = ADDRESS_ERROR)
            else copy(host = value, error = null)
        Step.PORT -> if (value.length > 5) copy(port = "", error = PORT_ERROR)
            else copy(port = value, error = null)
    }

    fun next(): TransferManualAddressState = if (step == Step.ADDRESS) {
        if (parse(1) != null) copy(step = Step.PORT, error = null) else copy(error = ADDRESS_ERROR)
    } else this

    fun back() = copy(step = Step.ADDRESS, error = null)

    fun endpoint(): TransferSocketEndpoint? {
        if (step != Step.PORT || port.isEmpty() || port.length > 5 || port.any { it !in '0'..'9' }) return null
        return parse(port.toIntOrNull() ?: return null)
    }

    private fun parse(number: Int): TransferSocketEndpoint? = try {
        TransferSocketEndpoint.parse(host, number)
    } catch (_: TransferStartupIoFailure) { null }

    companion object {
        const val ADDRESS_ERROR = "Enter the numeric IPv4 address shown on Desktop."
        const val PORT_ERROR = "Enter a port from 1 to 65535."
    }
}
