package best.spaghetcodes.kira.bot.control

import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.bot.Phase
import best.spaghetcodes.kira.core.RequeueMode
import best.spaghetcodes.kira.core.Settings
import best.spaghetcodes.kira.utils.RandomUtils
import best.spaghetcodes.kira.utils.Task
import best.spaghetcodes.kira.utils.TaskQueue

/**
 * Lance les recherches de partie.
 *
 * Il n'y a jamais plus d'une demande en attente : une nouvelle remplace la précédente. Avant, une
 * erreur d'Hypixel pendant une relance pouvait envoyer deux commandes, et donc une autre erreur.
 */
class QueueController(
    private val tasks: TaskQueue,
    private val clock: () -> Long,
    private val game: Game
) {
    /** Ce dont la file d'attente a besoin dans le jeu. */
    interface Game {
        val phase: Phase
        val isRoomFull: Boolean
        val mode: BotMode
        val settings: Settings
        fun sendCommand(command: String)

        /** Clique deux fois avec la feuille de papier « rejouer ». Faux si elle n'est pas dans la barre. */
        fun usePaper(): Boolean
    }

    private var pending: Task? = null
    private var idleSince: Long? = null
    private var justSwitchedMode = false

    /**
     * Cherche une partie dans [delayMs] millisecondes.
     *
     * [byCommand] impose la commande, même si le réglage demande la feuille de papier.
     */
    fun request(delayMs: Int = 0, byCommand: Boolean = false) {
        idleSince = null
        schedule(delayMs) { join(byCommand) }
    }

    /** Change de mode : la feuille de papier relancerait l'ancien, il faut la commande. */
    fun requestNewMode(delayMs: Int) {
        justSwitchedMode = true
        request(delayMs, byCommand = true)
    }

    /** Hypixel a refusé la demande. Après un changement de mode, repasser par le lobby débloque la situation. */
    fun onRefused() {
        if (justSwitchedMode) {
            justSwitchedMode = false
            game.sendCommand("/hub")
            schedule(AFTER_HUB_MS) { sendPlayCommand() }
        } else {
            retryLater()
        }
    }

    fun retryLater() = request(RandomUtils.randomIntInRange(6000, 8000))

    fun onMatchStarted() {
        justSwitchedMode = false
        cancel()
    }

    fun cancel() {
        pending?.cancel()
        pending = null
        idleSince = null
    }

    /** À appeler régulièrement hors combat : relance la recherche si rien ne se passe. */
    fun onWaiting() {
        if (pending != null) return
        val since = idleSince ?: clock().also { idleSince = it }
        if (clock() - since > game.settings.rqNoGame * 1000L) request()
    }

    private fun join(byCommand: Boolean, secondTry: Boolean = false) {
        if (!canJoin()) return
        val afterMatch = game.phase == Phase.WAITING
        when {
            afterMatch && !byCommand && game.settings.requeue == RequeueMode.PAPER && game.usePaper() -> pending = null
            !afterMatch || byCommand || secondTry -> schedule(RandomUtils.randomIntInRange(100, 300), ::sendPlayCommand)
            // Juste après un duel, la feuille de papier met un instant à arriver
            else -> schedule(RandomUtils.randomIntInRange(1000, 1400)) { join(byCommand, secondTry = true) }
        }
    }

    private fun sendPlayCommand() {
        pending = null
        if (canJoin()) game.sendCommand(game.mode.queueCommand)
    }

    private fun canJoin() = game.phase != Phase.PLAYING && !game.isRoomFull

    private fun schedule(delayMs: Int, action: () -> Unit) {
        pending?.cancel()
        pending = tasks.after(delayMs, action)
    }

    private companion object {
        const val AFTER_HUB_MS = 10_000
    }
}
