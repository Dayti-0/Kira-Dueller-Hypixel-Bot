package best.spaghetcodes.kira.gui.menu

import best.spaghetcodes.kira.bot.BlitzKit
import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.bot.Phase
import best.spaghetcodes.kira.bot.control.KitTrials
import best.spaghetcodes.kira.gui.icon
import best.spaghetcodes.kira.gui.render.Align
import best.spaghetcodes.kira.gui.render.Box
import best.spaghetcodes.kira.gui.render.Icon
import best.spaghetcodes.kira.gui.render.fade
import best.spaghetcodes.kira.gui.render.mix
import best.spaghetcodes.kira.gui.ui.ButtonKind
import best.spaghetcodes.kira.gui.ui.Theme
import best.spaghetcodes.kira.gui.ui.Ui
import best.spaghetcodes.kira.gui.ui.button
import best.spaghetcodes.kira.gui.ui.buttonWidth
import best.spaghetcodes.kira.stats.GameRecord
import best.spaghetcodes.kira.stats.Stats
import best.spaghetcodes.kira.stats.WinLoss
import best.spaghetcodes.kira.utils.Format
import best.spaghetcodes.kira.utils.tr

/** Accueil : ce que fait le bot, la session en cours, le choix du mode et celui des kits. */
class HomePage(private val openStats: () -> Unit, private val openRotation: () -> Unit) : Page("home", Icon.HOME) {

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

        rotationHint(menu, column, y)
        y = heading(menu, column, y, tr("kira.home.modes"))
        val modes = BotMode.values()
        for (line in modes.toList().chunked(MODES_PER_ROW)) {
            row(column, y, MODE_HEIGHT, MODES_PER_ROW, gap = 10f) { i, box -> line.getOrNull(i)?.let { modeTile(menu, box, it) } }
            y += MODE_HEIGHT + 10f
        }
        y += SECTION_GAP - 10f

        if (BotMode.BLITZ in menu.settings.playedModes) y = kits(menu, column, y) + SECTION_GAP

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
        status.stopReason != null -> status.stopReason
        status.phase == Phase.WAITING -> tr("kira.phase.waiting")
        status.isRunning -> tr("kira.phase.searching")
        else -> tr("kira.phase.lobby")
    }

    /** Dit comment jouer plusieurs modes, ou mène aux réglages de la rotation quand il y en a plusieurs. */
    private fun rotationHint(menu: MenuContext, column: Box, top: Float) {
        val settings = menu.settings
        if (settings.playedModes.size > 1) {
            val label = tr(if (settings.smartRotation) "kira.home.smartRotation" else "kira.home.fixedRotation")
            if (headingLink(menu, column, top, "home.rotation", label)) openRotation()
        } else {
            menu.canvas.text(tr("kira.home.severalModes"), column.right, top + 9f, Theme.SMALL, Theme.TEXT_FAINT, Align.RIGHT)
        }
    }

    /** Un clic ajoute le mode à ceux que le bot joue, ou l'en retire. Les modes choisis sont entourés. */
    private fun modeTile(menu: MenuContext, box: Box, mode: BotMode) {
        val canvas = menu.canvas
        val ui = menu.ui
        val touch = ui.touch("home.mode.$mode", box)
        val chosen = ui.animate("home.mode.$mode.chosen", mode in menu.settings.playedModes)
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
        if (touch.isClicked) {
            ui.clickSound()
            toggle(menu, mode)
        }
    }

    private fun toggle(menu: MenuContext, mode: BotMode) {
        val modes = menu.settings.playedModes
        if (modes == listOf(mode)) return menu.ui.toast(tr("kira.home.lastMode"))
        val played = if (mode in modes) modes - mode else modes + mode
        menu.settings.playedModes = played
        menu.settingChanged()
        // C'est le mode en cours qui vient d'être retiré
        if (menu.settings.mode !in played) menu.host.chooseMode(played.first())
    }

    // --- Kits du Blitz

    private var kitResults = emptyMap<String?, WinLoss>()
    private var kitResultsVersion = -1
    private var trials = KitTrials(emptyList())

    /** Les kits ne servent qu'en Blitz : ils n'apparaissent que si ce mode est choisi. */
    private fun kits(menu: MenuContext, column: Box, top: Float): Float {
        if (kitResultsVersion != Stats.version) {
            kitResultsVersion = Stats.version
            val games = Stats.kitGames()
            trials = KitTrials(games)
            kitResults = games.groupBy { it.kit }
                .mapValues { (_, games) -> games.fold(WinLoss()) { total, game -> total.plus(game.won) } }
        }
        val isRandom = menu.settings.randomBlitzKit
        // Au hasard, tous les kits servent au départ : un clic entoure ceux à désactiver, et non ceux à jouer
        val circled = if (isRandom) BlitzKit.values().toList() - menu.settings.randomKits.toSet() else menu.settings.playedKits
        val hint = tr(if (isRandom) "kira.home.kits.exclude" else if (circled.isEmpty()) "kira.home.kits.none" else "kira.home.kits.some")
        menu.canvas.text(hint, column.right, top + 9f, Theme.SMALL, Theme.TEXT_FAINT, Align.RIGHT)
        var y = heading(menu, column, top, tr("kira.home.kits"))
        row(column, y, RANDOM_HEIGHT, 2, gap = KIT_GAP) { i, box -> randomTile(menu, box, isSmart = i == 1) }
        y += RANDOM_HEIGHT + KIT_GAP
        val perRow = ((column.width + KIT_GAP) / (KIT_MIN_WIDTH + KIT_GAP)).toInt()
        for (line in BlitzKit.values().toList().chunked(perRow)) {
            row(column, y, KIT_HEIGHT, perRow, gap = KIT_GAP) { i, box -> line.getOrNull(i)?.let { kitTile(menu, box, it, it in circled) } }
            y += KIT_HEIGHT + KIT_GAP
        }
        return y - KIT_GAP
    }

    /**
     * Un clic passe du choix du joueur au hasard, ou en revient. Chacun retrouve les kits qu'il avait. Les deux hasards
     * ont les mêmes kits désactivés.
     */
    private fun randomTile(menu: MenuContext, box: Box, isSmart: Boolean) {
        val canvas = menu.canvas
        val ui = menu.ui
        val settings = menu.settings
        val id = if (isSmart) "home.kits.smart" else "home.kits.random"
        val isOn = settings.randomBlitzKit && settings.smartBlitzKit == isSmart
        val touch = ui.touch(id, box)
        val chosen = ui.animate("$id.chosen", isOn)
        val hover = ui.animate("$id.hover", touch.isHovered)
        canvas.roundRect(box, Theme.RADIUS, mix(Theme.CARD, Theme.CARD_HOVER, maxOf(hover, chosen)))
        if (chosen > 0f) canvas.outline(box, Theme.RADIUS, Theme.ACCENT.fade(chosen))

        canvas.icon(if (isSmart) Icon.BRAIN else Icon.DICE, box.x + 20f, box.centerY, 17f, mix(Theme.TEXT_SOFT, Theme.ACCENT, chosen))
        canvas.text(tr("kira.$id"), box.x + 38f, box.centerY, Theme.LABEL, Theme.TEXT)
        val kits = settings.randomKits
        val tried = kits.count(trials::isTried)
        val detail = when {
            !isOn -> tr("kira.$id.info")
            !isSmart -> tr("kira.home.kits.random.count", kits.size, BlitzKit.values().size)
            tried < kits.size -> tr("kira.home.kits.smart.tried", tried, kits.size)
            else -> tr("kira.home.kits.smart.dropped", kits.count(trials::isDropped))
        }
        canvas.text(detail, box.right - 14f, box.centerY, Theme.SMALL, Theme.TEXT_SOFT, Align.RIGHT)
        if (touch.isHovered && isSmart) ui.tooltip(tr("kira.home.kits.smart.how", KitTrials.TRIALS).replace("|", "\n"))
        if (touch.isClicked) {
            ui.clickSound()
            settings.randomBlitzKit = !isOn
            settings.smartBlitzKit = isSmart
            menu.settingChanged()
        }
    }

    private fun toggle(menu: MenuContext, kit: BlitzKit) {
        val settings = menu.settings
        fun List<BlitzKit>.toggled() = if (kit in this) this - kit else this + kit
        if (settings.randomBlitzKit) {
            if (settings.randomKits == listOf(kit)) return menu.ui.toast(tr("kira.home.kits.last"))
            settings.randomKits = settings.randomKits.toggled()
        } else {
            settings.playedKits = settings.playedKits.toggled()
        }
        menu.settingChanged()
    }

    private fun kitTile(menu: MenuContext, box: Box, kit: BlitzKit, isCircled: Boolean) {
        val canvas = menu.canvas
        val ui = menu.ui
        val touch = ui.touch("home.kit.$kit", box)
        val chosen = ui.animate("home.kit.$kit.chosen", isCircled)
        val hover = ui.animate("home.kit.$kit.hover", touch.isHovered)
        canvas.roundRect(box, Theme.RADIUS, mix(Theme.CARD, Theme.CARD_HOVER, maxOf(hover, chosen)))
        if (chosen > 0f) canvas.outline(box, Theme.RADIUS, Theme.ACCENT.fade(chosen))

        val results = kitResults[kit.displayName]
        val isRecommended = kit in BlitzKit.RECOMMENDED
        val name = tr("kira.kit.${kit.key}")
        val settings = menu.settings
        val isDropped = settings.randomBlitzKit && settings.smartBlitzKit && !isCircled && trials.isDropped(kit)
        val color = if (isDropped || isCircled && settings.randomBlitzKit) Theme.TEXT_FAINT else Theme.TEXT
        canvas.text(name, box.x + 10f, box.centerY, Theme.BODY, color, maxWidth = box.width - 18f)
        // À côté d'un nom long, le résultat ne se lit qu'en passant la souris
        val room = box.width - 24f - canvas.textWidth(name, Theme.BODY)
        if (results != null) {
            val rate = if (isDropped) tr("kira.home.kits.dropped") else Format.percent(results.winRate)
            if (canvas.textWidth(rate, Theme.SMALL) <= room) canvas.text(rate, box.right - 9f, box.centerY, Theme.SMALL, Theme.TEXT_SOFT, Align.RIGHT)
        } else if (isRecommended) {
            canvas.icon(Icon.CROWN, box.right - 15f, box.centerY, 13f, Theme.ACCENT)
        }
        if (touch.isHovered) {
            val record = results?.let { tr("kira.home.record", it.wins, it.losses) }
            val advice = if (isDropped) tr("kira.home.kits.dropped.info") else if (isRecommended) tr("kira.home.kits.recommended") else null
            listOfNotNull(record, advice).takeIf { it.isNotEmpty() }?.let { ui.tooltip(it.joinToString(" · ")) }
        }
        if (touch.isClicked) {
            ui.clickSound()
            toggle(menu, kit)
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
        if (headingLink(menu, column, top - HEADING_HEIGHT, "home.all", tr("kira.home.allGames"))) openStats()
        return box.bottom
    }

    /** Lien à droite du titre d'une section. Vrai si on vient de cliquer dessus. */
    private fun headingLink(menu: MenuContext, column: Box, top: Float, id: String, label: String): Boolean {
        val width = menu.canvas.textWidth(label, Theme.SMALL) + 22f
        val link = Box(column.right - width, top, width, 20f)
        val color = mix(Theme.TEXT_SOFT, Theme.TEXT, menu.ui.animate("$id.hover", menu.ui.isHovered(link)))
        menu.canvas.text(label, link.right - 16f, top + 9f, Theme.SMALL, color, Align.RIGHT)
        menu.canvas.icon(Icon.CARET_RIGHT, link.right - 6f, top + 9f, 11f, color)
        return menu.ui.isClicked(id, link)
    }

    private companion object {
        const val HERO_HEIGHT = 168f
        const val HERO_RATIO = 1.75f
        const val MODES_PER_ROW = 4
        const val MODE_HEIGHT = 56f
        const val RECENT_GAMES = 5
        const val KIT_MIN_WIDTH = 150f
        const val KIT_HEIGHT = 30f
        const val KIT_GAP = 6f
        const val RANDOM_HEIGHT = 38f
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
        val kit = game.kit?.let { name -> BlitzKit.byName(name)?.let { tr("kira.kit.${it.key}") } ?: name }.orEmpty()
        val detail = listOf(kit, opponent, if (game.byBot) "" else tr("kira.stats.byPlayer")).filter { it.isNotEmpty() }.joinToString(" · ")
        canvas.text(detail, opponentX, y, Theme.BODY, Theme.TEXT_SOFT, maxWidth = right - 148f - opponentX)
        if (!isLast) canvas.rect(Box(box.x + 16f, box.bottom - 0.5f, box.width - 32f, 1f), Theme.LINE)
    }
}
