package best.spaghetcodes.kira.bot

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MatchTest {

    private val match = Match(BotMode.CLASSIC, startedAt = 0L)

    @Test
    fun `a hit extends one combo and breaks the other`() {
        match.hitLanded(100)
        match.hitLanded(600)
        assertEquals(2 to 0, match.combo to match.opponentCombo)

        match.hitTaken(900)
        assertEquals(0 to 1, match.combo to match.opponentCombo)
        assertEquals(2 to 1, match.hitsLanded to match.hitsTaken)
        assertEquals(600L to 900L, match.lastHitLandedAt to match.lastHitTakenAt)
    }

    @Test
    fun `moving apart ends the combo, not the count of hits`() {
        match.hitLanded(100)
        match.endOfTick(4.9f)
        assertEquals(1, match.combo)

        match.endOfTick(5.1f)
        assertEquals(0, match.combo)
        assertEquals(1, match.hitsLanded)
    }

    @Test
    fun `an easy win is worth more than a narrow one, and any win more than a loss`() {
        assertFalse(match.hasContact)
        assertEquals(0.85, match.score(won = true), 1e-9)

        repeat(9) { match.hitLanded(0) }
        match.hitTaken(0)
        val easyWin = match.score(won = true)
        val unluckyLoss = match.score(won = false)
        repeat(8) { match.hitTaken(0) }
        val narrowWin = match.score(won = true)

        assertTrue(match.hasContact)
        assertTrue(easyWin > narrowWin && narrowWin > unluckyLoss, "$easyWin, $narrowWin, $unluckyLoss")
        assertTrue(listOf(easyWin, narrowWin, unluckyLoss).all { it in 0.0..1.0 })
    }

    @Test
    fun `a mode is found by its name whatever the way it is written`() {
        assertEquals(BotMode.CLASSIC_V2, BotMode.byName("classic-v2"))
        assertEquals(BotMode.OP, BotMode.byName(" op "))
        assertNull(BotMode.byName("skywars"))
        assertNull(BotMode.byName(""))
    }
}
