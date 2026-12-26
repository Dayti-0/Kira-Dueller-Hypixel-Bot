package best.spaghetcodes.kira.bot.player

import net.minecraft.entity.player.EntityPlayer
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * La marche d'un joueur, refaite tick par tick avec les règles du jeu, sur un sol plat de hauteur [ground] : dit
 * où mènent des touches avant de les enfoncer.
 *
 * @param yaw direction du regard, comme dans Minecraft : 0 vers les z croissants
 * @param walkSpeed vitesse de marche du joueur sans courir, 0,1 sans potion
 */
class Walk(
    x: Double, y: Double, z: Double, private val ground: Double,
    private var motionX: Double = 0.0, private var motionY: Double = 0.0, private var motionZ: Double = 0.0,
    yaw: Float = 0f, private val walkSpeed: Double = 0.1, private val isUsingItem: Boolean = false
) {

    /** Des touches tenues. [forward] et [left] valent -1, 0 ou 1. */
    class Input(val forward: Int, val left: Int, val jumps: Boolean)

    constructor(player: EntityPlayer, ground: Double) : this(
        player.posX, player.posY, player.posZ, ground, player.motionX, player.motionY, player.motionZ, player.rotationYaw,
        player.aiMoveSpeed / if (player.isSprinting) SPRINT_BONUS else 1.0, player.isUsingItem
    ) {
        isOnGround = player.onGround
    }

    var x = x
        private set
    var y = y
        private set
    var z = z
        private set

    private var isOnGround = y <= ground
    private val lookX = -sin(Math.toRadians(yaw.toDouble()))
    private val lookZ = cos(Math.toRadians(yaw.toDouble()))

    /** Avance d'un tick. */
    fun step(input: Input) {
        val isSprinting = input.forward > 0 && !isUsingItem
        if (input.jumps && isOnGround) {
            motionY = JUMP_SPEED
            if (isSprinting) {
                motionX += lookX * SPRINT_JUMP_PUSH
                motionZ += lookZ * SPRINT_JUMP_PUSH
            }
        }
        push(input, (if (isOnGround) walkSpeed else AIR_SPEED) * (if (isSprinting) SPRINT_BONUS else 1.0))

        // Le frottement dépend de l'endroit où le tick commence
        val drag = if (isOnGround) GROUND_DRAG else AIR_DRAG
        x += motionX
        y += motionY
        z += motionZ
        isOnGround = y <= ground
        if (isOnGround) {
            y = ground
            motionY = 0.0
        }
        motionX *= drag
        motionY = (motionY - GRAVITY) * FALL_DRAG
        motionZ *= drag
    }

    private fun push(input: Input, speed: Double) {
        val strength = KEY_STRENGTH * if (isUsingItem) USING_ITEM_PACE else 1.0
        val length = hypot(input.forward.toDouble(), input.left.toDouble()) * strength
        val scale = speed * strength / maxOf(1.0, length)
        motionX += (lookX * input.forward + lookZ * input.left) * scale
        motionZ += (lookZ * input.forward - lookX * input.left) * scale
    }

    private companion object {
        const val JUMP_SPEED = 0.42
        const val SPRINT_JUMP_PUSH = 0.2
        const val SPRINT_BONUS = 1.3
        const val AIR_SPEED = 0.02
        const val GRAVITY = 0.08
        const val FALL_DRAG = 0.98
        const val AIR_DRAG = 0.91

        /** Celui de presque tous les blocs. */
        const val GROUND_DRAG = 0.546
        const val KEY_STRENGTH = 0.98
        const val USING_ITEM_PACE = 0.2
    }
}
