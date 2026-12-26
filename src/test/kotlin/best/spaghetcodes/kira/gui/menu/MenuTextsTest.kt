package best.spaghetcodes.kira.gui.menu

import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.bot.bots.playbook
import best.spaghetcodes.kira.gui.TestTexts
import best.spaghetcodes.kira.gui.render.Atlas
import best.spaghetcodes.kira.gui.render.Canvas
import best.spaghetcodes.kira.gui.ui.Theme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MenuTextsTest {

    private val learned = BotMode.values().flatMap { mode -> mode.playbook.params.specs.filterNot { it.isFixed }.map { it.key } }.distinct()

    @Test
    fun `every learned value has a name that fits on a small screen`() {
        val canvas = Canvas(Atlas()).apply { begin(854, 480, 1f) }
        for (language in TestTexts.LANGUAGES) {
            TestTexts.use(language)
            val tooLong = learned.map(ParamNames::of).filter { canvas.textWidth(it, Theme.LABEL) > 318f }
            assertEquals(emptyList(), tooLong, language)
        }
    }

    @Test
    fun `minimum and maximum share the same name`() {
        TestTexts.use("fr_FR")
        assertEquals("Temps entre deux flèches d'ouverture, min. (ms)", ParamNames.of("openSpacingMin"))
        assertEquals("Temps entre deux flèches d'ouverture, max. (ms)", ParamNames.of("openSpacingMax"))
        assertTrue(ParamNames.WITHOUT_PAIR.all { it in learned }, "un nom sans paire n'existe plus")
    }

    @Test
    fun `the trend starts once there are enough games`() {
        assertEquals(emptyList(), Trend.rollingWinRate(listOf(true, false), 3))
        assertEquals(listOf(2f / 3, 1f / 3, 1f / 3, 2f / 3), Trend.rollingWinRate(listOf(true, true, false, false, true, true), 3))
    }

    @Test
    fun `the search ignores accents, capitals and word order`() {
        assertTrue(Search("DELAI relance").matches("Délai avant la relance"))
        assertTrue(Search("relance délai").matches("Délai avant", "la relance"))
        assertFalse(Search("délai arc").matches("Délai avant la relance"))
        assertFalse(Search("   ").matches("Délai"))
    }
}
