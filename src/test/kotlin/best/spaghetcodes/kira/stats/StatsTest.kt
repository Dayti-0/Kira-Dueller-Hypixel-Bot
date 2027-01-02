package best.spaghetcodes.kira.stats

import best.spaghetcodes.kira.utils.Background
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StatsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun game(mode: String, won: Boolean, byBot: Boolean = true) =
        GameRecord(1_766_000_000_000, mode, won, 60_000, "Rival", byBot)

    @Test
    fun `a game counts for its mode, for the total and for the session`() {
        File(folder.root, "stats.json").writeText("""{"Global":{"wins":12,"losses":4},"OP":{"wins":2,"losses":1}}""")
        Stats.load(folder.root)
        val sessionBefore = Stats.session()

        Stats.record(game("OP", won = true))
        Stats.record(game("OP", won = false))
        Stats.record(game("Classic", won = true, byBot = false))

        assertEquals(WinLoss(13, 5), Stats.total())
        assertEquals(WinLoss(3, 2), Stats.total("OP"))
        assertEquals(sessionBefore.games + 2, Stats.session().games)
        // Les parties jouées sans le bot ne changent pas ses résultats
        assertEquals(WinLoss(1, 0), Stats.total(Stats.OWN_GAMES))
        assertEquals(WinLoss(), Stats.total("Classic"))
    }

    @Test
    fun `everything is written in the background`() {
        Stats.load(folder.root)
        Stats.record(game("Sumo", won = true))
        assertTrue(Background.flush())

        assertEquals(WinLoss(1, 0), StatsStore(File(folder.root, "stats.json")).load()["Sumo"])
        assertEquals("Sumo", MatchHistory(File(folder.root, "history.csv")).load().single().mode)
        assertEquals("Sumo", Stats.recentGames().last().mode)
    }

    @Test
    fun `games with a kit are kept longer, and survive a restart`() {
        Stats.load(folder.root)
        Stats.record(game("Blitz", won = true).copy(kit = "Rogue"))
        Stats.record(game("Blitz", won = true, byBot = false).copy(kit = "Archer"))
        repeat(600) { Stats.record(game("OP", won = true)) }
        assertTrue(Background.flush())
        assertEquals("Rogue", Stats.kitGames().last().kit)
        assertEquals("Rogue", MatchHistory(File(folder.root, "history.csv")).load().first().kit)
        assertEquals(500, Stats.recentGames().size)
    }

    @Test
    fun `rates are safe without any game`() {
        assertNull(WinLoss().winRate)
        assertEquals(0f, WinLoss().ratio)
        assertEquals(3f, WinLoss(3, 0).ratio)
        assertEquals(0.75f, WinLoss(3, 1).winRate)
    }
}
