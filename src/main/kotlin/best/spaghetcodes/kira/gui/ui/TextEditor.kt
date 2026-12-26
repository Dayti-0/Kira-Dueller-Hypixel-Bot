package best.spaghetcodes.kira.gui.ui

import org.lwjgl.input.Keyboard

/**
 * Texte en cours de modification : curseur, sélection et raccourcis habituels.
 *
 * @property onFinish reçoit le texte à la fin de la saisie, sauf si elle est annulée
 */
class TextEditor(val id: String, text: String, private val maxLength: Int, val onFinish: (String) -> Unit = {}) {

    var text = text
        private set

    /** Place du curseur, et autre bout de la sélection (au même endroit s'il n'y en a pas). */
    var caret = text.length
        private set
    var anchor = 0
        private set

    /** La touche Entrée a été enfoncée. */
    var isFinished = false
        private set

    /** Le champ s'est affiché et a reçu le clic de cette image. */
    var wasTouched = false

    val selection: IntRange
        get() = minOf(caret, anchor) until maxOf(caret, anchor)

    fun moveTo(position: Int, keepSelection: Boolean) {
        caret = position.coerceIn(0, text.length)
        if (!keepSelection) anchor = caret
    }

    /** Traite une touche. Faux si elle ne concerne pas la saisie. */
    fun onKey(key: KeyPress, clipboard: Clipboard): Boolean {
        when (key.code) {
            Keyboard.KEY_RETURN, Keyboard.KEY_NUMPADENTER -> isFinished = true
            Keyboard.KEY_LEFT -> moveTo(if (key.isCtrlDown) previousWord() else if (hasSelection(key)) selection.first else caret - 1, key.isShiftDown)
            Keyboard.KEY_RIGHT -> moveTo(if (key.isCtrlDown) nextWord() else if (hasSelection(key)) selection.last + 1 else caret + 1, key.isShiftDown)
            Keyboard.KEY_HOME -> moveTo(0, key.isShiftDown)
            Keyboard.KEY_END -> moveTo(text.length, key.isShiftDown)
            Keyboard.KEY_BACK -> erase(if (key.isCtrlDown) previousWord() else caret - 1)
            Keyboard.KEY_DELETE -> erase(if (key.isCtrlDown) nextWord() else caret + 1)
            else -> return onCharacter(key, clipboard)
        }
        return true
    }

    private fun onCharacter(key: KeyPress, clipboard: Clipboard): Boolean {
        when {
            key.isPrintable -> insert(key.char.toString())
            !key.isCtrlDown -> return false
            key.code == Keyboard.KEY_A -> { anchor = 0; caret = text.length }
            key.code == Keyboard.KEY_V -> insert(clipboard.read().filter { it >= ' ' && it != '§' })
            key.code == Keyboard.KEY_C || key.code == Keyboard.KEY_X -> {
                if (selection.isEmpty()) return true
                clipboard.write(text.substring(selection))
                if (key.code == Keyboard.KEY_X) insert("")
            }
            else -> return false
        }
        return true
    }

    private fun insert(added: String) {
        val room = maxLength - (text.length - selection.count())
        val kept = added.take(maxOf(0, room))
        val at = selection.first
        text = text.replaceRange(selection, kept)
        caret = at + kept.length
        anchor = caret
    }

    /** Efface la sélection, ou jusqu'à [to] s'il n'y en a pas. */
    private fun erase(to: Int) {
        if (selection.isEmpty()) anchor = to.coerceIn(0, text.length)
        insert("")
    }

    private fun hasSelection(key: KeyPress) = !key.isShiftDown && !selection.isEmpty()

    private fun previousWord(): Int {
        var at = caret
        while (at > 0 && text[at - 1] == ' ') at--
        while (at > 0 && text[at - 1] != ' ') at--
        return at
    }

    private fun nextWord(): Int {
        var at = caret
        while (at < text.length && text[at] != ' ') at++
        while (at < text.length && text[at] == ' ') at++
        return at
    }
}
