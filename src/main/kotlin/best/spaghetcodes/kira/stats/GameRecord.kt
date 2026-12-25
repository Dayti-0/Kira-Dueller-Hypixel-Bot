package best.spaghetcodes.kira.stats

/**
 * Une partie terminée.
 *
 * @property mode nom du mode, « Classic » par exemple
 * @property byBot faux pour une partie jouée par le joueur lui-même
 */
data class GameRecord(
    val time: Long,
    val mode: String,
    val won: Boolean,
    val durationMs: Long? = null,
    val opponent: String? = null,
    val byBot: Boolean = true
)

/** Victoires et défaites d'une catégorie. Les noms des champs sont ceux de stats.json. */
data class WinLoss(val wins: Int = 0, val losses: Int = 0) {

    val games: Int
        get() = wins + losses

    /** Part de victoires entre 0 et 1, ou null sans partie. */
    val winRate: Float?
        get() = if (games == 0) null else wins.toFloat() / games

    /** Victoires par défaite. Sans défaite, c'est le nombre de victoires. */
    val ratio: Float
        get() = wins.toFloat() / losses.coerceAtLeast(1)

    fun plus(won: Boolean): WinLoss = if (won) copy(wins = wins + 1) else copy(losses = losses + 1)
}
