package best.spaghetcodes.kira.bot.player

import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.utils.EntityUtils
import best.spaghetcodes.kira.utils.Extensions.getVelocity
import best.spaghetcodes.kira.utils.RandomUtils
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemBow
import net.minecraft.util.AxisAlignedBB
import net.minecraft.util.Vec3
import kotlin.math.hypot

/**
 * Saute les marches : un bloc plus haut que les genoux arrêterait le bot net.
 *
 * C'est le même réflexe dans tous les modes, à toutes les distances, et même quand l'adversaire n'est pas
 * encore visible. Un mur trop haut pour un saut ne le déclenche pas.
 */
object StepJump {

    /** À appeler à chaque demi-tick, une fois les touches choisies. */
    fun tick(player: EntityPlayer, opponent: EntityPlayer?) {
        if (!player.onGround || Movement.isJumping) return
        // Sauter en visant ferait partir la flèche trop haut ou trop bas
        if (player.isUsingItem && player.heldItem?.item is ItemBow) return
        val direction = Movement.direction(player) ?: return
        val speed = player.getVelocity().let { hypot(it.xCoord, it.zCoord) }
        val gap = distanceToStep(player, direction, TOUCHING + speed * RISE_TICKS) ?: return
        // L'adversaire est devant la marche : c'est lui qui arrête le bot
        if (opponent != null && EntityUtils.getDistanceNoY(player, opponent) < gap + OPPONENT_MARGIN) return
        Movement.singleJump(RandomUtils.randomIntInRange(150, 240))
    }

    /** Distance à parcourir avant de buter sur une marche, ou null s'il n'y en a pas à moins de [reach] blocs. */
    private fun distanceToStep(player: EntityPlayer, direction: Vec3, reach: Double): Double? {
        val body = player.entityBoundingBox
        var gap = 0.0
        while (gap < reach) {
            gap += PROBE
            val ahead = body.offset(direction.xCoord * gap, 0.0, direction.zCoord * gap)
            val top = topOfObstacle(player, ahead) ?: continue
            val rise = top - body.minY
            val isLowEnough = rise <= JUMP_HEIGHT
            val hasRoom = isFree(player, body.offset(0.0, rise, 0.0)) && isFree(player, ahead.offset(0.0, rise, 0.0))
            return if (isLowEnough && hasRoom) gap else null
        }
        return null
    }

    /** Haut de ce qui gêne un joueur à cet endroit. Ce qui arrive sous les genoux se monte sans sauter. */
    private fun topOfObstacle(player: EntityPlayer, body: AxisAlignedBB): Double? {
        val aboveKnees = AxisAlignedBB(body.minX, body.minY + KNEES, body.minZ, body.maxX, body.maxY, body.maxZ)
        return mc.theWorld.getCollidingBoundingBoxes(player, aboveKnees).maxOfOrNull { it.maxY }
    }

    private fun isFree(player: EntityPlayer, body: AxisAlignedBB): Boolean =
        mc.theWorld.getCollidingBoundingBoxes(player, body).isEmpty()

    private const val PROBE = 0.1

    /** Hauteur que le jeu fait monter tout seul à un joueur. */
    private const val KNEES = 0.6
    private const val JUMP_HEIGHT = 1.25

    /** Un saut met trois ticks à passer au-dessus d'un bloc. */
    private const val RISE_TICKS = 3
    private const val TOUCHING = 0.3
    private const val OPPONENT_MARGIN = 0.8
}
