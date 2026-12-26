package best.spaghetcodes.kira.bot.features

import best.spaghetcodes.kira.bot.player.Aim
import best.spaghetcodes.kira.bot.player.Inventory
import best.spaghetcodes.kira.bot.player.Mouse
import best.spaghetcodes.kira.utils.RandomUtils
import best.spaghetcodes.kira.utils.Task
import best.spaghetcodes.kira.utils.Tasks

/** Bande l'arc, tire, puis reprend l'épée. */
class BowShooter {

    private var shot: Task? = null
    private var onDone: () -> Unit = {}

    var isDrawing = false
        private set

    /** Bande l'arc pendant [holdMs] : il faut une seconde pour la pleine charge. */
    fun shoot(holdMs: IntRange = FULL_DRAW_MS, onDone: () -> Unit = {}) {
        if (Aim.leadsTarget || !Inventory.select("bow")) return
        this.onDone = onDone
        isDrawing = true
        Mouse.stopClicking()
        Aim.leadsTarget = true
        val hold = RandomUtils.randomIntInRange(holdMs)
        Mouse.rightClick(hold)
        shot = Tasks.match.after(hold + RandomUtils.randomIntInRange(90, 150), ::finish)
    }

    /** L'adversaire est trop près : relâche tout de suite la corde et reprend l'épée. */
    fun cancel() {
        if (!isDrawing) return
        shot?.cancel()
        Mouse.releaseRight()
        // La flèche part au tick suivant : changer d'objet avant l'annulerait
        shot = Tasks.match.after(RELEASE_MS, ::finish)
        isDrawing = false
    }

    private fun finish() {
        isDrawing = false
        Aim.leadsTarget = false
        Inventory.select("sword")
        onDone()
    }

    private companion object {
        val FULL_DRAW_MS = 1150..1300
        const val RELEASE_MS = 100
    }
}
