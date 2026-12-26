package best.spaghetcodes.kira.gui.menu

import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.gui.icon
import best.spaghetcodes.kira.gui.render.Align
import best.spaghetcodes.kira.gui.render.Box
import best.spaghetcodes.kira.gui.render.Icon
import best.spaghetcodes.kira.gui.render.fade
import best.spaghetcodes.kira.gui.render.mix
import best.spaghetcodes.kira.gui.settings.Setting
import best.spaghetcodes.kira.gui.settings.SettingsSection
import best.spaghetcodes.kira.gui.ui.TOGGLE_HEIGHT
import best.spaghetcodes.kira.gui.ui.TOGGLE_WIDTH
import best.spaghetcodes.kira.gui.ui.Theme
import best.spaghetcodes.kira.gui.ui.button
import best.spaghetcodes.kira.gui.ui.buttonWidth
import best.spaghetcodes.kira.gui.ui.iconButton
import best.spaghetcodes.kira.gui.ui.rangeSlider
import best.spaghetcodes.kira.gui.ui.segmented
import best.spaghetcodes.kira.gui.ui.segmentedWidth
import best.spaghetcodes.kira.gui.ui.slider
import best.spaghetcodes.kira.gui.ui.textField
import best.spaghetcodes.kira.gui.ui.toggle
import best.spaghetcodes.kira.utils.Format
import best.spaghetcodes.kira.utils.tr

/** Une page de réglages : chaque section dans son encadré. */
class SettingsPage(id: String, icon: Icon, private val sections: List<SettingsSection>) : Page(id, icon) {

    override fun draw(menu: MenuContext, column: Box, top: Float): Float {
        var y = top
        for (section in sections) {
            y = SettingRows.section(menu, column, y, section, section.settings) + SECTION_GAP
        }
        return y - SECTION_GAP
    }
}

/** Affiche les réglages, chacun sur sa ligne : nom et explication à gauche, commande à droite. */
object SettingRows {

    private const val PADDING = 18f
    private const val MAX_CONTROL_WIDTH = 270f
    private const val VALUE_WIDTH = 78f
    private const val INFO_LINE = 16f
    private const val HEADING_HEIGHT = 28f
    private const val CHIP_HEIGHT = 30f
    private const val CHIPS_PER_ROW = 4

    /** Dessine l'encadré d'une section et renvoie son bas. */
    fun section(menu: MenuContext, column: Box, top: Float, section: SettingsSection, settings: List<Setting>): Float {
        val visible = settings.filter { it.isVisible(menu.settings) }
        menu.canvas.icon(section.icon, column.x + 9f, top + 9f, 15f, Theme.TEXT_FAINT)
        menu.canvas.text(tr("kira.section.${section.id}"), column.x + 24f, top + 9f, Theme.HEADING, Theme.TEXT, maxWidth = column.width - 24f)
        return card(menu, column, top + HEADING_HEIGHT, visible)
    }

    fun card(menu: MenuContext, column: Box, top: Float, settings: List<Setting>): Float {
        val heights = settings.map { rowHeight(menu, column, it) }
        val box = Box(column.x, top, column.width, heights.sum())
        menu.canvas.roundRect(box, Theme.RADIUS, Theme.CARD)
        var y = top
        settings.forEachIndexed { i, setting ->
            if (i > 0) menu.canvas.rect(Box(box.x + PADDING, y - 0.5f, box.width - 2 * PADDING, 1f), Theme.LINE)
            row(menu, Box(box.x, y, box.width, heights[i]), setting)
            y += heights[i]
        }
        return box.bottom
    }

    /** Sur un petit écran, la commande rétrécit pour laisser de la place au texte. */
    private fun controlWidth(row: Box) = minOf(MAX_CONTROL_WIDTH, row.width * 0.385f)

    private fun info(setting: Setting) = tr("kira.setting.${setting.id}.info")

    private fun textWidth(row: Box, setting: Setting): Float = row.width - 2 * PADDING - 34f - when (setting) {
        is Setting.Switch -> TOGGLE_WIDTH + 12f
        is Setting.RotationOrder, is Setting.ClickPreview -> 0f
        else -> controlWidth(row) + 12f
    }

    private fun rowHeight(menu: MenuContext, column: Box, setting: Setting): Float {
        val lines = menu.canvas.wrap(info(setting), Theme.BODY, textWidth(column, setting)).size
        val text = 38f + lines * INFO_LINE
        return when (setting) {
            is Setting.RotationOrder -> text + 2 * (CHIP_HEIGHT + 8f) + 6f
            is Setting.ClickPreview -> text + ClickCurve.HEIGHT + 8f
            else -> text
        }
    }

    private fun row(menu: MenuContext, row: Box, setting: Setting) {
        val canvas = menu.canvas
        val ui = menu.ui
        val width = textWidth(row, setting)
        val lines = canvas.wrap(info(setting), Theme.BODY, width)
        canvas.text(tr("kira.setting.${setting.id}"), row.x + PADDING, row.y + 20f, Theme.LABEL, Theme.TEXT, maxWidth = width)
        lines.forEachIndexed { i, line ->
            canvas.text(line, row.x + PADDING, row.y + 38f + i * INFO_LINE, Theme.BODY, Theme.TEXT_SOFT)
        }

        val control = Box(row.right - PADDING - controlWidth(row), row.y, controlWidth(row), row.height)
        val controlLeft = when (setting) {
            is Setting.Switch -> switch(menu, row, setting)
            is Setting.Slider -> slider(menu, control, setting)
            is Setting.Range -> range(menu, control, setting)
            is Setting.Choice -> choice(menu, control, setting)
            is Setting.Text -> text(menu, control, setting)
            is Setting.RotationOrder -> rotation(menu, row, row.y + 38f + lines.size * INFO_LINE)
            is Setting.ClickPreview -> {
                ClickCurve.draw(menu, Box(row.x + PADDING, row.y + 38f + lines.size * INFO_LINE, row.width - 2 * PADDING, ClickCurve.HEIGHT))
                control.x
            }
            is Setting.HudPosition -> {
                val label = tr("kira.action.move")
                val button = control.rightCenter(ui.buttonWidth(label, Icon.MOVE), 30f)
                if (ui.button("setting.hudPosition", button, label, Icon.MOVE)) menu.host.openHudEditor()
                button.x
            }
        }
        if (!setting.isDefault(menu.settings)) {
            val centerY = if (setting is Setting.RotationOrder) row.y + 24f else row.centerY
            val button = Box(controlLeft - 32f, centerY - 13f, 26f, 26f)
            if (ui.iconButton("setting.${setting.id}.reset", button, Icon.RESET, tr("kira.action.resetSetting"), Theme.TEXT_FAINT)) {
                setting.reset(menu.settings)
                menu.settingChanged()
            }
        }
    }

    /** Toute la ligne est cliquable : l'interrupteur seul est petit. */
    private fun switch(menu: MenuContext, row: Box, setting: Setting.Switch): Float {
        val ui = menu.ui
        val box = row.inset(PADDING, 0f).rightCenter(TOGGLE_WIDTH, TOGGLE_HEIGHT)
        val isOn = setting.property.get(menu.settings)
        val label = Box(row.x, row.y, box.x - 40f - row.x, row.height)
        var result = ui.toggle("setting.${setting.id}", box, isOn, isRowHovered = ui.isHovered(row))
        if (ui.isClicked("setting.${setting.id}.row", label)) result = !isOn
        if (result != isOn) {
            setting.property.set(menu.settings, result)
            menu.settingChanged()
        }
        return box.x
    }

    private fun slider(menu: MenuContext, control: Box, setting: Setting.Slider): Float {
        val ui = menu.ui
        val id = "setting.${setting.id}"
        val value = setting.value(menu.settings)
        val position = setting.scale.position(value)
        val bar = Box(control.x, control.centerY - 12f, control.width - VALUE_WIDTH - 10f, 24f)
        val moved = ui.slider(id, bar, position)
        if (moved != position) change(menu, setting, setting.scale.value(moved))

        // Le nombre se tape aussi au clavier
        val field = control.rightCenter(VALUE_WIDTH, 26f)
        val shown = setting.value(menu.settings)
        ui.textField(
            "$id.value", field, setting.unit.format(shown), maxLength = 8, style = Theme.SMALL, align = Align.CENTER,
            raw = setting.unit.number(shown)
        ) { typed ->
            val number = typed.replace(',', '.').trim().toFloatOrNull()?.takeUnless { it.isNaN() }
            if (number != null) change(menu, setting, setting.scale.fit(number * setting.unit.divisor))
        }
        return control.x
    }

    private fun change(menu: MenuContext, setting: Setting.Slider, value: Float) {
        if (value == setting.value(menu.settings)) return
        setting.change(menu.settings, value)
        menu.settingChanged()
    }

    private fun range(menu: MenuContext, control: Box, setting: Setting.Range): Float {
        val settings = menu.settings
        val scale = setting.scale
        // Les deux réglages peuvent être inversés dans un ancien fichier
        val low = minOf(setting.low.get(settings), setting.high.get(settings)).toFloat()
        val high = maxOf(setting.low.get(settings), setting.high.get(settings)).toFloat()
        val bar = Box(control.x, control.centerY - 12f, control.width - VALUE_WIDTH - 10f, 24f)
        val before = scale.position(low) to scale.position(high)
        val after = menu.ui.rangeSlider("setting.${setting.id}", bar, before.first, before.second)
        if (after != before) {
            setting.low.set(settings, scale.value(after.first).toInt())
            setting.high.set(settings, scale.value(after.second).toInt())
            menu.settingChanged()
        }
        menu.canvas.text(
            setting.unit.format(low, high), control.right - VALUE_WIDTH / 2, control.centerY,
            Theme.SMALL, Theme.TEXT, Align.CENTER, VALUE_WIDTH + 6f
        )
        return control.x
    }

    private fun choice(menu: MenuContext, control: Box, setting: Setting.Choice): Float {
        val options = setting.options.map { tr("kira.setting.${setting.id}.$it") }
        val box = control.rightCenter(minOf(menu.ui.segmentedWidth(options), control.width), 30f)
        val selected = setting.get(menu.settings)
        val result = menu.ui.segmented("setting.${setting.id}", box, options, selected)
        if (result != selected) {
            setting.set(menu.settings, result)
            menu.settingChanged()
        }
        return box.x
    }

    private fun text(menu: MenuContext, control: Box, setting: Setting.Text): Float {
        val value = setting.property.get(menu.settings)
        val box = control.rightCenter(minOf(220f, control.width), 30f)
        val result = menu.ui.textField("setting.${setting.id}", box, value, MAX_CHAT_LENGTH)
        if (result != value) {
            setting.property.set(menu.settings, result)
            menu.settingChanged()
        }
        return box.x
    }

    /** Les modes portent le numéro de leur tour. Un clic en ajoute un à la fin, ou le retire. */
    private fun rotation(menu: MenuContext, row: Box, top: Float): Float {
        val canvas = menu.canvas
        val ui = menu.ui
        val order = menu.settings.rotation
        val gap = 8f
        val width = (row.width - 2 * PADDING - gap * (CHIPS_PER_ROW - 1)) / CHIPS_PER_ROW
        BotMode.values().forEachIndexed { i, mode ->
            val chip = Box(
                row.x + PADDING + (i % CHIPS_PER_ROW) * (width + gap), top + (i / CHIPS_PER_ROW) * (CHIP_HEIGHT + gap), width, CHIP_HEIGHT
            )
            val turn = order.indexOf(mode)
            val touch = ui.touch("setting.rotation.$mode", chip)
            val chosen = ui.animate("setting.rotation.$mode.chosen", turn >= 0)
            val hover = ui.animate("setting.rotation.$mode.hover", touch.isHovered)
            canvas.roundRect(chip, Theme.SMALL_RADIUS, mix(mix(Theme.FIELD, Theme.TRACK, hover * 0.5f), Theme.TRACK, chosen))
            if (turn >= 0) {
                canvas.circle(chip.x + 17f, chip.centerY, 9f, Theme.ACCENT_TOP.fade(chosen))
                canvas.text("${turn + 1}", chip.x + 17f, chip.centerY, Theme.SMALL, Theme.ON_ACCENT, Align.CENTER)
            } else {
                canvas.icon(mode.icon, chip.x + 17f, chip.centerY, 14f, Theme.TEXT_FAINT)
            }
            canvas.text(mode.displayName, chip.x + 33f, chip.centerY, Theme.LABEL, mix(Theme.TEXT_SOFT, Theme.TEXT, maxOf(chosen, hover)), maxWidth = width - 38f)
            if (touch.isClicked) {
                ui.clickSound()
                menu.settings.rotation = if (turn >= 0) order - mode else order + mode
                menu.settingChanged()
            }
        }
        return row.right - PADDING
    }

    /** Longueur maximale d'un message du chat, avec un peu de marge pour la commande qui l'envoie. */
    private const val MAX_CHAT_LENGTH = 90
}
