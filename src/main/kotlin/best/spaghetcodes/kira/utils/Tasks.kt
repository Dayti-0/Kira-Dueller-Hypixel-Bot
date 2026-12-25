package best.spaghetcodes.kira.utils

import best.spaghetcodes.kira.core.KiraLog

/**
 * Les files d'attente du mod, vidées sur le thread du jeu à chaque image et à chaque tick.
 *
 * Il y en a trois, selon ce qui doit les interrompre.
 */
object Tasks {

    /** Gestes en cours de partie : abandonnés à la fin du combat, au changement de monde et à l'arrêt du bot. */
    val match = queue()

    /** File d'attente, messages, reconnexion : abandonnés seulement à l'arrêt du bot. */
    val session = queue()

    /** Interface et tâches de fond : jamais abandonnés. */
    val client = queue()

    fun runDue() {
        client.runDue()
        session.runDue()
        match.runDue()
    }

    private fun queue() = TaskQueue(Clock::now) { KiraLog.error("Erreur dans une tâche différée", it) }
}
