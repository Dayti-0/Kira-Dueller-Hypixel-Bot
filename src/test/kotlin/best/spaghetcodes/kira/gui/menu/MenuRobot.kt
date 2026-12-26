package best.spaghetcodes.kira.gui.menu

import best.spaghetcodes.kira.gui.ReadableCanvas
import best.spaghetcodes.kira.gui.render.Atlas
import best.spaghetcodes.kira.gui.render.Box
import best.spaghetcodes.kira.gui.ui.Clipboard
import best.spaghetcodes.kira.gui.ui.KeyPress
import best.spaghetcodes.kira.gui.ui.Ui
import org.lwjgl.input.Keyboard

/** Se sert du menu comme un joueur : regarde l'écran, déplace la souris, clique et tape au clavier. */
class MenuRobot(
    val host: FakeHost, private val width: Int = 1000, private val height: Int = 640,
    private val scale: Float = 1f, atlas: Atlas = Atlas()
) {
    object MemoryClipboard : Clipboard {
        private var text = ""
        override fun read() = text
        override fun write(text: String) {
            this.text = text
        }
    }

    val canvas = ReadableCanvas(atlas)
    val ui = Ui(canvas, MemoryClipboard).apply { isAnimated = false }
    val window = MenuWindow(ui, host)
    private var now = 1_000L

    /** Les textes visibles sur la dernière image. */
    val screen: List<String>
        get() = canvas.texts.filter { it.isVisible }.map { it.text }

    init {
        frame(2)
    }

    fun frame(count: Int = 1, ms: Long = 16) = repeat(count) {
        now += ms
        ui.begin(width, height, scale, now)
        window.draw()
        ui.end()
    }

    fun open(page: String) {
        window.open(window.pages.first { it.id == page })
        frame(2)
    }

    /** Fait défiler la page jusqu'à voir [text], et donne sa place. Une liste ouverte passe avant ce qu'elle couvre. */
    fun find(text: String): Box {
        repeat(60) {
            canvas.texts.lastOrNull { it.isVisible && it.text == text }?.let { return it.area }
            moveTo(canvas.width - 60f, canvas.height / 2)
            ui.input.wheel = -1f
            frame(2)
        }
        throw AssertionError("« $text » n'est pas à l'écran : $screen")
    }

    fun moveTo(x: Float, y: Float) {
        ui.input.mouseX = x
        ui.input.mouseY = y
        frame()
    }

    fun press() {
        ui.input.press()
        frame()
    }

    fun release() {
        ui.input.release()
        frame(2)
    }

    fun click(x: Float, y: Float) {
        moveTo(x, y)
        press()
        release()
    }

    fun click(text: String) = find(text).let { click(it.centerX, it.centerY) }

    fun key(code: Int, char: Char = '\u0000', isCtrlDown: Boolean = false) {
        window.onKey(KeyPress(code, char, isCtrlDown))
        frame()
    }

    fun type(text: String) = text.forEach { key(Keyboard.KEY_NONE, it) }
}
