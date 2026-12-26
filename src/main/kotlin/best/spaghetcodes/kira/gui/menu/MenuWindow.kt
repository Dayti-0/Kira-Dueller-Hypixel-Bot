package best.spaghetcodes.kira.gui.menu

import best.spaghetcodes.kira.BuildInfo
import best.spaghetcodes.kira.gui.render.Box
import best.spaghetcodes.kira.gui.render.Icon
import best.spaghetcodes.kira.gui.render.fade
import best.spaghetcodes.kira.gui.render.mix
import best.spaghetcodes.kira.gui.settings.SettingsCatalog
import best.spaghetcodes.kira.gui.ui.KeyPress
import best.spaghetcodes.kira.gui.ui.Theme
import best.spaghetcodes.kira.gui.ui.Ui
import best.spaghetcodes.kira.gui.ui.iconButton
import best.spaghetcodes.kira.gui.ui.scrollArea
import best.spaghetcodes.kira.gui.ui.scrollToTop
import best.spaghetcodes.kira.gui.ui.textField
import best.spaghetcodes.kira.utils.tr
import org.lwjgl.input.Keyboard

/** La fenêtre du menu : navigation et état du bot à gauche, page choisie à droite, recherche en haut. */
class MenuWindow(private val ui: Ui, private val host: MenuHost) {

    private val menu = MenuContext(ui, host)

    private val home = HomePage(openStats = { open(stats) })
    private val combat = SettingsPage("combat", Icon.CROSSHAIR, SettingsCatalog.combat)
    private val automation = SettingsPage("automation", Icon.REPEAT, SettingsCatalog.automation)
    private val display = SettingsPage("display", Icon.MONITOR, SettingsCatalog.display)
    private val stats = StatsPage()
    private val learning = LearningPage()
    private val diagnostic = DiagnosticPage()

    /** Réunies comme dans la navigation : agir, régler, suivre. */
    private val groups = listOf(listOf(home), listOf(combat, automation, display), listOf(stats, learning, diagnostic))
    val pages: List<Page> = groups.flatten()

    private val search = SearchPage(pages, SettingsCatalog.sections, ::open)

    var page: Page = home
        private set

    fun open(page: Page) {
        this.page = page
        search.query = ""
        if (ui.editor?.id == SEARCH) ui.stopEditing()
        ui.scrollToTop(CONTENT)
    }

    /** À appeler quand le menu s'ouvre. */
    fun onOpen() = ui.forgetAnimation("menu.open")

    /** À appeler quand le menu se ferme, quelle qu'en soit la raison. */
    fun onClose() {
        ui.stopEditing()
        ui.closePopup()
        menu.save()
    }

    /** Traite les touches qui concernent la fenêtre entière. Les autres vont au champ en cours de saisie. */
    fun onKey(key: KeyPress) {
        when {
            key.code == Keyboard.KEY_ESCAPE -> when {
                ui.hasPopup -> ui.closePopup()
                ui.editor != null -> ui.cancelEditing()
                search.query.isNotEmpty() -> search.query = ""
                else -> host.close()
            }
            key.isCtrlDown && key.code == Keyboard.KEY_F -> ui.startEditing(SEARCH, search.query, MAX_QUERY)
            else -> ui.input.keys += key
        }
    }

    /** Dessine la fenêtre au milieu de l'écran. Il faut être entre [Ui.begin] et [Ui.end]. */
    fun draw() {
        val canvas = ui.canvas
        val visible = ui.animate("menu.open", 1f, start = 0f, speed = 16f)
        canvas.rect(Box(0f, 0f, canvas.width, canvas.height), BACKDROP_TOP.fade(visible), BACKDROP_BOTTOM.fade(visible))

        val width = minOf(MAX_WIDTH, canvas.width - 2 * MARGIN)
        val height = minOf(MAX_HEIGHT, canvas.height - 2 * MARGIN)
        val window = Box((canvas.width - width) / 2, (canvas.height - height) / 2 + (1 - visible) * 12f, width, height)
        canvas.opacity = visible
        canvas.glow(window.moved(0f, 10f), RADIUS, 28f, 0xB0 shl 24)
        canvas.roundRect(window, RADIUS, Theme.SIDEBAR)
        val main = window.right(width - SIDEBAR_WIDTH)
        canvas.clip(main) { canvas.roundRect(window, RADIUS, Theme.WINDOW) }
        canvas.outline(window, RADIUS, Theme.LINE)

        sidebar(window.left(SIDEBAR_WIDTH))
        header(Box(main.x, main.y, main.width, HEADER_HEIGHT))
        val area = Box(main.x, main.y + HEADER_HEIGHT, main.width, main.height - HEADER_HEIGHT - 1f)
        val shown = if (search.query.isBlank()) page else search
        ui.scrollArea(CONTENT, area) { top ->
            shown.draw(menu, Box(area.x + PADDING, area.y, area.width - 2 * PADDING, area.height), top + 2f) + PADDING
        }
        canvas.opacity = 1f

        // Enregistre une fois le geste terminé, pas à chaque pixel parcouru par un curseur
        if (!ui.input.isDown && ui.editor == null) menu.save()
    }

    private fun sidebar(box: Box) {
        val canvas = ui.canvas
        canvas.image("textures/head.png", Box(box.x + 18f, box.y + 16f, 36f, 36f))
        canvas.text("Kira", box.x + 64f, box.y + 27f, Theme.HEADING, Theme.TEXT)
        canvas.text(tr("kira.menu.version", BuildInfo.VERSION), box.x + 64f, box.y + 43f, Theme.SMALL, Theme.TEXT_FAINT)

        var y = box.y + 72f
        for (group in groups) {
            for (item in group) {
                navigation(Box(box.x + 10f, y, box.width - 20f, NAVIGATION_HEIGHT), item)
                y += NAVIGATION_HEIGHT + 2f
            }
            y += NAVIGATION_GAP
        }
        botCard(Box(box.x + 10f, box.bottom - 66f, box.width - 20f, 56f))
    }

    private fun navigation(box: Box, item: Page) {
        val canvas = ui.canvas
        val isCurrent = page === item && search.query.isBlank()
        val touch = ui.touch("menu.${item.id}", box)
        val current = ui.animate("menu.${item.id}.current", isCurrent)
        val light = ui.animate("menu.${item.id}.light", isCurrent || touch.isHovered)
        if (light > 0f) canvas.roundRect(box, Theme.SMALL_RADIUS, Theme.CARD_HOVER.fade(light * 0.5f + current * 0.5f))
        if (current > 0f) canvas.roundRect(Box(box.x, box.centerY - 8f * current, 3f, 16f * current), 1.5f, Theme.ACCENT)
        canvas.icon(item.icon, box.x + 22f, box.centerY, 16f, mix(mix(Theme.TEXT_FAINT, Theme.TEXT, light), Theme.ACCENT, current))
        canvas.text(item.title, box.x + 40f, box.centerY, Theme.LABEL, mix(Theme.TEXT_SOFT, Theme.TEXT, light), maxWidth = box.width - 46f)
        if (touch.isClicked) {
            ui.clickSound()
            open(item)
        }
    }

    /** Le bot se lance et s'arrête depuis n'importe quelle page. */
    private fun botCard(box: Box) {
        val canvas = ui.canvas
        val status = host.status
        canvas.roundRect(box, Theme.RADIUS, Theme.CARD)
        canvas.circle(box.x + 17f, box.y + 20f, 4f, if (status.isRunning) Theme.WIN else Theme.LOSS)
        val room = box.width - 28f - 50f
        canvas.text(
            tr(if (status.isRunning) "kira.status.running" else "kira.status.stopped"),
            box.x + 28f, box.y + 20f, Theme.LABEL, Theme.TEXT, maxWidth = room
        )
        canvas.text(status.mode.displayName, box.x + 28f, box.y + 37f, Theme.SMALL, Theme.TEXT_SOFT, maxWidth = room)

        val button = Box(box.right - 44f, box.centerY - 16f, 32f, 32f)
        val touch = ui.touch("menu.power", button)
        val hover = ui.animate("menu.power.hover", touch.isHovered)
        val running = ui.animate("menu.power.on", status.isRunning)
        canvas.roundRect(
            button, Theme.SMALL_RADIUS,
            mix(mix(Theme.ACCENT_TOP, Theme.ACCENT, hover), mix(Theme.TRACK, Theme.LOSS, hover * 0.35f), running),
            mix(mix(Theme.ACCENT_BOTTOM, Theme.ACCENT_TOP, hover), mix(Theme.TRACK, Theme.LOSS, hover * 0.35f), running)
        )
        canvas.icon(if (status.isRunning) Icon.STOP else Icon.PLAY, button.centerX, button.centerY, 14f, Theme.ON_ACCENT)
        if (touch.isHovered) ui.tooltip(tr(if (status.isRunning) "kira.action.stop" else "kira.action.start"))
        if (touch.isClicked) {
            ui.clickSound()
            host.toggleBot()
        }
    }

    private fun header(box: Box) {
        val canvas = ui.canvas
        val close = Box(box.right - PADDING - 28f, box.centerY - 14f, 28f, 28f)
        if (ui.iconButton("menu.close", close, Icon.CLOSE, tr("kira.menu.close"))) host.close()
        val field = Box(close.x - 12f - SEARCH_WIDTH, box.centerY - 15f, SEARCH_WIDTH, 30f)
        val query = ui.textField(SEARCH, field, search.query, MAX_QUERY, tr("kira.menu.search"), Icon.SEARCH)
        if (query != search.query) {
            search.query = query
            ui.scrollToTop(CONTENT)
        }
        val title = if (search.query.isBlank()) page.title else search.title
        canvas.text(title, box.x + PADDING, box.centerY, Theme.TITLE, Theme.TEXT, maxWidth = field.x - box.x - PADDING - 16f)
    }

    private companion object {
        const val MAX_WIDTH = 940f
        const val MAX_HEIGHT = 580f
        const val MARGIN = 12f
        const val RADIUS = 14f
        const val SIDEBAR_WIDTH = 190f
        const val HEADER_HEIGHT = 60f
        const val PADDING = 24f
        const val NAVIGATION_HEIGHT = 34f
        const val NAVIGATION_GAP = 10f
        const val SEARCH_WIDTH = 210f
        const val MAX_QUERY = 40
        const val SEARCH = "menu.search"
        const val CONTENT = "menu.content"
        const val BACKDROP_TOP = 0xA0060810.toInt()
        const val BACKDROP_BOTTOM = 0xD0060810.toInt()
    }
}
