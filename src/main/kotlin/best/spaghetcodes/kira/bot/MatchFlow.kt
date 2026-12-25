package best.spaghetcodes.kira.bot

import best.spaghetcodes.kira.bot.chat.ChatEvent

/** Où en est le joueur. */
enum class Phase {
    /** Dans un lobby, ou en train de changer de serveur. */
    LOBBY,

    /** Dans une salle de duel, avant ou après le combat. */
    WAITING,

    PLAYING
}

/**
 * Suit le déroulement d'une partie à partir des lignes du chat.
 *
 * Ne dépend pas de Minecraft : chaque méthode renvoie ce qui vient de changer, ou null.
 */
class MatchFlow(private val clock: () -> Long) {

    sealed class Change {
        data class Started(val opponent: String?) : Change()

        /** L'adversaire était déjà annoncé, sans son nom. */
        data class OpponentNamed(val name: String) : Change()

        /** Combat terminé normalement, avec la durée affichée par Hypixel si elle est connue. */
        data class Ended(val durationMs: Long?) : Change()

        /** Le joueur a quitté la partie avant la fin. */
        object Aborted : Change()
    }

    var phase = Phase.LOBBY
        private set

    /** Les deux joueurs sont là : le duel va commencer, il ne faut plus chercher de partie. */
    var isRoomFull = false
        private set

    /** Titre du dernier récapitulatif, « Classic Duel » par exemple. */
    var summaryTitle: String? = null
        private set

    private var summaryOpenedAt: Long? = null
    private var resultKnownAt: Long? = null
    private var durationMs: Long? = null

    fun onChat(event: ChatEvent): Change? = when (event) {
        is ChatEvent.Joined -> {
            if (phase != Phase.PLAYING) phase = Phase.WAITING
            if (event.isFull) isRoomFull = true
            null
        }
        is ChatEvent.Left -> {
            isRoomFull = false
            null
        }
        is ChatEvent.MatchStarted -> start(event.opponent)
        is ChatEvent.SummaryOpened -> {
            summaryOpenedAt = clock()
            summaryTitle = event.title
            durationMs = event.durationMs
            null
        }
        is ChatEvent.SummaryStats -> if (isSummaryOpen(SUMMARY_WINDOW_MS)) end() else null
        else -> null
    }

    /** Le vainqueur est connu : la fin de la partie n'est plus qu'une question de secondes. */
    fun onResult() {
        if (phase == Phase.PLAYING && resultKnownAt == null) resultKnownAt = clock()
    }

    /**
     * Fins de secours, à appeler régulièrement : certains modes n'ont pas la ligne de précision au
     * corps à corps, et le récapitulatif peut changer de présentation.
     */
    fun onTick(): Change? {
        val isOver = isPast(summaryOpenedAt, SUMMARY_FALLBACK_MS) || isPast(resultKnownAt, RESULT_FALLBACK_MS)
        return if (isOver) end() else null
    }

    fun onWorldChange(): Change? {
        val aborted = phase == Phase.PLAYING
        phase = Phase.LOBBY
        isRoomFull = false
        forgetSummary()
        return if (aborted) Change.Aborted else null
    }

    private fun start(opponent: String?): Change? {
        if (phase == Phase.PLAYING) return opponent?.let { Change.OpponentNamed(it) }
        // Sans nom, ce n'est qu'une consigne : elle ne compte que si on attend vraiment un duel
        if (opponent == null && phase == Phase.LOBBY) return null
        phase = Phase.PLAYING
        isRoomFull = false
        summaryTitle = null
        forgetSummary()
        return Change.Started(opponent)
    }

    private fun end(): Change? {
        val duration = durationMs
        val wasPlaying = phase == Phase.PLAYING
        phase = Phase.WAITING
        isRoomFull = false
        forgetSummary()
        return if (wasPlaying) Change.Ended(duration) else null
    }

    private fun isSummaryOpen(windowMs: Long) = summaryOpenedAt?.let { clock() - it <= windowMs } == true

    private fun isPast(since: Long?, delayMs: Long) = since != null && clock() - since >= delayMs

    private fun forgetSummary() {
        summaryOpenedAt = null
        resultKnownAt = null
        durationMs = null
    }

    private companion object {
        const val SUMMARY_WINDOW_MS = 5_000L
        const val SUMMARY_FALLBACK_MS = 2_000L
        const val RESULT_FALLBACK_MS = 8_000L
    }
}
