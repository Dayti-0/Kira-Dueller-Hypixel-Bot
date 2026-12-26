package best.spaghetcodes.kira.gui.menu

import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.bot.tuning.Tuner
import best.spaghetcodes.kira.gui.render.Align
import best.spaghetcodes.kira.gui.render.Box
import best.spaghetcodes.kira.gui.render.Icon
import best.spaghetcodes.kira.gui.settings.SettingsCatalog
import best.spaghetcodes.kira.gui.ui.ButtonKind
import best.spaghetcodes.kira.gui.ui.Theme
import best.spaghetcodes.kira.gui.ui.button
import best.spaghetcodes.kira.gui.ui.buttonWidth
import best.spaghetcodes.kira.gui.ui.dropdown
import best.spaghetcodes.kira.utils.Format
import best.spaghetcodes.kira.utils.tr
import kotlin.math.roundToInt

/** Ce que l'apprentissage a retenu : la visée à l'arc, puis les réglages de chaque mode. */
class LearningPage : Page("learning", Icon.BRAIN) {

    private var mode: BotMode? = null

    /** Le bouton « oublier » qui attend un second clic, et depuis quand. */
    private var askedReset: String? = null
    private var resetAskedAt = 0L

    override fun draw(menu: MenuContext, column: Box, top: Float): Float {
        var y = SettingRows.card(menu, column, top, listOf(SettingsCatalog.learning)) + SECTION_GAP
        y = bowAim(menu, column, y) + SECTION_GAP

        val modes = BotMode.values()
        val shown = mode ?: menu.settings.mode
        val tuner = menu.host.tuner(shown)
        menu.canvas.text(tr("kira.learning.mode"), column.x + 2f, y + 15f, Theme.HEADING, Theme.TEXT)
        val list = Box(column.right - 170f, y, 170f, 30f)
        menu.ui.dropdown("learning.mode", list, modes.map { it.displayName }, shown.ordinal) {
            mode = modes[it]
            askedReset = null
        }
        y += 30f + GAP

        val changes = tuner.changes()
        row(column, y, TILE_HEIGHT, 3) { i, box ->
            when (i) {
                0 -> tile(menu, box, tr("kira.learning.games"), tuner.games.toString(), Icon.BRAIN)
                1 -> tile(menu, box, tr("kira.stats.winRate"), Format.percent(tuner.winRate), Icon.CHART)
                else -> tile(menu, box, tr("kira.learning.confirmed"), changes.count { it.certainty >= CONFIRMED }.toString(), Icon.SLIDERS)
            }
        }
        y += TILE_HEIGHT + SECTION_GAP

        y = heading(menu, column, y, tr("kira.learning.changes"))
        y = changeList(menu, column, y, changes) + GAP
        y = explanation(menu, column, y, tr("kira.learning.info")) + GAP
        if (tuner.games == 0 && changes.isEmpty()) return y
        val box = Box(column.x, y, column.width, 32f)
        resetButton(menu, "learning.reset", tr("kira.learning.reset"), { Box(box.x, box.y, it, box.height) }, tuner::reset)
        return box.bottom
    }

    /** Où passent les flèches du bot, et de combien il corrige sa visée selon la distance. */
    private fun bowAim(menu: MenuContext, column: Box, top: Float): Float {
        val canvas = menu.canvas
        val bow = menu.host.bowAim
        canvas.text(tr("kira.learning.bow"), column.x + 2f, top + 15f, Theme.HEADING, Theme.TEXT)
        if (bow.arrows > 0) {
            val place = { width: Float -> Box(column.right - width, top, width, 30f) }
            resetButton(menu, "learning.bow.reset", tr("kira.learning.bow.reset"), place, bow::reset)
        }

        val box = Box(column.x, top + 30f + GAP, column.width, TILE_HEIGHT)
        card(menu, box)
        val figures = listOf(
            tr("kira.learning.bow.arrows") to bow.arrows.toString(),
            tr("kira.learning.bow.hits") to Format.percent(bow.hitRate)
        ) + BOW_DISTANCES.map { distance ->
            val height = if (bow.arrows == 0) null else bow.at(distance.toDouble()).height
            tr("kira.learning.bow.at", distance) to (height?.let(::centimeters) ?: "–")
        }
        row(Box(box.x + 16f, box.y, box.width - 32f, box.height), box.y, box.height, figures.size, gap = 8f) { i, cell ->
            val (label, value) = figures[i]
            canvas.text(label, cell.x, box.y + 22f, Theme.SMALL, Theme.TEXT_SOFT, maxWidth = cell.width)
            canvas.text(value, cell.x, box.y + 49f, Theme.NUMBER, Theme.TEXT, maxWidth = cell.width)
        }
        return explanation(menu, column, box.bottom + GAP, tr("kira.learning.bow.info"))
    }

    /** « +12 cm » : la visée est relevée d'autant. */
    private fun centimeters(blocks: Double): String {
        val value = (blocks * 100).roundToInt()
        return tr("kira.learning.bow.centimeters", if (value > 0) "+$value" else value.toString().replace('-', '\u2212'))
    }

    private fun explanation(menu: MenuContext, column: Box, top: Float, text: String): Float {
        var y = top
        for (line in menu.canvas.wrap(text, Theme.BODY, column.width - 4f)) {
            menu.canvas.text(line, column.x + 2f, y + 8f, Theme.BODY, Theme.TEXT_FAINT)
            y += 17f
        }
        return y
    }

    private fun changeList(menu: MenuContext, column: Box, top: Float, changes: List<Tuner.Change>): Float {
        val canvas = menu.canvas
        val shown = changes.take(MAX_CHANGES)
        val box = Box(column.x, top, column.width, if (shown.isEmpty()) 64f else 34f + shown.size * ROW_HEIGHT + 6f)
        card(menu, box)
        if (shown.isEmpty()) {
            emptyMessage(menu, box, tr("kira.learning.empty"))
            return box.bottom
        }
        val certaintyX = box.right - 18f
        val toX = certaintyX - 96f
        val fromX = toX - 84f
        for ((label, x) in listOf("kira.learning.from" to fromX, "kira.learning.to" to toX, "kira.learning.certainty" to certaintyX)) {
            canvas.text(tr(label), x, box.y + 20f, Theme.SMALL, Theme.TEXT_FAINT, Align.RIGHT)
        }
        shown.forEachIndexed { i, change ->
            val y = box.y + 34f + i * ROW_HEIGHT + ROW_HEIGHT / 2
            canvas.rect(Box(box.x + 16f, y - ROW_HEIGHT / 2, box.width - 32f, 1f), Theme.LINE)
            canvas.text(ParamNames.of(change.key), box.x + 18f, y, Theme.LABEL, Theme.TEXT, maxWidth = fromX - 58f - box.x - 18f)
            canvas.text(Format.number(change.from.toFloat(), 3), fromX, y, Theme.LABEL, Theme.TEXT_SOFT, Align.RIGHT)
            canvas.text(Format.number(change.to.toFloat(), 3), toX, y, Theme.LABEL, Theme.TEXT, Align.RIGHT)
            val color = if (change.certainty >= CONFIRMED) Theme.TEXT else Theme.TEXT_FAINT
            canvas.text(Format.percent(change.certainty.toFloat()), certaintyX, y, Theme.LABEL, color, Align.RIGHT)
        }
        return box.bottom
    }

    /** Bouton pour oublier, qui demande un second clic. [place] donne son cadre d'après sa largeur. */
    private fun resetButton(menu: MenuContext, id: String, text: String, place: (Float) -> Box, reset: () -> Unit) {
        val isAsked = askedReset == id && menu.ui.now - resetAskedAt < CONFIRM_MS
        val label = if (isAsked) tr("kira.learning.reset.confirm") else text
        val box = place(menu.ui.buttonWidth(label, Icon.TRASH))
        if (!menu.ui.button(id, box, label, Icon.TRASH, if (isAsked) ButtonKind.DANGER else ButtonKind.NORMAL)) return
        if (isAsked) {
            reset()
            askedReset = null
            menu.ui.toast(tr("kira.learning.reset.done"))
        } else {
            askedReset = id
            resetAskedAt = menu.ui.now
        }
    }

    private companion object {
        const val MAX_CHANGES = 12
        const val ROW_HEIGHT = 32f
        const val CONFIRM_MS = 4_000L
        val BOW_DISTANCES = listOf(10, 20, 30)

        /** En dessous, une valeur préférée l'est peut-être par chance. */
        const val CONFIRMED = 0.95
    }
}
