package best.spaghetcodes.kira.bot

import best.spaghetcodes.kira.utils.TaskQueue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ScriptTest {

    private var now = 0L
    private val errors = ArrayList<Exception>()
    private val queue = TaskQueue({ now }, errors::add)
    private val script = Script(queue)
    private val log = ArrayList<String>()

    private fun advanceTo(time: Long) {
        now = time
        queue.runDue()
    }

    @Test
    fun `the first step runs at once, the others after their pause`() {
        script.run {
            log += "arc"
            yield(100L)
            log += "tir"
            yield(50L)
            log += "épée"
        }

        assertEquals(listOf("arc"), log)
        advanceTo(99)
        assertEquals(listOf("arc"), log)
        advanceTo(100)
        assertEquals(listOf("arc", "tir"), log)
        assertTrue(script.isRunning)
        advanceTo(150)
        assertEquals(listOf("arc", "tir", "épée"), log)
        assertFalse(script.isRunning)
    }

    @Test
    fun `a cancelled script never continues`() {
        script.run {
            yield(100L)
            log += "trop tard"
        }
        script.cancel()

        advanceTo(200)
        assertFalse(script.isRunning)
        assertEquals(emptyList(), log)
    }

    @Test
    fun `a new script replaces the previous one`() {
        script.run { yield(100L); log += "ancien" }
        script.run { yield(100L); log += "nouveau" }

        advanceTo(100)
        assertEquals(listOf("nouveau"), log)
    }

    @Test
    fun `a script can cancel itself or start another one`() {
        script.run {
            yield(10L)
            script.cancel()
            log += "fin de l'étape"
            yield(10L)
            log += "jamais"
        }
        advanceTo(10)
        advanceTo(20)
        assertEquals(listOf("fin de l'étape"), log)
        assertFalse(script.isRunning)

        script.run {
            yield(10L)
            script.run { yield(10L); log += "suite" }
        }
        advanceTo(30)
        assertTrue(script.isRunning)
        advanceTo(40)
        assertEquals("suite", log.last())
        assertFalse(script.isRunning)
    }

    @Test
    fun `clearing the queue ends the script`() {
        script.run { yield(100L); log += "jamais" }

        queue.clear()

        assertFalse(script.isRunning)
        advanceTo(200)
        assertEquals(emptyList(), log)
    }

    @Test
    fun `an error stops the script without blocking the next one`() {
        script.run { yield(10L); error("erreur voulue par le test") }
        advanceTo(10)

        assertEquals(1, errors.size)
        assertFalse(script.isRunning)
        script.run { log += "suivant" }
        assertEquals(listOf("suivant"), log)
    }
}
