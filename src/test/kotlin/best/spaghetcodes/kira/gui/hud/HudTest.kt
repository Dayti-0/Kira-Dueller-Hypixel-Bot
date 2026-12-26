package best.spaghetcodes.kira.gui.hud

import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.core.DefaultSettings
import best.spaghetcodes.kira.gui.ReadableCanvas
import best.spaghetcodes.kira.gui.TestTexts
import best.spaghetcodes.kira.gui.menu.MenuRobot
import best.spaghetcodes.kira.gui.render.Atlas
import best.spaghetcodes.kira.gui.render.ScreenScale
import best.spaghetcodes.kira.gui.ui.Ui
import best.spaghetcodes.kira.stats.WinLoss
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HudTest {

    private val settings = DefaultSettings()
    private val width = 1920
    private val height = 1080

    @BeforeTest
    fun useFrench() = TestTexts.use("fr_FR")

    private fun content(runningMs: Long, hasDetails: Boolean = true) =
        HudContent.of(true, BotMode.CLASSIC_V2, WinLoss(12, 8), runningMs, 16, hasDetails)

    @Test
    fun `the panel never leaves the screen`() {
        for (screenWidth in listOf(300f, 854f, 1536f)) for (x in listOf(-1f, 0f, 0.4f, 1f, 7f)) {
            settings.hudX = x
            settings.hudY = x
            val box = HudPanel.place(screenWidth, 480f, settings)
            assertTrue(box.x >= 0f && box.right <= screenWidth && box.y >= 0f && box.bottom <= 480f, "$x sur $screenWidth : $box")
        }
    }

    @Test
    fun `the panel stays where it is put`() {
        HudPanel.moveTo(200f, 90f, 1536f, 864f, settings)
        val box = HudPanel.place(1536f, 864f, settings)
        assertEquals(200f, box.x, 0.01f)
        assertEquals(90f, box.y, 0.01f)

        // Dans un coin, il y reste quand la fenêtre change de taille
        HudPanel.moveTo(5000f, 5000f, 1536f, 864f, settings)
        val small = HudPanel.place(854f, 480f, settings)
        assertEquals(854f - 6f, small.right, 0.01f)
        assertEquals(480f - 6f, small.bottom, 0.01f)
    }

    @Test
    fun `wins per hour wait until they mean something`() {
        fun pace(runningMs: Long) = content(runningMs).cells.first { it.label == "Par heure" }.value
        assertEquals("–", pace(4 * 60_000))
        assertEquals("24", pace(30 * 60_000))
    }

    @Test
    fun `every text fits in the panel`() {
        for (language in TestTexts.LANGUAGES) {
            TestTexts.use(language)
            val canvas = ReadableCanvas(Atlas())
            for (hasDetails in listOf(true, false)) {
                canvas.begin(width, height, 1.25f)
                settings.hudDetails = hasDetails
                val record = WinLoss(1234, 987)
                val content = HudContent.of(true, BotMode.CLASSIC_V2, record, 36_000_000, 19, hasDetails)
                val box = HudPanel.place(canvas.width, canvas.height, settings)
                HudPanel.draw(canvas, box, content)
                assertEquals(emptyList(), canvas.texts.filter { it.isCut }.map { it.text }, language)
                assertTrue(canvas.texts.all { it.area.x >= box.x && it.area.right <= box.right && it.area.bottom <= box.bottom }, language)
            }
        }
    }

    // --- Éditeur

    private inner class Editor {
        var isClosed = false
        val canvas = ReadableCanvas(Atlas())
        val ui = Ui(canvas, MenuRobot.MemoryClipboard).apply { isAnimated = false }
        val editor = HudEditor(ui, settings) { isClosed = true }
        private var now = 0L

        fun frame() {
            now += 16
            ui.begin(width, height, ScreenScale.of(width, height), now)
            editor.draw(width, height)
            ui.end()
        }

        fun moveTo(x: Float, y: Float) {
            ui.input.mouseX = x
            ui.input.mouseY = y
            frame()
        }

        fun drag(fromX: Float, fromY: Float, toX: Float, toY: Float) {
            moveTo(fromX, fromY)
            ui.input.press()
            frame()
            moveTo(toX, toY)
            ui.input.release()
            frame()
        }

        fun click(text: String) {
            frame()
            val area = canvas.texts.first { it.text == text }.area
            drag(area.centerX, area.centerY, area.centerX, area.centerY)
        }
    }

    @Test
    fun `the panel follows the mouse`() {
        Editor().drag(20f, 20f, 320f, 140f)
        val box = HudPanel.place(1536f, 864f, settings)
        assertEquals(306f, box.x, 0.5f)
        assertEquals(126f, box.y, 0.5f)
    }

    @Test
    fun `the panel snaps to the middle of the screen`() {
        // À quatre unités du milieu, il s'y place de lui-même
        Editor().drag(20f, 20f, 20f + 1536f / 2 - 93f - 6f + 4f, 140f)
        val box = HudPanel.place(1536f, 864f, settings)
        assertEquals(1536f / 2, box.centerX, 0.1f)
    }

    @Test
    fun `the wheel changes the size, within limits`() {
        val editor = Editor()
        fun wheel(notches: Float) {
            editor.moveTo(20f, 20f)
            editor.ui.input.wheel = notches
            editor.frame()
        }
        wheel(1f)
        assertEquals(1.1f, settings.hudScale, 0.001f)
        repeat(20) { wheel(1f) }
        assertEquals(2f, settings.hudScale)
        repeat(30) { wheel(-1f) }
        assertEquals(0.6f, settings.hudScale)
    }

    @Test
    fun `the editor resets the panel and closes`() {
        settings.hudX = 0.5f
        settings.hudScale = 1.6f
        val editor = Editor()
        editor.click("Réinitialiser")
        assertEquals(listOf(0f, 0f, 1f), listOf(settings.hudX, settings.hudY, settings.hudScale))
        assertFalse(editor.isClosed)
        editor.click("Terminé")
        assertTrue(editor.isClosed)
    }
}
