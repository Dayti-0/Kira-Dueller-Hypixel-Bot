package best.spaghetcodes.kira.gui

import best.spaghetcodes.kira.gui.render.Align
import best.spaghetcodes.kira.gui.render.Atlas
import best.spaghetcodes.kira.gui.render.Box
import best.spaghetcodes.kira.gui.render.Canvas
import best.spaghetcodes.kira.gui.render.TextStyle

/** Retient les textes dessinés et leur place : les tests peuvent lire l'écran et cliquer dessus. */
class ReadableCanvas(atlas: Atlas) : Canvas(atlas) {

    /** @property isCut la fin a été remplacée par « … », faute de place */
    class Shown(val text: String, val area: Box, val isVisible: Boolean, val isCut: Boolean)

    val texts = ArrayList<Shown>()
    private var isCut = false

    override fun begin(pixelWidth: Int, pixelHeight: Int, scale: Float) {
        super.begin(pixelWidth, pixelHeight, scale)
        texts.clear()
    }

    override fun text(text: String, x: Float, centerY: Float, style: TextStyle, color: Int, align: Align, maxWidth: Float) {
        isCut = false
        super.text(text, x, centerY, style, color, align, maxWidth)
        if (text.isEmpty()) return
        val width = minOf(textWidth(text, style), maxWidth)
        val left = when (align) {
            Align.LEFT -> x
            Align.CENTER -> x - width / 2
            Align.RIGHT -> x - width
        }
        val area = Box(left, centerY - style.size / 2, width, style.size)
        val clip = list.clip
        val isVisible = area.x * scale >= clip.left - 1 && area.right * scale <= clip.right + 1 &&
            area.y * scale >= clip.top && area.bottom * scale <= clip.bottom
        texts += Shown(text, area, isVisible, isCut)
    }

    override fun shorten(text: String, style: TextStyle, maxWidth: Float): String {
        isCut = true
        return super.shorten(text, style, maxWidth)
    }
}
