package best.spaghetcodes.kira.utils

import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.utils.Extensions.getVelocity
import best.spaghetcodes.kira.utils.Extensions.rotateLeft
import net.minecraft.entity.Entity
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.util.MathHelper
import net.minecraft.util.Vec3
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin

object EntityUtils {

    private const val MAX_TARGET_DISTANCE = 64.0f

    /** L'adversaire : [current] tant qu'il est encore là, sinon le premier autre joueur visible. */
    fun findOpponent(player: EntityPlayer, current: EntityPlayer?): EntityPlayer? {
        val players = mc.theWorld?.playerEntities ?: return null
        if (current != null && isTarget(player, current) && current in players) return current
        return players.firstOrNull { it !== player && it.displayName != player.displayName && isTarget(player, it) }
    }

    private fun isTarget(player: EntityPlayer, other: EntityPlayer): Boolean =
        player.isEntityAlive && other.isEntityAlive && !other.isInvisible &&
            player.getDistanceToEntity(other) <= MAX_TARGET_DISTANCE

    /** Écart entre le viseur et une orientation, en degrés. */
    fun crossHairDistance(yaw: Float, pitch: Float, player: EntityPlayer): Float {
        val yawGap = abs(player.rotationYaw - yaw)
        val pitchGap = abs(player.rotationPitch - pitch)
        return MathHelper.sqrt_float(yawGap * yawGap + pitchGap * pitchGap)
    }

    /** Distance sans tenir compte de la hauteur. */
    fun getDistanceNoY(player: Entity, target: Entity): Float {
        val dx = player.posX - target.posX
        val dz = player.posZ - target.posZ
        return MathHelper.sqrt_double(dx * dx + dz * dz).toFloat()
    }

    fun get2dLookVec(entity: Entity): Vec3 {
        val yaw = ((entity.rotationYaw + 90) * Math.PI) / 180
        return Vec3(cos(yaw), 0.0, sin(yaw))
    }

    /** Vrai si [target] se déplace vers la gauche, vu par [entity]. */
    fun entityMovingLeft(entity: Entity, target: Entity): Boolean =
        angleBetween(get2dLookVec(entity).rotateLeft(90.0), target.getVelocity()) > 90

    /** Vrai si [target] tourne le dos : il s'enfuit, ou regarde ailleurs. */
    fun entityFacingAway(entity: Entity, target: Entity): Boolean =
        angleBetween(get2dLookVec(entity), get2dLookVec(target)) in 20.0..70.0

    private fun angleBetween(a: Vec3, b: Vec3): Double =
        acos((a.xCoord * b.xCoord + a.zCoord * b.zCoord) / (a.lengthVector() * b.lengthVector())) * 180 / Math.PI
}
