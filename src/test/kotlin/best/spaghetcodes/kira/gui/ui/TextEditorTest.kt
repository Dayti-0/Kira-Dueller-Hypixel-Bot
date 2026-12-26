package best.spaghetcodes.kira.gui.ui

import org.lwjgl.input.Keyboard
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TextEditorTest {

    private val clipboard = object : Clipboard {
        var text = ""
        override fun read() = text
        override fun write(text: String) {
            this.text = text
        }
    }

    private fun TextEditor.type(text: String) = text.forEach { onKey(KeyPress(Keyboard.KEY_NONE, it), clipboard) }

    private fun TextEditor.press(code: Int, isCtrlDown: Boolean = false, isShiftDown: Boolean = false) =
        onKey(KeyPress(code, '\u0000', isCtrlDown, isShiftDown), clipboard)

    private fun editing(text: String, maxLength: Int = 40) =
        TextEditor("test", text, maxLength).apply { moveTo(text.length, keepSelection = false) }

    @Test
    fun `everything is selected at first, so typing replaces it`() {
        val editor = TextEditor("test", "ancien", 40)
        editor.type("nouveau")
        assertEquals("nouveau", editor.text)
    }

    @Test
    fun `text goes where the caret is`() {
        val editor = editing("bon jeu")
        repeat(3) { editor.press(Keyboard.KEY_LEFT) }
        editor.type("petit ")
        assertEquals("bon petit jeu", editor.text)
        editor.press(Keyboard.KEY_HOME)
        editor.press(Keyboard.KEY_DELETE)
        editor.type("B")
        assertEquals("Bon petit jeu", editor.text)
    }

    @Test
    fun `Ctrl moves and erases by word`() {
        val editor = editing("un deux trois")
        editor.press(Keyboard.KEY_BACK, isCtrlDown = true)
        assertEquals("un deux ", editor.text)
        editor.press(Keyboard.KEY_LEFT, isCtrlDown = true)
        assertEquals(3, editor.caret)
        editor.press(Keyboard.KEY_DELETE, isCtrlDown = true)
        assertEquals("un ", editor.text)
    }

    @Test
    fun `a selection is copied, cut and replaced`() {
        val editor = editing("un deux")
        editor.press(Keyboard.KEY_LEFT, isCtrlDown = true, isShiftDown = true)
        editor.press(Keyboard.KEY_C, isCtrlDown = true)
        assertEquals("deux", clipboard.text)
        editor.type("trois")
        assertEquals("un trois", editor.text)
        editor.press(Keyboard.KEY_A, isCtrlDown = true)
        editor.press(Keyboard.KEY_X, isCtrlDown = true)
        assertEquals("", editor.text)
        assertEquals("un trois", clipboard.text)
    }

    @Test
    fun `an arrow leaves the selection on its side`() {
        val editor = editing("abc")
        editor.press(Keyboard.KEY_A, isCtrlDown = true)
        editor.press(Keyboard.KEY_LEFT)
        assertEquals(0, editor.caret)
        editor.press(Keyboard.KEY_A, isCtrlDown = true)
        editor.press(Keyboard.KEY_RIGHT)
        assertEquals(3, editor.caret)
        assertTrue(editor.selection.isEmpty())
    }

    @Test
    fun `the length is limited, even when pasting`() {
        val editor = editing("12345", maxLength = 8)
        clipboard.text = "abcdef"
        editor.press(Keyboard.KEY_V, isCtrlDown = true)
        assertEquals("12345abc", editor.text)
        editor.type("z")
        assertEquals("12345abc", editor.text)
    }

    @Test
    fun `characters that Minecraft refuses are left out`() {
        val editor = editing("")
        clipboard.text = "g§ag\nwp"
        editor.press(Keyboard.KEY_V, isCtrlDown = true)
        editor.type("§")
        assertEquals("gagwp", editor.text)
    }

    @Test
    fun `other keys are left to the menu`() {
        val editor = editing("abc")
        assertFalse(editor.press(Keyboard.KEY_F5))
        assertFalse(editor.press(Keyboard.KEY_S, isCtrlDown = true))
        editor.press(Keyboard.KEY_RETURN)
        assertTrue(editor.isFinished)
        assertEquals("abc", editor.text)
    }
}
