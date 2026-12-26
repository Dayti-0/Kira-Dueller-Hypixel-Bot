package best.spaghetcodes.kira.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KiraLogTest {

    @Test
    fun `an error that repeats is written once but counted each time`() {
        val before = KiraLog.errorCount
        val cause = IllegalStateException("erreur voulue par le test")

        repeat(20) { KiraLog.error("Stratégie de test", cause) }

        assertEquals(20, KiraLog.errorCount - before)
        assertEquals(1, KiraLog.recent().count { "Stratégie de test" in it.message })
    }

    @Test
    fun `only the last lines are kept in memory`() {
        repeat(600) { KiraLog.debug("ligne $it") }

        val recent = KiraLog.recent()
        assertTrue(recent.size <= 250, "${recent.size} lignes")
        assertEquals("ligne 599", recent.last().message)
    }
}
