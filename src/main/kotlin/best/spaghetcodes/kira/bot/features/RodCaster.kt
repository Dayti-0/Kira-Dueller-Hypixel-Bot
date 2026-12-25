package best.spaghetcodes.kira.bot.features

import best.spaghetcodes.kira.bot.player.Aim
import best.spaghetcodes.kira.bot.player.Inventory
import best.spaghetcodes.kira.bot.player.Mouse
import best.spaghetcodes.kira.utils.Clock
import best.spaghetcodes.kira.utils.RandomUtils
import best.spaghetcodes.kira.utils.Tasks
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

    private var castAt = 0L
    private var busyUntil = 0L
    private var bias = 1.0f
    private var isWatching = false
    private var hurtTimeAtCast = 0

    private var hits = 0
    private var misses = 0

    val isBusy: Boolean
        get() = Clock.now() < busyUntil

    val isReady: Boolean
        get() = Clock.now() - castAt >= (cooldownMs * bias).toLong()

    /** [holdMs] : temps minimal canne en main, le temps que l'hameçon arrive. */
    fun cast(opponent: EntityPlayer, holdMs: Int) {
        val now = Clock.now()
        Aim.leadsTarget = true
        Mouse.releaseRight()
        Mouse.rightClick(RandomUtils.randomIntInRange(70, 95))
        if (!Inventory.isHolding("rod")) Inventory.select("rod")

        val settle = RandomUtils.randomIntInRange(200, 260)
        castAt = now
        busyUntil = now + settle + 80
        isWatching = true
        hurtTimeAtCast = opponent.hurtTime

        Tasks.match.after(maxOf(holdMs + 20, settle)) {
            Inventory.select("sword")
            Aim.leadsTarget = false
        }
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
        val HIT_WINDOW_MS = 80L..420L
        const val MISS_AFTER_MS = 480L
    }
}
