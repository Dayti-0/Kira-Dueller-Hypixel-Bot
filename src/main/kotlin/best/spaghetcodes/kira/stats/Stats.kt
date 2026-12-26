package best.spaghetcodes.kira.stats

import best.spaghetcodes.kira.utils.Background
import java.io.File

/** Résultats des parties : totaux, session en cours et historique. */
object Stats {

    /** Toutes les parties du bot. */
    const val GLOBAL = "Global"

    /** Les parties jouées sans le bot, comptées à part. */
    const val OWN_GAMES = "Manuel"

    private const val RECENT_CAPACITY = 500

    private class Files(folder: File) {
        val totals = StatsStore(File(folder, "stats.json"))
        val history = MatchHistory(File(folder, "history.csv"))
    }

    private lateinit var files: Files

    private val totals = HashMap<String, WinLoss>()
    private val session = HashMap<String, WinLoss>()
    private val games = ArrayDeque<GameRecord>()

    /** Heure de lancement du jeu : la session commence là. */
    var sessionStart = 0L
        private set

    /** Change à chaque partie : évite à l'interface de tout recalculer à chaque image. */
    @Volatile
    var version = 0
        private set

    fun load(folder: File) {
        sessionStart = System.currentTimeMillis()
        val files = Files(folder)
        this.files = files
        val saved = files.totals.load()
        synchronized(this) {
            totals.clear()
            totals.putAll(saved)
        }
        Background.run {
            val past = files.history.load().takeLast(RECENT_CAPACITY)
            synchronized(this) {
                // Une partie a pu se terminer pendant la lecture : elle est déjà à la fin de la liste
                past.asReversed().forEach { if (games.size < RECENT_CAPACITY) games.addFirst(it) }
                version++
            }
        }
    }

    fun record(game: GameRecord) {
        val snapshot = synchronized(this) {
            val categories = if (game.byBot) listOf(GLOBAL, game.mode) else listOf(OWN_GAMES)
            for (category in categories) {
                session[category] = (session[category] ?: WinLoss()).plus(game.won)
                totals[category] = (totals[category] ?: WinLoss()).plus(game.won)
            }
            if (games.size == RECENT_CAPACITY) games.removeFirst()
            games.addLast(game)
            version++
            HashMap(totals)
        }
        // Le dossier de maintenant, même s'il change avant que ce soit écrit
        val files = files
        Background.run {
            files.totals.save(snapshot)
            files.history.add(game)
        }
    }

    @Synchronized
    fun total(category: String = GLOBAL): WinLoss = totals[category] ?: WinLoss()

    @Synchronized
    fun session(category: String = GLOBAL): WinLoss = session[category] ?: WinLoss()

    /** Les parties connues, de la plus ancienne à la plus récente. */
    @Synchronized
    fun recentGames(): List<GameRecord> = games.toList()
}
