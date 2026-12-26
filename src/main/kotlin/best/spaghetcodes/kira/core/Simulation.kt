package best.spaghetcodes.kira.core

import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketAddress

/** L'activation est indépendante de l'adresse et du nom du serveur. */
object Simulation {

    /** Disponible en solo et en multijoueur dès que le joueur et sa connexion existent. */
    val isActive: Boolean
        get() = mc.thePlayer?.sendQueue?.networkManager != null

    /**
     * Filtre historique des parties solo et des réseaux privés.
     * Les appelants peuvent encore le consulter indépendamment de [isActive].
     */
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
