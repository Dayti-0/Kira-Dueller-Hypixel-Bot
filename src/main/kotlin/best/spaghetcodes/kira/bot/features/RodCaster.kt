package best.spaghetcodes.kira.bot.features

import best.spaghetcodes.kira.bot.Script
import best.spaghetcodes.kira.bot.pause
import best.spaghetcodes.kira.bot.player.Aim
import best.spaghetcodes.kira.bot.player.Inventory
import best.spaghetcodes.kira.bot.player.Mouse
import best.spaghetcodes.kira.bot.player.Projectile
import best.spaghetcodes.kira.utils.Clock
import best.spaghetcodes.kira.utils.RandomUtils
import net.minecraft.entity.player.EntityPlayer

/**
 * Lance la canne à pêche pour repousser l'adversaire, puis reprend l'épée.
 *
 * Quand les derniers lancers ont manqué leur cible, les suivants sont espacés ; quand ils touchent,
 * ils se rapprochent.
 *
 * @param cooldownMs temps minimal entre deux lancers
 * @param maxBias allongement maximal de ce temps après plusieurs échecs
 */
class RodCaster(private val cooldownMs: Int, private val maxBias: Float) {

    private val gesture = Script()
    private var castAt = 0L
    private var bias = 1.0f
    private var isWatching = false
    private var hurtTimeAtCast = 0

    private var hits = 0
    private var misses = 0

    val isBusy: Boolean
        get() = gesture.isRunning

    val isReady: Boolean
        get() = Clock.now() - castAt >= (cooldownMs * bias).toLong()

    fun cast(opponent: EntityPlayer) = gesture.run {
        Mouse.releaseRight()
        Inventory.select("rod")
        Aim.projectile = Projectile.FISHING_HOOK
        castAt = Clock.now()
        isWatching = true
        hurtTimeAtCast = opponent.hurtTime
        Mouse.rightClick(RandomUtils.randomIntInRange(70, 95))
        yield(CLICK_MS)
        Aim.projectile = null
        // Changer d'objet fait disparaître l'hameçon : on attend qu'il soit arrivé
        val flight = Aim.flightMs
        pause(flight..flight + 50)
        Inventory.select("sword")
    }

    /** À appeler à chaque passage : devine si le dernier lancer a touché. */
    fun watch(opponent: EntityPlayer) {
        if (!isWatching) return
        val elapsed = Clock.now() - castAt
        if (elapsed in HIT_WINDOW_MS && opponent.hurtTime > 0 && opponent.hurtTime != hurtTimeAtCast) {
            isWatching = false
            hits++
            bias = maxOf(0.85f, bias * 0.92f)
        } else if (elapsed > MISS_AFTER_MS) {
            isWatching = false
            misses++
            if (misses - hits >= 2) bias = minOf(maxBias, bias * 1.10f)
        }
    }

    private companion object {
        /** Le jeu ne lit les clics qu'une fois par tick. */
        const val CLICK_MS = 50L

        val HIT_WINDOW_MS = 80L..420L
        const val MISS_AFTER_MS = 480L
    }
}
