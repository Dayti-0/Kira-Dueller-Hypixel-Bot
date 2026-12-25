package best.spaghetcodes.kira.events

import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.utils.Tasks
import io.netty.channel.Channel
import io.netty.channel.ChannelHandlerContext
import io.netty.channel.SimpleChannelInboundHandler
import net.minecraft.client.entity.EntityPlayerSP
import net.minecraft.network.Packet
import net.minecraft.network.play.server.S19PacketEntityStatus
import net.minecraft.network.play.server.S45PacketTitle

/**
 * Lit au passage les deux paquets dont le mod a besoin et les transmet sur le thread du jeu :
 * une entité vient d'être blessée, ou un titre s'affiche.
 */
class PacketBridge(private val onHurt: (entityId: Int) -> Unit, private val onTitle: (text: String) -> Unit) {

    private var attachedTo: Channel? = null

    /** À appeler régulièrement : s'accroche à chaque nouvelle connexion, une seule fois. */
    fun attach(player: EntityPlayerSP) {
        val channel = player.sendQueue?.networkManager?.channel() ?: return
        if (channel === attachedTo) return
        val pipeline = channel.pipeline()
        if (pipeline.get(VANILLA_HANDLER) == null) return
        if (pipeline.get(NAME) == null) pipeline.addBefore(VANILLA_HANDLER, NAME, Reader())
        attachedTo = channel
    }

    private fun onGameThread(action: () -> Unit) {
        if (mc.isCallingFromMinecraftThread) action() else Tasks.client.post(action)
    }

    private inner class Reader : SimpleChannelInboundHandler<Packet<*>>(false) {
        override fun channelRead0(context: ChannelHandlerContext, packet: Packet<*>) {
            when (packet) {
                is S19PacketEntityStatus -> if (packet.opCode == HURT) onGameThread {
                    mc.theWorld?.let(packet::getEntity)?.let { onHurt(it.entityId) }
                }
                is S45PacketTitle -> packet.message?.unformattedText?.let { text -> onGameThread { onTitle(text) } }
            }
            context.fireChannelRead(packet)
        }
    }

    private companion object {
        const val NAME = "kira_packet_bridge"
        const val VANILLA_HANDLER = "packet_handler"
        const val HURT: Byte = 2
    }
}
