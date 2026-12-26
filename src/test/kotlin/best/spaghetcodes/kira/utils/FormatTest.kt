package best.spaghetcodes.kira.utils

import best.spaghetcodes.kira.gui.TestTexts
import kotlin.test.Test
import kotlin.test.assertEquals

class FormatTest {

    private fun texts(language: String): List<String> {
        TestTexts.use(language)
        val minute = 60_000L
        return listOf(
            Format.number(3.14159f, 2), Format.number(12f, 2), Format.number(1500f), Format.ratio(1.5f),
            Format.percent(0.625f), Format.percent(null),
            Format.duration(45_000), Format.duration(12 * minute), Format.duration(65 * minute), Format.clock(65_000),
            Format.ago(5_000), Format.ago(5 * minute), Format.ago(3 * 60 * minute), Format.ago(72 * 60 * minute),
            Format.games(1), Format.games(8)
        ).map { it.replace('\u00A0', ' ') }
    }

    @Test
    fun `numbers and durations follow the language of the game`() {
        assertEquals(
            listOf(
                "3,14", "12", "1500", "1,50", "63 %", "–", "45 s", "12 min", "1 h 05", "1:05",
                "À l'instant", "Il y a 5 min", "Il y a 3 h", "Il y a 3 j", "1 partie", "8 parties"
            ), texts("fr_FR")
        )
        assertEquals(
            listOf(
                "3.14", "12", "1500", "1.50", "63%", "–", "45 s", "12 min", "1 h 05", "1:05",
                "Just now", "5 min ago", "3 h ago", "3 d ago", "1 game", "8 games"
            ), texts("en_US")
        )
    }
}
