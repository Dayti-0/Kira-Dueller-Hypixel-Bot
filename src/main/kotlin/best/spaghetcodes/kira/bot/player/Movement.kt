package best.spaghetcodes.kira.bot.player

import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.utils.EntityUtils
import best.spaghetcodes.kira.utils.Extensions.rotateLeft
import best.spaghetcodes.kira.utils.Extensions.scale
import best.spaghetcodes.kira.utils.RandomUtils
import best.spaghetcodes.kira.utils.Task
import best.spaghetcodes.kira.utils.Tasks
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.util.Vec3

/** Déplacements du bot : touches tenues, sauts, relance du sprint et pas de côté. */
object Movement {

    private var wantsForward = false
    private var wTap: Task? = null
    private var hop: Task? = null

    private var randomStrafe: Task? = null
    private var randomStrafeMs = 0..0

    val isLeft: Boolean get() = Keys.isHeld(Key.LEFT)
    val isRight: Boolean get() = Keys.isHeld(Key.RIGHT)
    val isJumping: Boolean get() = Keys.isHeld(Key.JUMP)
    val isSprinting: Boolean get() = Keys.isHeld(Key.SPRINT)

    /** Pendant un [wTap], attend la fin du geste. */
    fun startForward() {
        wantsForward = true
        if (!wTap.isPending) Keys.press(Key.FORWARD)
    }

    fun stopForward() {
        wantsForward = false
        Keys.release(Key.FORWARD)
    }

    fun startBackward() = Keys.press(Key.BACK)
    fun stopBackward() = Keys.release(Key.BACK)
    fun startLeft() = Keys.press(Key.LEFT)
    fun stopLeft() = Keys.release(Key.LEFT)
    fun startRight() = Keys.press(Key.RIGHT)
    fun stopRight() = Keys.release(Key.RIGHT)
    fun startSprinting() = Keys.press(Key.SPRINT)
    fun stopSprinting() = Keys.release(Key.SPRINT)
    fun startSneaking() = Keys.press(Key.SNEAK)
    fun stopSneaking() = Keys.release(Key.SNEAK)

    /** Saute en continu. */
    fun startJumping() {
        hop?.cancel()
        Keys.press(Key.JUMP)
    }

    /** Arrête les sauts en continu. Un [singleJump] en cours va au bout. */
    fun stopJumping() {
        if (!hop.isPending) Keys.release(Key.JUMP)
    }

    fun singleJump(holdMs: Int) {
        hop?.cancel()
        Keys.press(Key.JUMP)
        hop = Tasks.match.after(holdMs, ::releaseJump)
    }

    /** Relâche tout de suite la touche, même au milieu d'un [singleJump]. */
    fun releaseJump() {
        hop?.cancel()
        Keys.release(Key.JUMP)
    }

    /**
     * Lâche « avancer » un court instant pour relancer le sprint, et donc le recul du prochain coup.
     * Sans [durationMs], ne lâche que le temps d'un tick du jeu.
     */
    fun wTap(durationMs: Int = 0) {
        wTap?.cancel()
        wantsForward = true
        Keys.release(Key.FORWARD)
        wTap = Tasks.match.after(durationMs, ::endWTap)
    }

    /** Le jeu lit les touches une fois par tick : rappuyer avant qu'il ait vu celle-ci relâchée ne relancerait rien. */
    private fun endWTap() {
        val isSeenHeld = (mc.thePlayer?.movementInput?.moveForward ?: 0f) > 0f
        if (isSeenHeld) wTap = Tasks.match.after(0, ::endWTap) else if (wantsForward) Keys.press(Key.FORWARD)
    }

    fun clearLeftRight() {
        stopLeft()
        stopRight()
    }

    /** Direction dans laquelle les touches enfoncées emmènent le joueur, ou null s'il ne va nulle part. */
    fun direction(player: EntityPlayer): Vec3? =
        direction(player, down(Key.FORWARD) - down(Key.BACK), down(Key.LEFT) - down(Key.RIGHT))

    /** La même chose pour d'autres touches : [forward] et [left] valent -1, 0 ou 1. */
    fun direction(player: EntityPlayer, forward: Int, left: Int): Vec3? {
        if (forward == 0 && left == 0) return null
        val look = EntityUtils.get2dLookVec(player)
        return look.scale(forward.toDouble()).add(look.rotateLeft(90.0).scale(left.toDouble())).normalize()
    }

    private fun down(key: Key): Int = if (Keys.isDown(key)) 1 else 0

    /** Relâche toutes les touches de déplacement. */
    fun clearAll() {
        stopForward()
        stopBackward()
        clearLeftRight()
        releaseJump()
        stopSprinting()
        stopSneaking()
    }

    /** Change de côté tout seul, à un intervalle tiré dans [minMs]..[maxMs]. */
    fun startRandomStrafe(minMs: Int, maxMs: Int) {
        randomStrafeMs = minMs..maxMs
        if (!randomStrafe.isPending) strafeAgain()
    }

    fun stopRandomStrafe() {
        val task = randomStrafe ?: return
        task.cancel()
        randomStrafe = null
        clearLeftRight()
    }

    private fun strafeAgain() {
        when {
            isLeft -> { stopLeft(); startRight() }
            isRight -> { stopRight(); startLeft() }
            RandomUtils.randomBool() -> startLeft()
            else -> startRight()
        }
        randomStrafe = Tasks.match.after(RandomUtils.randomIntInRange(randomStrafeMs.first, randomStrafeMs.last), ::strafeAgain)
    }

    private val Task?.isPending: Boolean
        get() = this != null && isPending
}
