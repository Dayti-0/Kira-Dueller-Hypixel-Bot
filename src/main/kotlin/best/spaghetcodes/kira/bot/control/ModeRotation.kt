package best.spaghetcodes.kira.bot.control

import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.core.Settings

/**
 * Change de mode après un certain nombre de parties, ou quand un mode n'a pas d'adversaire.
 *
 * Chaque méthode renvoie le mode à lancer, ou null s'il n'y a rien à changer.
 */
class ModeRotation(private val clock: () -> Long) {

    enum class Reason { GAMES_PLAYED, NO_OPPONENT }

    data class Switch(val mode: BotMode, val reason: Reason)

    private var gamesPlayed = 0
    private var waitingSince: Long? = null

    /** Le bot est mis en marche : la rotation reprend au début si le mode choisi n'en fait pas partie. */
    fun onBotStarted(settings: Settings): BotMode? {
        reset()
        val sequence = activeSequence(settings) ?: return null
        return sequence.first().takeIf { settings.mode !in sequence }
    }

    fun onMatchStarted() {
        waitingSince = null
    }

    fun onMatchEnded(settings: Settings): Switch? {
        gamesPlayed++
        if (gamesPlayed < settings.modeRotationGames.coerceAtLeast(1)) return null
        return next(settings, Reason.GAMES_PLAYED)
    }

    /** À appeler régulièrement tant qu'aucun duel n'est en cours. */
    fun onWaiting(settings: Settings): Switch? {
        val since = waitingSince ?: clock().also { waitingSince = it }
        if (clock() - since < NO_OPPONENT_MS) return null
        waitingSince = null
        return next(settings, Reason.NO_OPPONENT)
    }

    /** Le joueur a choisi un autre mode lui-même. */
    fun reset() {
        gamesPlayed = 0
        waitingSince = null
    }

    private fun next(settings: Settings, reason: Reason): Switch? {
        gamesPlayed = 0
        val sequence = activeSequence(settings) ?: return null
        val next = sequence[(sequence.indexOf(settings.mode) + 1) % sequence.size]
        return if (next == settings.mode) null else Switch(next, reason)
    }

    private fun activeSequence(settings: Settings): List<BotMode>? =
        if (settings.enableModeRotation) settings.rotation.takeIf { it.isNotEmpty() } else null

    companion object {
        const val NO_OPPONENT_MS = 120_000L
    }
}
