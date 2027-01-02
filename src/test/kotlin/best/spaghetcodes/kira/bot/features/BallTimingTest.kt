package best.spaghetcodes.kira.bot.features

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BallTimingTest {

    private fun isRight(distance: Float = 7f, hurtTime: Int = 0, speedAway: Double = -0.25, hasTurnedBack: Boolean = false) =
        BallTiming.isRight(distance, hurtTime, speedAway, hasTurnedBack)

    @Test
    fun `une boule part sur celui qui vient ou qui attend`() {
        assertTrue(isRight())
        assertTrue(isRight(speedAway = 0.0))
    }

    @Test
    fun `rien ne part au bout de l'épée ni de trop loin`() {
        assertFalse(isRight(distance = 4f))
        assertFalse(isRight(distance = 14f))
    }

    @Test
    fun `celui qui s'enfuit n'est pas repoussé, même s'il vient de recevoir un coup`() {
        assertFalse(isRight(speedAway = 0.25, hasTurnedBack = true))
        assertFalse(isRight(speedAway = 0.25, hasTurnedBack = false))
        assertFalse(isRight(speedAway = 0.25, hurtTime = 3, hasTurnedBack = true))
    }

    @Test
    fun `après un coup, la boule arrive quand il n'est plus protégé`() {
        assertFalse(isRight(distance = 5f, hurtTime = 9, speedAway = 0.3))
        assertTrue(isRight(distance = 5f, hurtTime = 5, speedAway = 0.3))
    }
}
