package best.spaghetcodes.kira.gametest

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.gui.ReadableCanvas
import best.spaghetcodes.kira.gui.menu.GameMenuHost
import best.spaghetcodes.kira.gui.menu.MenuWindow
import best.spaghetcodes.kira.gui.render.Atlas
import best.spaghetcodes.kira.gui.render.ScreenScale
import best.spaghetcodes.kira.gui.ui.Clipboard
import best.spaghetcodes.kira.gui.ui.Ui
import best.spaghetcodes.kira.utils.Clock

/** Une copie invisible du menu ouvert, dont on peut lire les textes : elle indique où cliquer dans le vrai. */
class MenuMirror {

    private object NoClipboard : Clipboard {
        override fun read() = ""
        override fun write(text: String) {}
    }

    private val canvas = ReadableCanvas(Atlas())
    private val ui = Ui(canvas, NoClipboard).also { it.isAnimated = false }
    private val window = MenuWindow(ui, GameMenuHost)

    /** Clique sur [text] dans le vrai menu, ouvert à la page [page]. */
    fun click(page: String, text: String) {
        if (window.page.id != page) window.open(window.pages.first { it.id == page })
        val scale = ScreenScale.of(mc.displayWidth, mc.displayHeight, Kira.settings.interfaceScale)
        repeat(2) {
            ui.begin(mc.displayWidth, mc.displayHeight, scale, Clock.now())
            window.draw()
            ui.end()
        }
        val shown = canvas.texts.lastOrNull { it.isVisible && it.text == text }
        checkNotNull(shown) { "« $text » n'est pas à l'écran : ${canvas.texts.map { it.text }}" }
        RealInput.click((shown.area.centerX * scale).toInt(), (shown.area.centerY * scale).toInt())
    }
}
