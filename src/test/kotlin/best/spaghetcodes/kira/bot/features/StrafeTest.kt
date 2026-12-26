package best.spaghetcodes.kira.bot.features

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StrafeTest {

    @Test
    fun `quick steps change sides, whatever the draw`() {
        val strafe = BurstStrafe(burstWindow = 5_000..5_000, burstFlip = 10..20, holdWindow = 5_000..5_000, burstChance = 100)
        val sides = HashSet<Side>()

        val end = System.nanoTime() + 300_000_000
        while (System.nanoTime() < end) {
            strafe.update()
            sides += strafe.side
            Thread.sleep(1)
        }

        assertEquals(setOf(Side.LEFT, Side.RIGHT), sides)
    }

    @Test
    fun `a held side does not move`() {
        val strafe = BurstStrafe(burstWindow = 10..20, burstFlip = 1..2, holdWindow = 60_000..60_000, burstChance = 0)
        strafe.update()
        val held = strafe.side

        repeat(50) {
            strafe.update()
            assertEquals(held, strafe.side)
            Thread.sleep(1)
        }
    }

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
        assertEquals(listOf(Side.RIGHT, Side.LEFT, Side.NONE), Side.values().map { it.opposite })
    }
}
