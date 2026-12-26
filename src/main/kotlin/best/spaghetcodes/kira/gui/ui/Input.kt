package best.spaghetcodes.kira.gui.ui

/** Une touche enfoncée. [code] est celui de LWJGL, [char] le caractère tapé s'il y en a un. */
class KeyPress(val code: Int, val char: Char, val isCtrlDown: Boolean = false, val isShiftDown: Boolean = false) {

    /** Vrai pour une lettre, un chiffre ou un signe qui s'écrit. Le « § » sert à Minecraft pour les couleurs. */
    val isPrintable: Boolean
        get() = char >= ' ' && char != '\u007F' && char != '§' && !isCtrlDown
}

/** Ce que le joueur a fait depuis l'image précédente. Les positions sont dans l'unité de l'interface. */
class Input {
    var mouseX = -1f
    var mouseY = -1f

    /** Bouton gauche tenu, puis enfoncé ou relâché depuis l'image précédente. */
    var isDown = false
        private set
    var isPressed = false
        private set
    var isReleased = false
        private set

    /** Crans de molette, positifs vers le haut. */
    var wheel = 0f

    val keys = ArrayList<KeyPress>()

    fun press() {
        isDown = true
        isPressed = true
    }

    fun release() {
        if (isDown) isReleased = true
        isDown = false
    }

    /** Le clic a été traité : personne d'autre ne doit le voir. */
    fun consumePress() {
        isPressed = false
    }

    /** L'écran se ferme : un bouton encore enfoncé ne doit pas l'être à la prochaine ouverture. */
    fun reset() {
        isDown = false
        endFrame()
    }

    fun endFrame() {
        isPressed = false
        isReleased = false
        wheel = 0f
        keys.clear()
    }
}
