package best.spaghetcodes.kira.bot.control

import best.spaghetcodes.kira.core.Settings

/** Décide quand le bot doit s'arrêter tout seul. Les compteurs partent de sa mise en marche. */
class AutoStop(private val clock: () -> Long) {

    enum class Reason { GAMES, MINUTES, LOSING_STREAK }

    private var startedAt = 0L
    private var games = 0
    private var lossesInARow = 0

    fun onBotStarted() {
        startedAt = clock()
        games = 0
        lossesInARow = 0
    }

    /** À appeler à la fin de chaque partie. [won] vaut null si le résultat est inconnu. */
    fun onMatchEnded(won: Boolean?, settings: Settings): Reason? {
        games++
        when (won) {
            true -> lossesInARow = 0
            false -> lossesInARow++
            null -> {}
        }
        return when {
            settings.antiBug && lossesInARow >= MAX_LOSSES_IN_A_ROW -> Reason.LOSING_STREAK
            settings.disconnectAfterGames in 1..games -> Reason.GAMES
            else -> onWaiting(settings)
        }
    }

    /** À appeler entre deux parties : une limite de temps ne coupe jamais un combat. */
    fun onWaiting(settings: Settings): Reason? {
        val limit = settings.disconnectAfterMinutes
        return if (limit > 0 && clock() - startedAt >= limit * 60_000L) Reason.MINUTES else null
    }

    companion object {
        const val MAX_LOSSES_IN_A_ROW = 15
    }
}
