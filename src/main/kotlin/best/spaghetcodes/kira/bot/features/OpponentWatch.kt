package best.spaghetcodes.kira.bot.features

import best.spaghetcodes.kira.utils.Clock
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemBow
import net.minecraft.item.ItemFishingRod
import kotlin.math.abs

/**
 * Observe l'adversaire d'un tick à l'autre : est-il arrêté, ralenti, que tient-il ?
 *
 * Les durées sont comptées en passages ; [update] est appelé deux fois par tick.
 *
 * @param stillStep déplacement par axe en dessous duquel il est considéré comme arrêté
 * @param slowStep déplacement total en dessous duquel il est considéré comme ralenti
 */
class OpponentWatch(
    private val stillStep: Double,
    private val stillCount: Int,
    private val slowStep: Double = 0.0,
    private val slowCount: Int = Int.MAX_VALUE
) {
    private var lastX = Double.NaN
    private var lastZ = Double.NaN
    private var slowFor = 0
    private var rodSeenAt = 0L

    /** Nombre de passages d'affilée sans bouger. */
    var stillFor = 0
        private set

    val isStill: Boolean
        get() = stillFor >= stillCount

    var holdsBow = false
        private set
    var isDrawingBow = false
        private set

    /** Il tient un arc, et il est arrêté ou ralenti comme quelqu'un qui vise. */
    val isAiming: Boolean
        get() = holdsBow && (isStill || slowFor >= slowCount)

    fun update(opponent: EntityPlayer) {
        val dx = if (lastX.isNaN()) 0.0 else abs(opponent.posX - lastX)
        val dz = if (lastZ.isNaN()) 0.0 else abs(opponent.posZ - lastZ)
        lastX = opponent.posX
        lastZ = opponent.posZ
        stillFor = if (dx < stillStep && dz < stillStep) stillFor + 1 else 0
        slowFor = if (dx + dz < slowStep) slowFor + 1 else 0

        val held = opponent.heldItem?.item
        holdsBow = held is ItemBow
        isDrawingBow = holdsBow && (opponent.isUsingItem || opponent.itemInUseCount > 0)
        if (held is ItemFishingRod) rodSeenAt = Clock.now()
    }

    fun usedRodWithin(ms: Long): Boolean = Clock.now() - rodSeenAt <= ms
}
