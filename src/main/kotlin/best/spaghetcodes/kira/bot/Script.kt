package best.spaghetcodes.kira.bot

import best.spaghetcodes.kira.utils.Clock
import best.spaghetcodes.kira.utils.RandomUtils
import best.spaghetcodes.kira.utils.Task
import best.spaghetcodes.kira.utils.TaskQueue
import best.spaghetcodes.kira.utils.Tasks

/**
 * Suite de gestes entrecoupée d'attentes, écrite de haut en bas :
 *
 *     script.run {
 *         Inventory.select("bow")
 *         pause(40..80)
 *         Mouse.rightClick(900)
 *         waitUntil(1000) { !player.isUsingItem }
 *     }
 *
 * Tout se passe sur le thread du jeu, et s'arrête de soi-même à la fin du combat.
 */
class Script(private val queue: TaskQueue = Tasks.match) {

    private var steps: Iterator<Long>? = null
    private var next: Task? = null

    val isRunning: Boolean
        get() = steps != null && next?.isCancelled != true

    /** Remplace le scénario en cours, s'il y en a un. Le début s'exécute tout de suite. */
    fun run(body: suspend ScriptScope.() -> Unit) {
        cancel()
        iterator(body).let {
            steps = it
            advance(it)
        }
    }

    /** Abandonne la suite. Les touches et l'objet en main restent tels quels. */
    fun cancel() {
        next?.cancel()
        next = null
        steps = null
    }

    private fun advance(current: Iterator<Long>) {
        var goesOn = false
        try {
            goesOn = current.hasNext()
        } finally {
            // Le scénario a pu se remplacer ou s'annuler lui-même en cours de route
            if (steps === current) {
                if (goesOn) next = queue.after(current.next()) { advance(current) } else cancel()
            }
        }
    }
}

/** Ce qu'on peut écrire dans un [Script] : chaque valeur produite est une attente en millisecondes. */
typealias ScriptScope = SequenceScope<Long>

/** Attend une durée tirée au hasard dans [ms]. */
suspend fun ScriptScope.pause(ms: IntRange) = yield(RandomUtils.randomIntInRange(ms).toLong())

/**
 * Attend que [condition] soit vraie, en la vérifiant à chaque image. Renvoie faux si elle ne l'est
 * toujours pas après [maxMs] millisecondes.
 */
suspend fun ScriptScope.waitUntil(maxMs: Int, condition: () -> Boolean): Boolean {
    val deadline = Clock.now() + maxMs
    while (!condition()) {
        if (Clock.now() >= deadline) return false
        yield(0L)
    }
    return true
}
