package best.spaghetcodes.kira.bot.features

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FlaskThrowTest {

    private fun best(distance: Double, closing: Double) = FlaskThrow.best(distance, closing, backing = 0.12, delay = 4.0)

    @Test
    fun `an opponent who runs in takes the whole flask and the bot takes none`() {
        for (distance in 7..13) best(distance.toDouble(), closing = 0.28).let {
            assertTrue(it.onHim >= 0.6, "à $distance blocs, il en reçoit ${it.onHim}")
            assertTrue(it.onMe <= 0.1, "à $distance blocs, le bot en reçoit ${it.onMe}")
        }
    }

    @Test
    fun `an opponent who stands still is reached from six blocks`() {
        assertTrue(best(6.0, closing = 0.0).onHim >= 0.6)
    }

    @Test
    fun `a throw that cannot arrive is worth nothing`() {
        assertTrue(best(20.0, closing = 0.0).worth < 0.6)
        assertTrue(best(14.0, closing = -0.28).worth < 0.6)
    }

    @Test
    fun `right next to him the bot takes part of its own flask`() {
        assertTrue(best(2.5, closing = 0.0).onMe >= 0.2)
    }

    @Test
    fun `a longer flight is waited for longer`() {
        assertEquals(500, FlaskThrow.answerMs(20, 80) - FlaskThrow.answerMs(10, 80))
        assertEquals(200, FlaskThrow.answerMs(10, 280) - FlaskThrow.answerMs(10, 80))
        assertTrue(FlaskThrow.answerMs(17, 80) > 17 * 50 + 80)
    }

    @Test
    fun `running after a short throw leads the bot into its flask`() {
        // Repoussé par une flèche, l'adversaire n'est plus où la potion tombe : le bot, lui, y court
        val flask = best(7.0, closing = 0.2)
        assertTrue(FlaskThrow.onMeIfRushing(flask.pitch, 7.0, closing = -0.1, pace = 0.28) > 0.05)
        assertTrue(FlaskThrow.onMeIfRushing(best(13.0, closing = 0.28).pitch, 13.0, closing = 0.28, pace = 0.0) <= 0.05)
    }
}
