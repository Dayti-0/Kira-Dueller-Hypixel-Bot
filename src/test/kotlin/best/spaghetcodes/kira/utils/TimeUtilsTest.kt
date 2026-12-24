package best.spaghetcodes.kira.utils

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TimeUtilsTest {

    private fun CountDownLatch.reached() = await(5, TimeUnit.SECONDS)

    private fun waitUntil(condition: () -> Boolean): Boolean {
        val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (System.nanoTime() < end) {
            if (condition()) return true
            Thread.sleep(5)
        }
        return condition()
    }

    @Test
    fun `setTimeout calls the function once`() {
        val calls = AtomicInteger()
        val done = CountDownLatch(1)

        assertNotNull(TimeUtils.setTimeout({ calls.incrementAndGet(); done.countDown() }, 10))

        assertTrue(done.reached())
        Thread.sleep(50)
        assertEquals(1, calls.get())
    }

    @Test
    fun `setTimeout with a negative delay runs right away`() {
        val done = CountDownLatch(1)

        TimeUtils.setTimeout({ done.countDown() }, -20)

        assertTrue(done.reached())
    }

    @Test
    fun `setTimeout can be cancelled before it runs`() {
        val calls = AtomicInteger()

        TimeUtils.setTimeout({ calls.incrementAndGet() }, 100)?.cancel()

        Thread.sleep(200)
        assertEquals(0, calls.get())
    }

    @Test
    fun `setTimeout releases its thread once done, even after an error`() {
        val threads = java.util.Collections.synchronizedList(mutableListOf<Thread>())
        repeat(20) { i ->
            TimeUtils.setTimeout({
                threads.add(Thread.currentThread())
                if (i % 2 == 0) error("erreur voulue par le test")
            }, 1)
        }

        assertTrue(waitUntil { threads.size == 20 && threads.toList().none { it.isAlive } })
    }

    @Test
    fun `setInterval keeps going after an error and stops when cancelled`() {
        val calls = AtomicInteger()
        val done = CountDownLatch(3)
        val timer = TimeUtils.setInterval({
            done.countDown()
            if (calls.incrementAndGet() == 1) error("erreur voulue par le test")
        }, 0, 10)

        assertTrue(done.reached())
        timer!!.cancel()
        Thread.sleep(50)
        val afterCancel = calls.get()
        Thread.sleep(100)
        assertEquals(afterCancel, calls.get())
    }

    @Test
    fun `setInterval refuses an interval of zero`() {
        assertNull(TimeUtils.setInterval({}, 0, 0))
    }

    @Test
    fun `timers do not keep the game open`() {
        val daemon = java.util.concurrent.LinkedBlockingQueue<Boolean>()

        TimeUtils.setTimeout({ daemon.add(Thread.currentThread().isDaemon) }, 0)

        assertEquals(true, daemon.poll(5, TimeUnit.SECONDS))
    }
}
