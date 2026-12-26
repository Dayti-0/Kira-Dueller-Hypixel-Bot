package best.spaghetcodes.kira.gui.menu

import best.spaghetcodes.kira.bot.player.CadenceCurve
import best.spaghetcodes.kira.bot.player.CadenceSettings
import best.spaghetcodes.kira.gui.render.Align
import best.spaghetcodes.kira.gui.render.Box
import best.spaghetcodes.kira.gui.render.fade
import best.spaghetcodes.kira.gui.settings.ValueUnit
import best.spaghetcodes.kira.gui.ui.Theme
import best.spaghetcodes.kira.utils.Format
import best.spaghetcodes.kira.utils.tr

/**
 * Aperçu de la cadence, calculé avec la même courbe que les vrais clics : la montée, un palier, puis une pause.
 *
 * La ligne suit la cible moyenne, et la bande va de la cadence minimum à la cadence maximum.
 */
object ClickCurve {

    const val HEIGHT = 118f

    private const val POINTS = 160
    private const val LEFT_LABELS = 28f
    private const val BOTTOM_LABELS = 22f

    fun draw(menu: MenuContext, box: Box) {
        val canvas = menu.canvas
        val settings = CadenceSettings.of(menu.settings)
        val attackMs = settings.accelMs + maxOf(100, settings.accelMs / 2)
        val totalMs = attackMs + settings.decelMs
        val plot = Box(box.x + LEFT_LABELS, box.y + 6f, box.width - LEFT_LABELS, box.height - BOTTOM_LABELS - 6f)

        fun yOf(cps: Float) = plot.bottom - cps / CadenceCurve.ENGINE_MAX_CPS * plot.height
        fun cps(ms: Float, target: Int) = CadenceCurve.previewCps(ms.toDouble(), attackMs, target, settings).toFloat()
        fun mean(ms: Float) = (cps(ms, settings.minCps) + cps(ms, settings.maxCps)) / 2

        for (value in 0..CadenceCurve.ENGINE_MAX_CPS step 10) {
            canvas.rect(Box(plot.x, yOf(value.toFloat()), plot.width, 1f), Theme.LINE)
            canvas.text(value.toString(), plot.x - 10f, yOf(value.toFloat()), Theme.SMALL, Theme.TEXT_FAINT, Align.RIGHT)
        }
        val pauseX = plot.x + plot.width * attackMs / totalMs
        canvas.rect(Box(pauseX, plot.y, 1f, plot.height), Theme.TRACK)

        val times = FloatArray(POINTS + 1) { totalMs.toFloat() * it / POINTS }
        val xs = FloatArray(times.size) { plot.x + plot.width * it / POINTS }
        val tops = FloatArray(times.size) { yOf(cps(times[it], settings.maxCps)) }
        val bottoms = FloatArray(times.size) { yOf(cps(times[it], settings.minCps)) }
        canvas.areaBetween(xs, tops, bottoms, Theme.ACCENT.fade(0.2f))
        canvas.line(xs, FloatArray(times.size) { yOf(mean(times[it])) }, 2f, Theme.ACCENT)

        timeLabels(menu, plot, box.bottom - 6f, pauseX, totalMs)
        if (menu.ui.isHovered(plot)) {
            val ms = ((menu.ui.input.mouseX - plot.x) / plot.width).coerceIn(0f, 1f) * totalMs
            val x = plot.x + plot.width * ms / totalMs
            canvas.rect(Box(x, plot.y, 1f, plot.height), Theme.TEXT_FAINT.fade(0.6f))
            canvas.circle(x, yOf(mean(ms)), 6f, Theme.CARD)
            canvas.circle(x, yOf(mean(ms)), 4f, Theme.ACCENT)
            menu.ui.tooltip(
                "${tr("kira.clickCurve.value", Format.number(mean(ms), 1))}\n${ValueUnit.MILLISECONDS.format(ms)}", isInstant = true
            )
        }
    }

    /** La pause peut commencer tout près d'un bord : son texte passe avant celui des extrémités. */
    private fun timeLabels(menu: MenuContext, plot: Box, centerY: Float, pauseX: Float, totalMs: Int) {
        val canvas = menu.canvas
        val start = ValueUnit.MILLISECONDS.format(0f)
        val pause = tr("kira.clickCurve.pause")
        val end = ValueUnit.MILLISECONDS.format(totalMs.toFloat())
        val gap = 10f
        val pauseWidth = canvas.textWidth(pause, Theme.SMALL)
        val pauseLeft = (pauseX - pauseWidth / 2).coerceIn(plot.x, plot.right - pauseWidth)

        fun label(text: String, x: Float) = canvas.text(text, x, centerY, Theme.SMALL, Theme.TEXT_FAINT)
        label(pause, pauseLeft)
        if (plot.x + canvas.textWidth(start, Theme.SMALL) + gap < pauseLeft) label(start, plot.x)
        val endLeft = plot.right - canvas.textWidth(end, Theme.SMALL)
        if (pauseLeft + pauseWidth + gap < endLeft) label(end, endLeft)
    }
}
