package best.spaghetcodes.kira.bot.control

import kotlin.test.Test
import kotlin.test.assertEquals

class RetreatDetectorTest {

    private val retreat = RetreatDetector()

    /** Nombre de fuites repérées pendant que la distance passe d'une valeur à la suivante, 0,2 bloc par tick. */
    private fun go(vararg distances: Float, isEating: Boolean = false): Int {
        var alerts = 0
        for ((from, to) in distances.toList().zipWithNext()) {
            val steps = maxOf(1, (Math.abs(to - from) / 0.2f).toInt())
            for (step in 1..steps) {
                val isLeaving = to > from || isEating
                if (retreat.hasStarted(from + (to - from) * step / steps, isLeaving)) alerts++
            }
        }
        return alerts
    }

    @Test
    fun `an opponent who breaks away is noticed once`() {
        assertEquals(0, go(3f, 7.8f))
        assertEquals(1, go(7.8f, 10f))
        assertEquals(0, go(10f, 40f))
    }

    @Test
    fun `each new retreat counts, once they have come back to fight`() {
        assertEquals(1, go(3f, 12f))
        assertEquals(0, go(12f, 6f, 15f), "revenu à 6 blocs seulement")
        assertEquals(1, go(15f, 3f, 12f))
    }

    @Test
    fun `an opponent who eats while the bot catches up is still running away`() {
        assertEquals(0, go(3f, 7.9f))
        assertEquals(1, go(8.6f, 8f, isEating = true))
    }

    @Test
    fun `an opponent who has not fought yet is not running away`() {
        assertEquals(0, go(60f, 20f, 40f))
    }

    @Test
    fun `being knocked back is not a retreat`() {
        assertEquals(0, go(2f, 6f, 2f, 6.5f, 3f))
    }
}
