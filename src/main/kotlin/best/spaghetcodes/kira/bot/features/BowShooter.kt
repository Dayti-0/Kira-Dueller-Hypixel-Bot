package best.spaghetcodes.kira.bot.features

import best.spaghetcodes.kira.bot.Script
import best.spaghetcodes.kira.bot.pause
import best.spaghetcodes.kira.bot.player.Aim
import best.spaghetcodes.kira.bot.player.Inventory
import best.spaghetcodes.kira.bot.player.Mouse
import best.spaghetcodes.kira.bot.player.Projectile
import best.spaghetcodes.kira.bot.waitUntil
import best.spaghetcodes.kira.utils.RandomUtils

/** Bande l'arc, attend d'être bien en face, tire, puis reprend l'épée. */
class BowShooter {

    private val gesture = Script()
    private var onDone: () -> Unit = {}

    var isDrawing = false
        private set

    /** L'arc est encore en main, corde tendue ou flèche tout juste partie. */
    val isBusy: Boolean
        get() = gesture.isRunning

    /** Bande l'arc pendant [holdMs] : il faut une seconde pour la pleine charge. */
    fun shoot(holdMs: IntRange = FULL_DRAW_MS, onDone: () -> Unit = {}) {
        if (isBusy || !Inventory.select("bow")) return
        this.onDone = onDone
        gesture.run {
            val hold = RandomUtils.randomIntInRange(holdMs)
            isDrawing = true
            Mouse.stopClicking()
            Aim.projectile = Projectile.arrow(hold)
            Mouse.rightClick(hold + EXTRA_AIM_MS)
            yield(hold.toLong())
            waitUntil(EXTRA_AIM_MS) { Aim.error <= AIM_TOLERANCE }
            Mouse.releaseRight()
            isDrawing = false
            pause(90..150)
            finish()
        }
    }

    /** L'adversaire est trop près : relâche tout de suite la corde et reprend l'épée. */
    fun cancel() {
        if (!isDrawing) return
        isDrawing = false
        Mouse.releaseRight()
        gesture.run {
            // La flèche part au tick suivant : changer d'objet avant l'annulerait
            yield(RELEASE_MS)
            finish()
        }
    }

    private fun finish() {
        Aim.projectile = null
        Inventory.select("sword")
        onDone()
    }

    private companion object {
        val FULL_DRAW_MS = 1030..1110
        const val EXTRA_AIM_MS = 200
        const val AIM_TOLERANCE = 1.5f
        const val RELEASE_MS = 100L
    }
}
