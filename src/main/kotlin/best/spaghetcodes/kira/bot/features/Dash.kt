package best.spaghetcodes.kira.bot.features

import best.spaghetcodes.kira.bot.player.Aim
import best.spaghetcodes.kira.bot.player.Movement
import best.spaghetcodes.kira.utils.Clock
import best.spaghetcodes.kira.utils.RandomUtils
import best.spaghetcodes.kira.utils.WorldUtils
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.util.MathHelper
import net.minecraft.util.Vec3
import kotlin.math.abs
import kotlin.math.atan2

/**
 * Se tourne vers une direction, y court et saute une fois.
 *
 * On ne va vite que là où l'on regarde : se décaler en gardant l'adversaire dans le viseur déplace deux fois
 * moins loin.
 */
class Dash {

    private var heading = 0f
    private var startedAt = 0L
    private var hasJumped = false
    private var hasTakenOff = false

    var isActive = false
        private set

    /** Remplace l'élan en cours, s'il y en a un. */
    fun start(player: EntityPlayer, direction: Vec3) {
        heading = Math.toDegrees(atan2(direction.zCoord, direction.xCoord)).toFloat() - 90f
        startedAt = Clock.now()
        hasJumped = false
        hasTakenOff = false
        isActive = true
        tick(player)
    }

    /** À appeler à chaque passage tant que l'élan dure. */
    fun tick(player: EntityPlayer) {
        val left = MathHelper.wrapAngleTo180_float(heading - player.rotationYaw)
        Aim.heldYaw = heading
        Movement.startForward()
        Movement.startSprinting()
        // Le pas de côté aide à partir, mais freinerait la course une fois tourné
        if (abs(left) > SIDESTEP_ANGLE) Strafe.towards(Side.left(left < 0)) else Strafe.stop()
        if (hasJumped && !player.onGround) hasTakenOff = true
        if (!hasJumped && abs(left) < JUMP_ANGLE && player.onGround) {
            hasJumped = true
            Movement.singleJump(RandomUtils.randomIntInRange(100, 150))
        }
    }

    /** Le saut est retombé, ou n'a pas pu se faire. */
    fun hasLanded(player: EntityPlayer): Boolean =
        player.onGround && (hasTakenOff || Clock.now() - startedAt > MAX_MS)

    /** Rend le regard et les touches à la stratégie. */
    fun stop() {
        if (!isActive) return
        isActive = false
        Aim.heldYaw = null
        Strafe.stop()
        Movement.stopForward()
    }

    companion object {
        private const val SIDESTEP_ANGLE = 40f
        private const val JUMP_ANGLE = 30f
        private const val MAX_MS = 1000L

        /** Un élan couvre un peu plus de quatre blocs. */
        private const val LENGTH = 4

        fun hasRoom(player: EntityPlayer, direction: Vec3): Boolean = WorldUtils.hasRoom(player, direction, LENGTH)
    }
}
