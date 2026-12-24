package best.spaghetcodes.kira.stats

import best.spaghetcodes.kira.kira
import java.io.File

object StatsManager {

    const val GLOBAL_CATEGORY = "Global"
    const val SESSION_CATEGORY = "Session"

    val MODE_CATEGORIES = listOf("Classic", "ClassicV2", "OP", "Combo", "Sumo", "Boxing", "Bow", "Blitz")
    val DISPLAY_CATEGORIES = listOf(GLOBAL_CATEGORY, SESSION_CATEGORY) + MODE_CATEGORIES

    data class StatsSnapshot(val wins: Int = 0, val losses: Int = 0) {
        val games: Int
            get() = wins + losses

        fun withResult(win: Boolean): StatsSnapshot {
            return if (win) copy(wins = wins + 1) else copy(losses = losses + 1)
        }
    }

    private val store = StatsStore(File(kira.kiraConfigDir, "stats.json"))
    private val history = MatchHistory(File(kira.kiraConfigDir, "history.csv"))

    private val globalStats: MutableMap<String, StatsSnapshot> = store.load().toMutableMap()
    private val sessionStats: MutableMap<String, StatsSnapshot> = mutableMapOf()

    private fun mutate(map: MutableMap<String, StatsSnapshot>, category: String, win: Boolean) {
        val current = map[category] ?: StatsSnapshot()
        map[category] = current.withResult(win)
    }

    fun recordResult(win: Boolean, category: String) {
        synchronized(this) {
            mutate(sessionStats, GLOBAL_CATEGORY, win)
            mutate(sessionStats, category, win)

            mutate(globalStats, GLOBAL_CATEGORY, win)
            mutate(globalStats, category, win)
            store.save(globalStats)
            history.add(win, category)
        }
    }

    fun getSessionStats(category: String): StatsSnapshot {
        return synchronized(this) { sessionStats[category] } ?: StatsSnapshot()
    }

    fun getGlobalStats(category: String): StatsSnapshot {
        return synchronized(this) { globalStats[category] } ?: StatsSnapshot()
    }

    fun getStatsForDisplay(category: String): StatsSnapshot {
        return when (category) {
            SESSION_CATEGORY -> getSessionStats(GLOBAL_CATEGORY)
            GLOBAL_CATEGORY -> getGlobalStats(GLOBAL_CATEGORY)
            else -> getGlobalStats(category)
        }
    }
}
