package best.spaghetcodes.kira.core

import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketAddress

/**
 * Réserve certaines options aux simulations : une partie solo, ou un serveur du réseau privé.
 *
 * C'est la connexion ouverte qui compte, pas le nom du serveur. Dans le doute, la réponse est non.
 */
object Simulation {

    val isActive: Boolean
        get() {
            val player = mc.thePlayer ?: return false
            val network = player.sendQueue?.networkManager ?: return false
            return accepts(network.isLocalChannel, network.remoteAddress, listOf(mc.currentServerData?.serverIP, player.clientBrand))
        }

    /** @param names ce que le serveur dit être et l'adresse tapée : un relais local peut mener à Hypixel */
    fun accepts(isSinglePlayer: Boolean, address: SocketAddress?, names: List<String?>): Boolean {
        if (isSinglePlayer) return true
        if (names.any { it != null && it.contains("hypixel", ignoreCase = true) }) return false
        return (address as? InetSocketAddress)?.address?.let(::isPrivate) ?: false
    }

    private fun isPrivate(address: InetAddress): Boolean {
        if (address.isLoopbackAddress || address.isSiteLocalAddress || address.isLinkLocalAddress) return true
        val bytes = address.address.map { it.toInt() and 0xFF }
        return if (address is Inet6Address) {
            bytes[0] and 0xFE == 0xFC // fc00::/7
        } else {
            bytes[0] == 100 && bytes[1] in 64..127 // 100.64.0.0/10 : les VPN entre joueurs
        }
    }
}
