package org.desktop2fa.desktop.watch.presentation

import org.junit.Assert.*
import org.junit.Test

class TransferManualAddressStateTest {
    @Test fun explicitPortAndSecondStepAreRequired() {
        val address = TransferManualAddressState().edit("192.0.2.1")
        assertNull(address.endpoint())
        val port = address.next()
        assertEquals(TransferManualAddressState.Step.PORT, port.step)
        assertNull(port.endpoint())
        for (number in listOf("1", "54321", "65535")) {
            val target = requireNotNull(port.edit(number).endpoint())
            assertEquals("192.0.2.1", target.address.address.hostAddress)
            assertEquals(number.toInt(), target.address.port)
        }
    }

    @Test fun invalidHostsNeverAdvanceOrResolveAsNames() {
        for (host in listOf("", "desktop", "example.test", "::1", "192.0.2.1:42", "http://a", " 192.0.2.1",
            "192.0.2.1 ", "192.00.2.1", "256.0.2.1", "0.0.0.0", "224.0.0.1", "255.255.255.255", "١٩٢.0.2.1")) {
            val state = TransferManualAddressState().edit(host).next()
            assertEquals(TransferManualAddressState.Step.ADDRESS, state.step)
            assertNotNull(state.error)
            assertNull(state.endpoint())
        }
    }

    @Test fun portMustBeBoundedAsciiDecimalInRange() {
        val state = TransferManualAddressState().edit("192.0.2.1").next()
        for (port in listOf("", "0", "65536", "-1", "+1", " 42", "42 ", "4.2", "1e3", "４２", "999999"))
            assertNull(state.edit(port).endpoint())
    }

    @Test fun overlongEditsClearRatherThanTruncateIntoAnotherTarget() {
        val address = TransferManualAddressState().edit("192.0.2.1").edit("192.0.2.1" + " ".repeat(50))
        assertEquals("", address.host)
        assertNotNull(address.error)
        assertNull(address.endpoint())
        val port = TransferManualAddressState().edit("192.0.2.1").next().edit("12345").edit("123456")
        assertEquals("", port.port)
        assertNotNull(port.error)
        assertNull(port.endpoint())
    }

    @Test fun backPreservesExplicitDraftButRequiresTheAddressStepAgain() {
        val state = TransferManualAddressState().edit("192.0.2.1").next().edit("54321")
        val back = state.back()
        assertEquals("192.0.2.1", back.host)
        assertEquals("54321", back.port)
        assertNull(back.endpoint())
        assertEquals(54321, back.next().endpoint()?.address?.port)
        assertEquals("TransferManualAddressState(redacted)", state.toString())
        assertEquals("TransferSocketEndpoint(redacted)", state.endpoint().toString())
    }
}
