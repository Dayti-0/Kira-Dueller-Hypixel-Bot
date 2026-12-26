package best.spaghetcodes.kira.bot.control

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReconnectPlanTest {

    private val plan = ReconnectPlan { min, _ -> min }

    @Test
    fun `attempts are more and more spaced out, then stop`() {
        val delays = generateSequence { plan.nextDelayMs(serverRestart = false) }.take(50).map { it / 1000 }.toList()

        assertEquals(listOf(5, 30, 30, 60, 60, 120, 120, 300, 300, 300), delays)
        assertNull(plan.nextDelayMs(serverRestart = false))
    }

    @Test
    fun `an announced restart is followed at once`() {
        assertEquals(400, plan.nextDelayMs(serverRestart = true))
        assertEquals(30_000, plan.nextDelayMs(serverRestart = true))
    }

    @Test
    fun `a stable connection resets the count`() {
        repeat(5) { plan.nextDelayMs(serverRestart = false) }
        plan.reset()
        assertEquals(5_000, plan.nextDelayMs(serverRestart = false))
    }

    @Test
    fun `a ban is recognised`() {
        assertTrue(ReconnectPlan.isBan("You are temporarily banned for 29d 23h 59m 58s from this server!"))
        assertTrue(ReconnectPlan.isBan("Vous êtes banni de ce serveur"))
        assertTrue(ReconnectPlan.isBan("You are currently blocked from logging in!"))
        assertFalse(ReconnectPlan.isBan("Timed out"))
    }
}
