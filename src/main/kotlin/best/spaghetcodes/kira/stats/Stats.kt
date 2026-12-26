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

    private lateinit var store: StatsStore
    private lateinit var history: MatchHistory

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
        store = StatsStore(File(folder, "stats.json"))
        history = MatchHistory(File(folder, "history.csv"))
        val saved = store.load()
        synchronized(this) {
            totals.clear()
            totals.putAll(saved)
        }
        Background.run {
            val past = history.load().takeLast(RECENT_CAPACITY)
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
        Background.run {
            store.save(snapshot)
            history.add(game)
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
