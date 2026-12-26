package best.spaghetcodes.kira.bot.features

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StrafeTest {

    @Test
    fun `a face to face is stalled only when the distance stops changing`() {
        val moving = StallDetector(step = 0.1f, delayMs = 30)
        var distance = 5f
        repeat(20) {
            distance -= 0.2f
            assertFalse(moving.isStalled(distance))
            Thread.sleep(5)
        }

        val still = StallDetector(step = 0.1f, delayMs = 30)
        assertFalse(still.isStalled(3f))
        Thread.sleep(40)
        assertTrue(still.isStalled(3.05f))
        assertFalse(still.isStalled(3.05f), "une seule alerte par période")
    }

    @Test
    fun `sides have an opposite`() {
        assertEquals(listOf(Side.RIGHT, Side.LEFT), Side.values().map { it.opposite })
    }
}
