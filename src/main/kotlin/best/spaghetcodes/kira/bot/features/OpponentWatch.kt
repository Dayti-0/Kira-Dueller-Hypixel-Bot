package best.spaghetcodes.kira.bot.features

import best.spaghetcodes.kira.bot.tuning.ParamValues
import best.spaghetcodes.kira.utils.Clock
import best.spaghetcodes.kira.utils.Extensions.getVelocity
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Items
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
    constructor(v: ParamValues) : this(
        v["stillFrameThreshold"], v["stillFramesNeeded"].toInt(), v["bowSlowThreshold"], v["bowSlowFramesNeeded"].toInt()
    )

    private var lastX = Double.NaN
    private var lastZ = Double.NaN
    private var slowFor = 0
    private var rodSeenAt = 0L

    private var busySince = 0L
    private var busySeenAt = 0L

    /** Nombre de passages d'affilée sans bouger. */
    var stillFor = 0
        private set

    val isStill: Boolean
        get() = stillFor >= stillCount

    var holdsBow = false
        private set
    var holdsRod = false
        private set
    var isDrawingBow = false
        private set

    /** Il tient un arc, et il est arrêté ou ralenti comme quelqu'un qui vise. */
    val isAiming: Boolean
        get() = holdsBow && (isStill || slowFor >= slowCount)

    /** Il mange, ou utilise un objet sans presque bouger, depuis assez longtemps pour en profiter. */
    var isBusy = false
        private set

    fun update(opponent: EntityPlayer) {
        val dx = if (lastX.isNaN()) 0.0 else abs(opponent.posX - lastX)
        val dz = if (lastZ.isNaN()) 0.0 else abs(opponent.posZ - lastZ)
        lastX = opponent.posX
        lastZ = opponent.posZ
        stillFor = if (dx < stillStep && dz < stillStep) stillFor + 1 else 0
        slowFor = if (dx + dz < slowStep) slowFor + 1 else 0

        val held = opponent.heldItem?.item
        val usesItem = opponent.isUsingItem || opponent.itemInUseCount > 0
        holdsBow = held is ItemBow
        holdsRod = held is ItemFishingRod
        isDrawingBow = holdsBow && usesItem
        if (holdsRod) rodSeenAt = Clock.now()

        val velocity = opponent.getVelocity()
        val isSlow = abs(velocity.xCoord) + abs(velocity.zCoord) <= 0.05
        updateBusy(usesItem && (isSlow || held === Items.golden_apple))
    }

    private fun updateBusy(looksBusy: Boolean) {
        val now = Clock.now()
        if (looksBusy) {
            if (busySince == 0L) busySince = now
            busySeenAt = now
            if (now - busySince >= BUSY_DELAY_MS) isBusy = true
        } else {
            busySince = 0L
            if (now - busySeenAt >= BUSY_DELAY_MS) isBusy = false
        }
    }

    fun usedRodWithin(ms: Long): Boolean = Clock.now() - rodSeenAt <= ms

    private companion object {
        /** Assez long pour ignorer les coups d'épée bloqués en rythme. */
        const val BUSY_DELAY_MS = 200L
    }
}
