package best.spaghetcodes.kira.core

import java.net.InetAddress
import java.net.InetSocketAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SimulationTest {

    private fun accepts(ip: String, vararg names: String?) =
        Simulation.accepts(false, InetSocketAddress(InetAddress.getByName(ip), 25565), names.toList())

    @Test
    fun `a single player world is accepted`() = assertTrue(Simulation.accepts(true, null, listOf(null, null)))

    @Test
    fun `private networks are accepted`() {
        val refused = listOf(
            "127.0.0.1", "::1", "10.1.2.3", "172.16.0.1", "172.31.255.254", "192.168.1.20",
            "169.254.3.4", "100.64.0.1", "100.127.255.254", "fe80::1", "fd12:3456::1"
        ).filterNot { accepts(it, "vanilla") }

        assertEquals(emptyList(), refused)
    }

    @Test
    fun `public servers are refused`() {
        val accepted = listOf(
            "8.8.8.8", "209.222.115.1", "172.15.0.1", "172.32.0.1", "192.169.0.1",
            "100.63.255.255", "100.128.0.1", "2606:4700::1111"
        ).filter { accepts(it, "vanilla") }

        assertEquals(emptyList(), accepted)
    }

    @Test
    fun `a local relay to Hypixel is refused`() {
        assertFalse(accepts("127.0.0.1", "localhost", "Hypixel BungeeCord (2024) <- vanilla"))
        assertFalse(accepts("127.0.0.1", "mc.hypixel.net", null))
    }

    @Test
    fun `an unknown address is refused`() {
        assertFalse(Simulation.accepts(false, null, emptyList()))
        assertFalse(Simulation.accepts(false, InetSocketAddress.createUnresolved("localhost", 25565), emptyList()))
    }
}
