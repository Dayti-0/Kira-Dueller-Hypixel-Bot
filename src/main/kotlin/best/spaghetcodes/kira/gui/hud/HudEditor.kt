package best.spaghetcodes.kira.gui.hud

import best.spaghetcodes.kira.core.Settings
import best.spaghetcodes.kira.gui.render.Box
import best.spaghetcodes.kira.gui.render.Icon
import best.spaghetcodes.kira.gui.render.fade
import best.spaghetcodes.kira.gui.ui.ButtonKind
import best.spaghetcodes.kira.gui.ui.Theme
import best.spaghetcodes.kira.gui.ui.Ui
import best.spaghetcodes.kira.gui.ui.button
import best.spaghetcodes.kira.gui.ui.buttonWidth
import best.spaghetcodes.kira.utils.tr
import kotlin.math.abs
import kotlin.math.round

/**
 * Place l'affichage en jeu à la souris, et change sa taille à la molette. Il s'accroche aux bords et
 * au milieu de l'écran.
 *
 * Le panneau lui-même est dessiné à part, exactement comme en jeu : ici, il n'y a que ce qui l'entoure.
 */
class HudEditor(private val ui: Ui, private val settings: Settings, private val close: () -> Unit) {

    private var grabX = 0f
    private var grabY = 0f

    /** Lignes à montrer pendant qu'on tient le panneau, quand il s'y accroche. */
    private var guideX: Float? = null
    private var guideY: Float? = null

    fun draw(pixelWidth: Int, pixelHeight: Int) {
        val canvas = ui.canvas
        // Le panneau a sa propre échelle : ses positions sont converties dans celle de l'éditeur
        val ratio = HudPanel.scale(pixelWidth, pixelHeight, settings) / canvas.scale
        val width = canvas.width / ratio
        val height = canvas.height / ratio
        val panel = HudPanel.place(width, height, settings)
        val box = Box(panel.x * ratio, panel.y * ratio, panel.width * ratio, panel.height * ratio)

        toolbar()
        val touch = ui.touch("hud.panel", box)
        if (touch.isPressed) {
            grabX = ui.input.mouseX - box.x
            grabY = ui.input.mouseY - box.y
        }
        guideX = null
        guideY = null
        if (touch.isHeld) {
            val x = snap((ui.input.mouseX - grabX) / ratio, panel.width, width) { guideX = it * ratio }
            val y = snap((ui.input.mouseY - grabY) / ratio, panel.height, height) { guideY = it * ratio }
            HudPanel.moveTo(x, y, width, height, settings)
        }
        if (ui.input.wheel != 0f && ui.isHovered(box)) {
            settings.hudScale = (round(settings.hudScale * 10 + ui.input.wheel) / 10).coerceIn(MIN_SCALE, MAX_SCALE)
        }

        guideX?.let { canvas.rect(Box(it, 0f, 1f, canvas.height), Theme.ACCENT.fade(0.6f)) }
        guideY?.let { canvas.rect(Box(0f, it, canvas.width, 1f), Theme.ACCENT.fade(0.6f)) }
        val light = ui.animate("hud.light", touch.isHovered || touch.isHeld)
        canvas.outline(box.inset(-4f, -4f), 11f, Theme.ACCENT.fade(0.7f + 0.3f * light), thickness = 1.5f)
    }

    /** Position corrigée si le milieu du panneau passe près du milieu de l'écran. */
    private inline fun snap(position: Float, size: Float, screen: Float, onSnap: (Float) -> Unit): Float {
        val center = screen / 2
        if (abs(position + size / 2 - center) > SNAP_DISTANCE) return position
        onSnap(center)
        return center - size / 2
    }

    private fun toolbar() {
        val canvas = ui.canvas
        val help = tr("kira.hudEditor.help")
        val reset = tr("kira.hudEditor.reset")
        val done = tr("kira.hudEditor.done")
        val resetWidth = ui.buttonWidth(reset, Icon.RESET)
        val doneWidth = ui.buttonWidth(done, Icon.CHECK)
        val width = canvas.textWidth(help, Theme.LABEL) + resetWidth + doneWidth + 58f
        val bar = Box((canvas.width - width) / 2, canvas.height * 0.62f, width, 52f)
        canvas.glow(bar.moved(0f, 6f), Theme.RADIUS, 20f, 0xAA shl 24)
        canvas.roundRect(bar, Theme.RADIUS, Theme.POPUP)
        canvas.outline(bar, Theme.RADIUS, Theme.TRACK)
        canvas.text(help, bar.x + 18f, bar.centerY, Theme.LABEL, Theme.TEXT_SOFT)

        val doneBox = Box(bar.right - 10f - doneWidth, bar.centerY - 16f, doneWidth, 32f)
        val resetBox = Box(doneBox.x - 8f - resetWidth, doneBox.y, resetWidth, 32f)
        if (ui.button("hud.reset", resetBox, reset, Icon.RESET)) {
            settings.hudX = 0f
            settings.hudY = 0f
            settings.hudScale = 1f
        }
        if (ui.button("hud.done", doneBox, done, Icon.CHECK, ButtonKind.PRIMARY)) close()
    }

    private companion object {
        const val SNAP_DISTANCE = 8f
        const val MIN_SCALE = 0.6f
        const val MAX_SCALE = 2f
    }
}
