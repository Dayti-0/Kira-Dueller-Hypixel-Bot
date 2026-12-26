package best.spaghetcodes.kira.gui.hud

import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.core.Settings
import best.spaghetcodes.kira.gui.icon
import best.spaghetcodes.kira.gui.render.Align
import best.spaghetcodes.kira.gui.render.Box
import best.spaghetcodes.kira.gui.render.Canvas
import best.spaghetcodes.kira.gui.render.FontFace
import best.spaghetcodes.kira.gui.render.ScreenScale
import best.spaghetcodes.kira.gui.render.TextStyle
import best.spaghetcodes.kira.gui.ui.Theme
import best.spaghetcodes.kira.stats.WinLoss
import best.spaghetcodes.kira.utils.Format
import best.spaghetcodes.kira.utils.tr

/** Un chiffre et ce qu'il mesure. */
data class HudCell(val value: String, val label: String)

/** Tout ce qu'affiche le panneau : deux contenus égaux donnent la même image. */
data class HudContent(val isRunning: Boolean, val mode: BotMode, val time: String, val cells: List<HudCell>) {

    companion object {
        private const val HOUR_MS = 3_600_000f

        /** Avant, le nombre de victoires par heure n'a pas de sens. */
        private const val MIN_TIME_FOR_PACE_MS = 5 * 60_000L

        fun of(
            isRunning: Boolean, mode: BotMode, record: WinLoss, runningMs: Long, clicksPerSecond: Int, hasDetails: Boolean
        ): HudContent {
            val cells = arrayListOf(
                HudCell(record.wins.toString(), tr("kira.stats.wins")),
                HudCell(record.losses.toString(), tr("kira.stats.losses")),
                HudCell(Format.percent(record.winRate), tr("kira.hud.winRate"))
            )
            if (hasDetails) {
                val pace = if (runningMs < MIN_TIME_FOR_PACE_MS) "–" else Format.number(record.wins * HOUR_MS / runningMs)
                cells += HudCell(Format.ratio(record.ratio), tr("kira.hud.ratio"))
                cells += HudCell(pace, tr("kira.hud.winsPerHour"))
                cells += HudCell(clicksPerSecond.toString(), tr("kira.hud.clicks"))
            }
            return HudContent(isRunning, mode, Format.duration(runningMs), cells)
        }
    }
}

/** Le panneau affiché en jeu : l'état du bot et la session, trois chiffres par ligne. */
object HudPanel {

    private const val WIDTH = 186f
    private const val HEADER_HEIGHT = 27f
    private const val ROW_HEIGHT = 35f
    private const val BOTTOM = 4f
    private const val CELLS_PER_ROW = 3
    private const val SCREEN_MARGIN = 6f
    private const val BACKGROUND = 0xC20A0D16.toInt()
    private const val BORDER = 0x22FFFFFF

    private val VALUE = TextStyle(FontFace.SEMIBOLD, 14f)
    private val LABEL = TextStyle(FontFace.MEDIUM, 10f)

    /** Pixels par unité du panneau. */
    fun scale(pixelWidth: Int, pixelHeight: Int, settings: Settings): Float =
        ScreenScale.of(pixelWidth, pixelHeight) * settings.hudScale

    private fun height(hasDetails: Boolean) = HEADER_HEIGHT + (if (hasDetails) 2 else 1) * ROW_HEIGHT + BOTTOM

    /**
     * Place du panneau sur un écran de cette taille, dans ses propres unités. `hudX` et `hudY` partagent
     * l'espace libre : 0 à gauche ou en haut, 1 à droite ou en bas. Il ne sort donc jamais de l'écran.
     */
    fun place(width: Float, height: Float, settings: Settings): Box {
        val panelHeight = height(settings.hudDetails)
        return Box(
            SCREEN_MARGIN + settings.hudX.coerceIn(0f, 1f) * freeSpace(width, WIDTH),
            SCREEN_MARGIN + settings.hudY.coerceIn(0f, 1f) * freeSpace(height, panelHeight),
            WIDTH, panelHeight
        )
    }

    /** Déplace le panneau pour que son coin en haut à gauche soit à ce point, ou au plus près. */
    fun moveTo(x: Float, y: Float, width: Float, height: Float, settings: Settings) {
        settings.hudX = share(x, freeSpace(width, WIDTH))
        settings.hudY = share(y, freeSpace(height, height(settings.hudDetails)))
    }

    private fun freeSpace(screen: Float, panel: Float) = maxOf(0f, screen - panel - 2 * SCREEN_MARGIN)

    private fun share(position: Float, free: Float) = if (free == 0f) 0f else ((position - SCREEN_MARGIN) / free).coerceIn(0f, 1f)

    fun draw(canvas: Canvas, box: Box, content: HudContent) {
        canvas.roundRect(box, 9f, BACKGROUND)
        canvas.outline(box, 9f, BORDER)

        val headerY = box.y + HEADER_HEIGHT / 2 + 2f
        canvas.icon(content.mode.icon, box.x + 17f, headerY, 13f, if (content.isRunning) Theme.ACCENT else Theme.TEXT_FAINT)
        canvas.text(content.mode.displayName, box.x + 29f, headerY, Theme.SMALL, Theme.TEXT)
        val time = if (content.isRunning) content.time else tr("kira.status.stopped")
        canvas.text(time, box.right - 11f, headerY, Theme.SMALL, Theme.TEXT_SOFT, Align.RIGHT)

        val cellWidth = (box.width - 12f) / CELLS_PER_ROW
        content.cells.forEachIndexed { i, cell ->
            val centerX = box.x + 6f + (i % CELLS_PER_ROW + 0.5f) * cellWidth
            val y = box.y + HEADER_HEIGHT + i / CELLS_PER_ROW * ROW_HEIGHT
            canvas.text(cell.value, centerX, y + 11f, VALUE, Theme.TEXT, Align.CENTER, cellWidth)
            canvas.text(cell.label, centerX, y + 25f, LABEL, Theme.TEXT_SOFT, Align.CENTER, cellWidth - 2f)
        }
    }
}
