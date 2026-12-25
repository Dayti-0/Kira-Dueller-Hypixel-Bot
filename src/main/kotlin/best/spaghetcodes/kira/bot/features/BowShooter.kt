package best.spaghetcodes.kira.bot.features

import best.spaghetcodes.kira.bot.player.Aim
import best.spaghetcodes.kira.bot.player.Inventory
import best.spaghetcodes.kira.bot.player.Mouse
import best.spaghetcodes.kira.utils.RandomUtils
import best.spaghetcodes.kira.utils.Task
import best.spaghetcodes.kira.utils.Tasks

/** Bande l'arc jusqu'à pleine charge, tire, puis reprend l'épée. */
class BowShooter(private val holdMs: IntRange = 1150..1300) {

    private var shot: Task? = null
    private var onDone: () -> Unit = {}

    var isDrawing = false
        private set

    /** Nombre de tirs, y compris ceux relâchés trop tôt. */
    var shots = 0
        private set

    fun shoot(onDone: () -> Unit = {}) {
        if (Aim.leadsTarget) return
        this.onDone = onDone
        isDrawing = true
        Mouse.stopClicking()
        Aim.leadsTarget = true
        Inventory.select("bow")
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
        shots++
        Aim.leadsTarget = false
        Inventory.select("sword")
        onDone()
    }

    private companion object {
        const val RELEASE_MS = 100
    }
}
