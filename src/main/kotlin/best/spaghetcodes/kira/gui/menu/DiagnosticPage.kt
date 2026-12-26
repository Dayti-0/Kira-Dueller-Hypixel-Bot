package best.spaghetcodes.kira.gui.menu

import best.spaghetcodes.kira.core.HealthCheck.State
import best.spaghetcodes.kira.core.KiraLog
import best.spaghetcodes.kira.gui.render.Box
import best.spaghetcodes.kira.gui.render.Icon
import best.spaghetcodes.kira.gui.ui.Theme
import best.spaghetcodes.kira.gui.ui.button
import best.spaghetcodes.kira.gui.ui.buttonWidth
import best.spaghetcodes.kira.utils.tr
import java.text.SimpleDateFormat
import java.util.Date

/** État du mod et derniers évènements : de quoi comprendre un problème, ou le signaler. */
class DiagnosticPage : Page("diagnostic", Icon.PULSE) {

    private val hour = SimpleDateFormat("HH:mm:ss")

    override fun draw(menu: MenuContext, column: Box, top: Float): Float {
        val ui = menu.ui
        val copy = tr("kira.diagnostic.copy")
        val folder = tr("kira.diagnostic.folder")
        val copyBox = Box(column.x, top, ui.buttonWidth(copy, Icon.COPY), 32f)
        val folderBox = Box(copyBox.right + 10f, top, ui.buttonWidth(folder, Icon.FOLDER), 32f)
        if (ui.button("diagnostic.copy", copyBox, copy, Icon.COPY)) {
            menu.host.copyReport()
            ui.toast(tr("kira.diagnostic.copied"))
        }
        if (ui.button("diagnostic.folder", folderBox, folder, Icon.FOLDER)) menu.host.openFolder()

        var y = heading(menu, column, top + 32f + SECTION_GAP, tr("kira.diagnostic.state"))
        y = checks(menu, column, y) + SECTION_GAP
        y = heading(menu, column, y, tr("kira.diagnostic.log"))
        return log(menu, column, y)
    }

    private fun checks(menu: MenuContext, column: Box, top: Float): Float {
        val canvas = menu.canvas
        val checks = menu.host.healthChecks
        val box = Box(column.x, top, column.width, checks.size * CHECK_HEIGHT)
        card(menu, box)
        checks.forEachIndexed { i, check ->
            val y = box.y + i * CHECK_HEIGHT + CHECK_HEIGHT / 2
            if (i > 0) canvas.rect(Box(box.x + 16f, y - CHECK_HEIGHT / 2, box.width - 32f, 1f), Theme.LINE)
            val (icon, color) = when (check.state) {
                State.OK -> Icon.CHECK_CIRCLE to Theme.WIN
                State.INFO -> Icon.INFO to Theme.TEXT_FAINT
                State.WARNING -> Icon.WARNING to Theme.WARNING
            }
            canvas.icon(icon, box.x + 25f, y, 16f, color)
            canvas.text(check.title, box.x + 44f, y, Theme.LABEL, Theme.TEXT, maxWidth = 180f)
            canvas.text(check.detail, box.x + 236f, y, Theme.BODY, Theme.TEXT_SOFT, maxWidth = box.width - 236f - 16f)
        }
        return box.bottom
    }

    private fun log(menu: MenuContext, column: Box, top: Float): Float {
        val canvas = menu.canvas
        val entries = KiraLog.recent().filter { it.level != KiraLog.Level.DEBUG }.takeLast(MAX_LINES).asReversed()
        val box = Box(column.x, top, column.width, if (entries.isEmpty()) 64f else entries.size * LINE_HEIGHT + 20f)
        card(menu, box)
        if (entries.isEmpty()) emptyMessage(menu, box, tr("kira.diagnostic.log.empty"))
        entries.forEachIndexed { i, entry ->
            val y = box.y + 10f + i * LINE_HEIGHT + LINE_HEIGHT / 2
            val color = when (entry.level) {
                KiraLog.Level.ERROR -> Theme.ACCENT
                KiraLog.Level.WARN -> Theme.WARNING
                else -> Theme.TRACK
            }
            canvas.circle(box.x + 20f, y, 3f, color)
            canvas.text(hour.format(Date(entry.time)), box.x + 34f, y, Theme.SMALL, Theme.TEXT_FAINT)
            canvas.text(entry.message, box.x + 96f, y, Theme.BODY, Theme.TEXT_SOFT, maxWidth = box.width - 112f)
        }
        return box.bottom
    }

    private companion object {
        const val CHECK_HEIGHT = 38f
        const val LINE_HEIGHT = 20f
        const val MAX_LINES = 40
    }
}
