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

/** Ce que l'apprentissage a retenu pour chaque mode. */
class LearningPage : Page("learning", Icon.BRAIN) {

    private var mode: BotMode? = null

    /** Moment où « tout oublier » a été demandé une première fois : il faut confirmer. */
    private var resetAskedAt: Long? = null

    override fun draw(menu: MenuContext, column: Box, top: Float): Float {
        var y = SettingRows.card(menu, column, top, listOf(SettingsCatalog.learning)) + SECTION_GAP

        val modes = BotMode.values()
        val shown = mode ?: menu.settings.mode
        val tuner = menu.host.tuner(shown)
        menu.canvas.text(tr("kira.learning.mode"), column.x + 2f, y + 15f, Theme.HEADING, Theme.TEXT)
        val list = Box(column.right - 170f, y, 170f, 30f)
        menu.ui.dropdown("learning.mode", list, modes.map { it.displayName }, shown.ordinal) {
            mode = modes[it]
            resetAskedAt = null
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
        for (line in menu.canvas.wrap(tr("kira.learning.info"), Theme.BODY, column.width - 4f)) {
            menu.canvas.text(line, column.x + 2f, y + 8f, Theme.BODY, Theme.TEXT_FAINT)
            y += 17f
        }
        return resetButton(menu, column, y + GAP, tuner)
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
            canvas.text(ParamNames.of(change.key), box.x + 18f, y, Theme.LABEL, Theme.TEXT, maxWidth = fromX - 70f - box.x - 18f)
            canvas.text(Format.number(change.from.toFloat(), 3), fromX, y, Theme.LABEL, Theme.TEXT_SOFT, Align.RIGHT)
            canvas.text(Format.number(change.to.toFloat(), 3), toX, y, Theme.LABEL, Theme.TEXT, Align.RIGHT)
            val color = if (change.certainty >= CONFIRMED) Theme.TEXT else Theme.TEXT_FAINT
            canvas.text(Format.percent(change.certainty.toFloat()), certaintyX, y, Theme.LABEL, color, Align.RIGHT)
        }
        return box.bottom
    }

    private fun resetButton(menu: MenuContext, column: Box, top: Float, tuner: Tuner): Float {
        if (tuner.games == 0 && tuner.changes().isEmpty()) return top
        val isAsked = resetAskedAt?.let { menu.ui.now - it < CONFIRM_MS } == true
        val label = tr(if (isAsked) "kira.learning.reset.confirm" else "kira.learning.reset")
        val box = Box(column.x, top, menu.ui.buttonWidth(label, Icon.TRASH), 32f)
        if (menu.ui.button("learning.reset", box, label, Icon.TRASH, if (isAsked) ButtonKind.DANGER else ButtonKind.NORMAL)) {
            if (isAsked) {
                tuner.reset()
                resetAskedAt = null
                menu.ui.toast(tr("kira.learning.reset.done"))
            } else {
                resetAskedAt = menu.ui.now
            }
        }
        return box.bottom
    }

    private companion object {
        const val MAX_CHANGES = 12
        const val ROW_HEIGHT = 32f
        const val CONFIRM_MS = 4_000L

        /** En dessous, une valeur préférée l'est peut-être par chance. */
        const val CONFIRMED = 0.95
    }
}
