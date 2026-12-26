package best.spaghetcodes.kira.utils

import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TaskQueueTest {

    private var now = 0L
    private val errors = ArrayList<Exception>()
    private val queue = TaskQueue({ now }, errors::add)
    private val log = ArrayList<String>()

    private fun advanceTo(time: Long) {
        now = time
        queue.runDue()
    }

    @Test
    fun `an action runs once, not before its time`() {
        queue.after(100) { log += "a" }

        advanceTo(99)
        assertEquals(emptyList(), log)
        advanceTo(100)
        advanceTo(500)
        assertEquals(listOf("a"), log)
        assertEquals(0, queue.size)
    }

    @Test
    fun `actions run in the order of their deadline, then of their arrival`() {
        queue.after(50) { log += "b1" }
        queue.after(10) { log += "a" }
        queue.after(50) { log += "b2" }

        advanceTo(100)
        assertEquals(listOf("a", "b1", "b2"), log)
    }

    @Test
    fun `a negative delay means as soon as possible`() {
        queue.after(-20) { log += "a" }

        advanceTo(0)
        assertEquals(listOf("a"), log)
    }

    @Test
    fun `a cancelled action never runs`() {
        val task = queue.after(10) { log += "a" }
        assertTrue(task.isPending)
        task.cancel()

        advanceTo(100)
        assertFalse(task.isPending)
        assertEquals(emptyList(), log)
    }

    @Test
    fun `a repeated action goes on until it is cancelled, even after an error`() {
        var runs = 0
        val task = queue.every(10) {
            if (++runs == 2) error("erreur voulue par le test")
        }

        for (time in 10L..50L step 10) advanceTo(time)
        assertEquals(5, runs)
        assertEquals(1, errors.size)

        task.cancel()
        advanceTo(100)
        assertEquals(5, runs)
        assertFailsWith<IllegalArgumentException> { queue.every(0) {} }
    }

    @Test
    fun `an action added while running waits for the next pass`() {
        queue.post { log += "a"; queue.post { log += "b" } }

        queue.runDue()
        assertEquals(listOf("a"), log)
        queue.runDue()
        assertEquals(listOf("a", "b"), log)
    }

    @Test
    fun `clear also stops the rest of the current pass`() {
        queue.post { log += "a"; queue.clear() }
        queue.post { log += "b" }
        queue.after(50) { log += "c" }

        advanceTo(0)
        advanceTo(100)
        assertEquals(listOf("a"), log)
        assertEquals(0, queue.size)
    }

    @Test
    fun `actions can come from any thread`() {
        val start = CountDownLatch(1)
        val threads = (1..8).map {
            thread {
                start.await()
                repeat(500) { queue.post { log += "x" } }
            }
        }
        start.countDown()
        while (threads.any(Thread::isAlive)) queue.runDue()
        queue.runDue()

        assertEquals(4000, log.size)
        assertEquals(emptyList(), errors)
    }
}
