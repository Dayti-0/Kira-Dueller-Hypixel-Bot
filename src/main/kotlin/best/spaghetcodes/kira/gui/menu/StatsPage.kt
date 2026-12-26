package best.spaghetcodes.kira.gui.menu

import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.gui.icon
import best.spaghetcodes.kira.gui.render.Align
import best.spaghetcodes.kira.gui.render.Box
import best.spaghetcodes.kira.gui.render.Icon
import best.spaghetcodes.kira.gui.render.fade
import best.spaghetcodes.kira.gui.ui.Theme
import best.spaghetcodes.kira.gui.ui.dropdown
import best.spaghetcodes.kira.gui.ui.segmented
import best.spaghetcodes.kira.gui.ui.segmentedWidth
import best.spaghetcodes.kira.stats.GameRecord
import best.spaghetcodes.kira.stats.Stats
import best.spaghetcodes.kira.stats.WinLoss
import best.spaghetcodes.kira.utils.Format
import best.spaghetcodes.kira.utils.tr

/** Résultats des parties. La période et le mode choisis en haut s'appliquent à toute la page. */
class StatsPage : Page("stats", Icon.CHART) {

    private enum class Period { SESSION, TOTAL }

    private var period = Period.TOTAL

    /** Catégorie des statistiques : tout, un mode, ou les parties du joueur. */
    private var category = Stats.GLOBAL

    /** Ce qui est affiché, recalculé seulement quand une partie s'ajoute ou qu'un filtre change. */
    private class View(val key: Any, val games: List<GameRecord>, val trend: List<Float>)

    private var view: View? = null

    override fun draw(menu: MenuContext, column: Box, top: Float): Float {
        filters(menu, column, top)
        var y = top + 30f + 14f

        val view = currentView()
        val record = record(category)
        row(column, y, TILE_HEIGHT, 4) { i, box ->
            when (i) {
                0 -> tile(menu, box, tr("kira.stats.wins"), record.wins.toString(), Icon.TROPHY, Theme.WIN)
                1 -> tile(menu, box, tr("kira.stats.losses"), record.losses.toString(), Icon.SKULL)
                2 -> tile(menu, box, tr("kira.stats.winRate"), Format.percent(record.winRate), Icon.CHART)
                else -> tile(menu, box, tr("kira.stats.ratio"), Format.ratio(record.ratio), Icon.SWORD)
            }
        }
        y += TILE_HEIGHT + GAP

        trendCard(menu, Box(column.x, y, column.width, 204f), view)
        y += 204f + GAP

        if (category == Stats.GLOBAL) y = modeCard(menu, column, y) + SECTION_GAP else y += SECTION_GAP - GAP

        y = heading(menu, column, y, tr("kira.stats.history"))
        return history(menu, column, y, view.games)
    }

    private fun filters(menu: MenuContext, column: Box, top: Float) {
        val periods = Period.values().map { tr("kira.stats.period.${it.name.lowercase()}") }
        val choice = Box(column.x, top, menu.ui.segmentedWidth(periods), 30f)
        period = Period.values()[menu.ui.segmented("stats.period", choice, periods, period.ordinal)]

        val categories = listOf(Stats.GLOBAL) + BotMode.values().map { it.displayName } + Stats.OWN_GAMES
        val names = categories.map {
            when (it) {
                Stats.GLOBAL -> tr("kira.stats.allModes")
                Stats.OWN_GAMES -> tr("kira.stats.ownGames")
                else -> it
            }
        }
        val list = Box(choice.right + 10f, top, 170f, 30f)
        menu.ui.dropdown("stats.mode", list, names, categories.indexOf(category)) { category = categories[it] }
    }

    private fun record(category: String): WinLoss =
        if (period == Period.SESSION) Stats.session(category) else Stats.total(category)

    private fun currentView(): View {
        val key = Triple(Stats.version, period, category)
        view?.takeIf { it.key == key }?.let { return it }
        val games = Stats.recentGames().filter { game ->
            (period == Period.TOTAL || game.time >= Stats.sessionStart) && when (category) {
                Stats.GLOBAL -> game.byBot
                Stats.OWN_GAMES -> !game.byBot
                else -> game.byBot && game.mode == category
            }
        }
        return View(key, games, Trend.rollingWinRate(games.map { it.won }, TREND_WINDOW)).also { view = it }
    }

    /** Taux de victoire glissant : chaque point résume les vingt parties qui le précèdent. */
    private fun trendCard(menu: MenuContext, box: Box, view: View) {
        val canvas = menu.canvas
        card(menu, box)
        canvas.text(tr("kira.stats.trend"), box.x + 16f, box.y + 20f, Theme.LABEL, Theme.TEXT)
        canvas.text(tr("kira.stats.trend.info", TREND_WINDOW), box.x + 16f, box.y + 38f, Theme.SMALL, Theme.TEXT_FAINT)
        val values = view.trend
        if (values.size < 2) return emptyMessage(menu, Box(box.x, box.y + 40f, box.width, box.height - 40f), tr("kira.stats.trend.empty", TREND_WINDOW))

        val plot = Box(box.x + 64f, box.y + 60f, box.width - 64f - 66f, box.height - 60f - 22f)
        fun yOf(rate: Float) = plot.bottom - rate * plot.height
        for (rate in listOf(0f, 0.5f, 1f)) {
            val y = yOf(rate)
            canvas.rect(Box(plot.x, y, plot.width, 1f), if (rate == 0.5f) Theme.TRACK else Theme.LINE)
            canvas.text(Format.percent(rate), plot.x - 10f, y, Theme.SMALL, Theme.TEXT_FAINT, Align.RIGHT)
        }
        val xs = FloatArray(values.size) { plot.x + plot.width * it / (values.size - 1) }
        val ys = FloatArray(values.size) { yOf(values[it]) }
        canvas.areaBelow(xs, ys, plot, Theme.WIN.fade(0.3f), Theme.WIN.fade(0.02f))
        canvas.line(xs, ys, 2f, Theme.WIN)
        canvas.circle(xs.last(), ys.last(), 6f, Theme.CARD)
        canvas.circle(xs.last(), ys.last(), 4f, Theme.WIN)
        canvas.text(Format.percent(values.last()), xs.last() + 12f, ys.last(), Theme.LABEL, Theme.TEXT)

        if (menu.ui.isHovered(Box(plot.x - 8f, plot.y - 8f, plot.width + 16f, plot.height + 16f))) {
            val i = ((menu.ui.input.mouseX - plot.x) / plot.width * (values.size - 1) + 0.5f).toInt().coerceIn(values.indices)
            canvas.rect(Box(xs[i], plot.y, 1f, plot.height), Theme.TEXT_FAINT.fade(0.6f))
            canvas.circle(xs[i], ys[i], 6f, Theme.CARD)
            canvas.circle(xs[i], ys[i], 4f, Theme.WIN)
            val game = view.games[i + view.games.size - values.size]
            menu.ui.tooltip(
                "${Format.percent(values[i])}\n${game.mode} · ${tr(if (game.won) "kira.stats.win" else "kira.stats.loss")} · " +
                    Format.ago(System.currentTimeMillis() - game.time),
                isInstant = true
            )
        }
    }

    /** Taux de victoire de chaque mode, sur la même échelle. */
    private fun modeCard(menu: MenuContext, column: Box, top: Float): Float {
        val canvas = menu.canvas
        val rowHeight = 27f
        val modes = BotMode.values()
        val box = Box(column.x, top, column.width, 48f + modes.size * rowHeight + 8f)
        card(menu, box)
        canvas.text(tr("kira.stats.byMode"), box.x + 16f, box.y + 22f, Theme.LABEL, Theme.TEXT)
        modes.forEachIndexed { i, mode ->
            val record = record(mode.displayName)
            val y = box.y + 48f + i * rowHeight + rowHeight / 2 - 4f
            canvas.icon(mode.icon, box.x + 25f, y, 15f, Theme.TEXT_FAINT)
            canvas.text(mode.displayName, box.x + 42f, y, Theme.LABEL, Theme.TEXT, maxWidth = 84f)
            val bar = Box(box.x + 134f, y - 4f, box.width - 134f - 176f, 8f)
            canvas.roundRect(bar, 4f, if (record.games == 0) Theme.LINE else Theme.WIN_TRACK)
            val share = menu.ui.animate("stats.mode.$mode", record.winRate ?: 0f, start = 0f, speed = 10f)
            if (share > 0f) canvas.roundRect(bar.left(maxOf(8f, bar.width * share)), 4f, Theme.WIN)
            if (record.games > 0) canvas.text(Format.percent(record.winRate), bar.right + 56f, y, Theme.LABEL, Theme.TEXT, Align.RIGHT)
            val games = if (record.games == 0) tr("kira.home.neverPlayed") else Format.games(record.games)
            canvas.text(games, box.right - 18f, y, Theme.SMALL, Theme.TEXT_SOFT, Align.RIGHT)
        }
        return box.bottom
    }

    private fun history(menu: MenuContext, column: Box, top: Float, games: List<GameRecord>): Float {
        val shown = games.takeLast(MAX_HISTORY).asReversed()
        val box = Box(column.x, top, column.width, if (shown.isEmpty()) 64f else shown.size * GameRow.HEIGHT + 12f)
        card(menu, box)
        if (shown.isEmpty()) emptyMessage(menu, box, tr("kira.stats.empty"))
        val clip = menu.canvas.list.clip
        shown.forEachIndexed { i, game ->
            val row = Box(box.x, box.y + 6f + i * GameRow.HEIGHT, box.width, GameRow.HEIGHT)
            val isOnScreen = row.bottom * menu.canvas.scale >= clip.top && row.y * menu.canvas.scale <= clip.bottom
            if (isOnScreen) GameRow.draw(menu, row, game, isLast = i == shown.lastIndex)
        }
        return box.bottom
    }

    private companion object {
        const val TREND_WINDOW = 20
        const val MAX_HISTORY = 200
    }
}

object Trend {

    /** Part de victoires sur les [window] dernières parties, pour chaque partie à partir de la [window]-ième. */
    fun rollingWinRate(results: List<Boolean>, window: Int): List<Float> {
        if (results.size < window) return emptyList()
        var wins = 0
        val rates = ArrayList<Float>(results.size - window + 1)
        for (i in results.indices) {
            if (results[i]) wins++
            if (i >= window && results[i - window]) wins--
            if (i >= window - 1) rates += wins.toFloat() / window
        }
        return rates
    }
}
