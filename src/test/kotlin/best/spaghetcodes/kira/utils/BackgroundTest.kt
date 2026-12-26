package best.spaghetcodes.kira.utils

import java.util.Collections
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BackgroundTest {

    @Test
    fun `actions run in order on a thread that does not keep the game open`() {
        val log = Collections.synchronizedList(ArrayList<Int>())
        var isDaemon = false

        Background.run { isDaemon = Thread.currentThread().isDaemon }
        Background.run { error("erreur voulue par le test") }
        for (i in 1..50) Background.run { log += i }

        assertTrue(Background.flush())
        assertEquals((1..50).toList(), log.toList())
        assertTrue(isDaemon)
    }
}
