package best.spaghetcodes.kira.gui.menu

import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.bot.Phase
import best.spaghetcodes.kira.gui.icon
import best.spaghetcodes.kira.gui.render.Align
import best.spaghetcodes.kira.gui.render.Box
import best.spaghetcodes.kira.gui.render.Icon
import best.spaghetcodes.kira.gui.render.fade
import best.spaghetcodes.kira.gui.render.mix
import best.spaghetcodes.kira.gui.ui.ButtonKind
import best.spaghetcodes.kira.gui.ui.Theme
import best.spaghetcodes.kira.gui.ui.button
import best.spaghetcodes.kira.gui.ui.buttonWidth
import best.spaghetcodes.kira.stats.GameRecord
import best.spaghetcodes.kira.stats.Stats
import best.spaghetcodes.kira.utils.Format
import best.spaghetcodes.kira.utils.tr

/** Accueil : ce que fait le bot, la session en cours et le choix du mode. */
class HomePage(private val openStats: () -> Unit) : Page("home", Icon.HOME) {

    override fun draw(menu: MenuContext, column: Box, top: Float): Float {
        var y = top
        hero(menu, Box(column.x, y, column.width, HERO_HEIGHT))
        y += HERO_HEIGHT + SECTION_GAP

        y = heading(menu, column, y, tr("kira.home.session"))
        val session = Stats.session()
        row(column, y, TILE_HEIGHT, 4) { i, box ->
            when (i) {
                0 -> tile(menu, box, tr("kira.stats.wins"), session.wins.toString(), Icon.TROPHY, Theme.WIN)
                1 -> tile(menu, box, tr("kira.stats.losses"), session.losses.toString(), Icon.SKULL)
                2 -> tile(menu, box, tr("kira.stats.winRate"), Format.percent(session.winRate), Icon.CHART)
                else -> tile(menu, box, tr("kira.stats.runningTime"), Format.duration(menu.host.status.runningMs), Icon.CLOCK)
            }
        }
        y += TILE_HEIGHT + SECTION_GAP

        y = heading(menu, column, y, tr("kira.home.modes"))
        val modes = BotMode.values()
        for (line in modes.toList().chunked(MODES_PER_ROW)) {
            row(column, y, MODE_HEIGHT, MODES_PER_ROW, gap = 10f) { i, box -> line.getOrNull(i)?.let { modeTile(menu, box, it) } }
            y += MODE_HEIGHT + 10f
        }
        y += SECTION_GAP - 10f

        y = heading(menu, column, y, tr("kira.home.recent"))
        return recentGames(menu, column, y)
    }

    private fun hero(menu: MenuContext, box: Box) {
        val canvas = menu.canvas
        val status = menu.host.status
        val running = menu.ui.animate("home.running", status.isRunning)
        canvas.roundRect(box, Theme.RADIUS, mix(Theme.CARD, Theme.CARD_HOVER, 0.5f), Theme.CARD)
        canvas.clip(box) {
            val height = box.height
            canvas.image("textures/hero.png", Box(box.right - height * HERO_RATIO, box.y, height * HERO_RATIO, height))
        }
        canvas.outline(box, Theme.RADIUS, mix(Theme.LINE, Theme.ACCENT_TOP, running * 0.7f))

        val x = box.x + 24f
        statusLine(menu, x, box.y + 28f, status)
        canvas.text(status.mode.displayName, x - 1f, box.y + 60f, Theme.HERO, Theme.TEXT)
        canvas.text(phaseText(status), x, box.y + 87f, Theme.BODY, Theme.TEXT_SOFT, maxWidth = box.width - 48f)

        val label = tr(if (status.isRunning) "kira.action.stop" else "kira.action.start")
        val icon = if (status.isRunning) Icon.STOP else Icon.PLAY
        val kind = if (status.isRunning) ButtonKind.NORMAL else ButtonKind.PRIMARY
        val button = Box(x, box.bottom - 54f, menu.ui.buttonWidth(label, icon) + 8f, 34f)
        if (menu.ui.button("home.toggle", button, label, icon, kind)) menu.host.toggleBot()
        canvas.text(tr("kira.home.key", menu.host.toggleKey), button.right + 14f, button.centerY, Theme.SMALL, Theme.TEXT_FAINT)
    }

    private fun statusLine(menu: MenuContext, x: Float, centerY: Float, status: BotStatus) {
        val canvas = menu.canvas
        val color = if (status.isRunning) Theme.WIN else Theme.TEXT_FAINT
        if (status.isRunning) canvas.circle(x + 4f, centerY, 7f, color.fade(0.25f))
        canvas.circle(x + 4f, centerY, 4f, color)
        canvas.text(tr(if (status.isRunning) "kira.status.running" else "kira.status.stopped"), x + 16f, centerY, Theme.SMALL, Theme.TEXT_SOFT)
    }

    private fun phaseText(status: BotStatus): String = when {
        status.phase == Phase.PLAYING && status.opponent != null -> tr("kira.phase.playingAgainst", status.opponent)
        status.phase == Phase.PLAYING -> tr("kira.phase.playing")
        status.phase == Phase.WAITING -> tr("kira.phase.waiting")
        status.isRunning -> tr("kira.phase.searching")
        else -> tr("kira.phase.lobby")
    }

    private fun modeTile(menu: MenuContext, box: Box, mode: BotMode) {
        val canvas = menu.canvas
        val ui = menu.ui
        val isChosen = menu.settings.mode == mode
        val touch = ui.touch("home.mode.$mode", box)
        val chosen = ui.animate("home.mode.$mode.chosen", isChosen)
        val hover = ui.animate("home.mode.$mode.hover", touch.isHovered)
        canvas.roundRect(box, Theme.RADIUS, mix(Theme.CARD, Theme.CARD_HOVER, maxOf(hover, chosen)))
        if (chosen > 0f) canvas.outline(box, Theme.RADIUS, Theme.ACCENT.fade(chosen))

        val badge = Box(box.x + 11f, box.centerY - 17f, 34f, 34f)
        canvas.roundRect(badge, 8f, mix(Theme.TRACK, Theme.ACCENT_TOP, chosen), mix(Theme.TRACK, Theme.ACCENT_BOTTOM, chosen))
        canvas.icon(mode.icon, badge.centerX, badge.centerY, 18f, mix(Theme.TEXT_SOFT, Theme.ON_ACCENT, maxOf(chosen, hover)))

        val total = Stats.total(mode.displayName)
        val textX = badge.right + 11f
        val room = box.right - textX - 8f
        canvas.text(mode.displayName, textX, box.centerY - 8f, Theme.LABEL, Theme.TEXT, maxWidth = room)
        val rate = total.winRate
        if (rate == null) {
            canvas.text(tr("kira.home.neverPlayed"), textX, box.centerY + 9f, Theme.SMALL, Theme.TEXT_FAINT, maxWidth = room)
        } else {
            canvas.text(Format.percent(rate), textX, box.centerY + 9f, Theme.SMALL, Theme.TEXT_SOFT)
            val meter = Box(textX + 38f, box.centerY + 7f, room - 42f, 4f)
            canvas.roundRect(meter, 2f, Theme.WIN_TRACK)
            canvas.roundRect(meter.left(meter.width * rate), 2f, Theme.WIN)
            if (touch.isHovered) ui.tooltip(tr("kira.home.record", total.wins, total.losses))
        }
        if (touch.isClicked && !isChosen) {
            ui.clickSound()
            menu.host.chooseMode(mode)
        }
    }

    private fun recentGames(menu: MenuContext, column: Box, top: Float): Float {
        val games = Stats.recentGames().takeLast(RECENT_GAMES).asReversed()
        val height = if (games.isEmpty()) 64f else games.size * GameRow.HEIGHT + 12f
        val box = Box(column.x, top, column.width, height)
        card(menu, box)
        if (games.isEmpty()) {
            emptyMessage(menu, box, tr("kira.stats.empty"))
            return box.bottom
        }
        games.forEachIndexed { i, game ->
            GameRow.draw(menu, Box(box.x, box.y + 6f + i * GameRow.HEIGHT, box.width, GameRow.HEIGHT), game, isLast = i == games.lastIndex)
        }
        val label = tr("kira.home.allGames")
        val link = Box(column.right - menu.canvas.textWidth(label, Theme.SMALL) - 22f, top - HEADING_HEIGHT, menu.canvas.textWidth(label, Theme.SMALL) + 22f, 20f)
        val hover = menu.ui.animate("home.all.hover", menu.ui.isHovered(link))
        menu.canvas.text(label, link.right - 16f, top - HEADING_HEIGHT + 9f, Theme.SMALL, mix(Theme.TEXT_SOFT, Theme.TEXT, hover), Align.RIGHT)
        menu.canvas.icon(Icon.CARET_RIGHT, link.right - 6f, top - HEADING_HEIGHT + 9f, 11f, mix(Theme.TEXT_SOFT, Theme.TEXT, hover))
        if (menu.ui.isClicked("home.all", link)) openStats()
        return box.bottom
    }

    private companion object {
        const val HERO_HEIGHT = 168f
        const val HERO_RATIO = 1.75f
        const val MODES_PER_ROW = 4
        const val MODE_HEIGHT = 56f
        const val RECENT_GAMES = 5
    }
}

/** Une partie dans une liste : résultat, mode, adversaire, durée et date. */
object GameRow {
    const val HEIGHT = 34f

    fun draw(menu: MenuContext, box: Box, game: GameRecord, isLast: Boolean) {
        val canvas = menu.canvas
        val y = box.centerY
        val result = tr(if (game.won) "kira.stats.win" else "kira.stats.loss")
        canvas.icon(if (game.won) Icon.TROPHY else Icon.SKULL, box.x + 24f, y, 15f, if (game.won) Theme.WIN else Theme.LOSS)
        canvas.text(result, box.x + 42f, y, Theme.LABEL, if (game.won) Theme.TEXT else Theme.TEXT_SOFT, maxWidth = 74f)

        val right = box.right - 18f
        canvas.text(Format.ago(System.currentTimeMillis() - game.time), right, y, Theme.SMALL, Theme.TEXT_FAINT, Align.RIGHT)
        canvas.text(game.durationMs?.let(Format::clock).orEmpty(), right - 104f, y, Theme.SMALL, Theme.TEXT_SOFT, Align.RIGHT)
        val modeX = box.x + 126f
        canvas.text(game.mode, modeX, y, Theme.LABEL, Theme.TEXT, maxWidth = 92f)
        val opponentX = modeX + 104f
        val opponent = game.opponent?.let { tr("kira.stats.against", it) } ?: ""
        val detail = if (game.byBot) opponent else listOf(opponent, tr("kira.stats.byPlayer")).filter { it.isNotEmpty() }.joinToString(" · ")
        canvas.text(detail, opponentX, y, Theme.BODY, Theme.TEXT_SOFT, maxWidth = right - 148f - opponentX)
        if (!isLast) canvas.rect(Box(box.x + 16f, box.bottom - 0.5f, box.width - 32f, 1f), Theme.LINE)
    }
}
