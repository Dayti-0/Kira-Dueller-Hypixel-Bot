package best.spaghetcodes.kira.gui.render

import best.spaghetcodes.kira.gui.TestTexts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FontsTest {

    private val textFaces = FontFace.values().toList() - FontFace.ICONS

    @Test
    fun `every icon exists in the icon font`() {
        assertEquals(emptyList(), Icon.values().filter { FontFace.ICONS.font.glyph(it.char) == 0 })
    }

    @Test
    fun `every character of the texts exists in every font`() {
        val used = TestTexts.LANGUAGES.flatMap { TestTexts.read(it).filterKeys { key -> key.startsWith("kira.") }.values }
            .flatMap { it.toList() }.toSet() + "…«»·–−×".toList() + (' '..'~').toList()
        for (face in textFaces) {
            assertEquals(emptyList(), used.filter { face.font.glyph(it) == 0 }.map { "$it (${it.code})" }, face.name)
        }
    }

    @Test
    fun `player names can be written`() {
        val allowed = ('a'..'z') + ('A'..'Z') + ('0'..'9') + '_'
        for (face in textFaces) assertTrue(allowed.all { face.font.glyph(it) != 0 }, face.name)
    }

    @Test
    fun `a wider text is wider`() {
        val font = SizedFont(FontFace.REGULAR.font, 13f, Atlas())
        assertTrue(font.width("iiii") < font.width("MMMM"))
        assertEquals(font.width("Kira"), font.width("-Kira-", 1, 5), 0.001f)
        // Les paires comme « AV » sont rapprochées
        assertTrue(font.width("AV") < font.width("A") + font.width("V"))
    }
}
