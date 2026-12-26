package best.spaghetcodes.kira.gui.ui

import best.spaghetcodes.kira.gui.render.Align
import best.spaghetcodes.kira.gui.render.Box
import best.spaghetcodes.kira.gui.render.Icon
import best.spaghetcodes.kira.gui.render.TextStyle
import best.spaghetcodes.kira.gui.render.fade
import best.spaghetcodes.kira.gui.render.mix

// --- Boutons

enum class ButtonKind { PRIMARY, NORMAL, DANGER }

/** Bouton avec un texte et, si on veut, une icône. Vrai quand on vient de cliquer dessus. */
fun Ui.button(id: String, box: Box, label: String, icon: Icon? = null, kind: ButtonKind = ButtonKind.NORMAL): Boolean {
    val touch = touch(id, box)
    val hover = animate("$id.hover", touch.isHovered)
    val shape = if (touch.isHeld) box.moved(0f, 1f) else box
    val color = when (kind) {
        ButtonKind.PRIMARY -> {
            canvas.glow(shape, Theme.SMALL_RADIUS, 12f, Theme.ACCENT.fade(0.18f + 0.22f * hover))
            canvas.roundRect(
                shape, Theme.SMALL_RADIUS, mix(Theme.ACCENT_TOP, Theme.ACCENT, hover), mix(Theme.ACCENT_BOTTOM, Theme.ACCENT_TOP, hover)
            )
            Theme.ON_ACCENT
        }
        ButtonKind.NORMAL -> {
            canvas.roundRect(shape, Theme.SMALL_RADIUS, mix(Theme.TRACK, Theme.LOSS, hover * 0.35f))
            Theme.TEXT
        }
        ButtonKind.DANGER -> {
            canvas.roundRect(shape, Theme.SMALL_RADIUS, mix(Theme.TRACK, Theme.ACCENT_BOTTOM, 0.35f + hover * 0.65f))
            Theme.TEXT
        }
    }
    val width = canvas.textWidth(label, Theme.LABEL)
    val iconRoom = if (icon == null) 0f else ICON_ROOM
    val start = shape.centerX - (width + iconRoom) / 2
    if (icon != null) canvas.icon(icon, start + 7f, shape.centerY, 14f, color)
    canvas.text(label, start + iconRoom, shape.centerY, Theme.LABEL, color, maxWidth = shape.width - iconRoom - 8f)
    if (touch.isClicked) clickSound()
    return touch.isClicked
}

/** Largeur à donner à un [button] pour que son texte respire. */
fun Ui.buttonWidth(label: String, icon: Icon? = null): Float =
    canvas.textWidth(label, Theme.LABEL) + 28f + if (icon == null) 0f else ICON_ROOM

/** Bouton carré réduit à une icône, dont [hint] explique l'effet au survol. */
fun Ui.iconButton(id: String, box: Box, icon: Icon, hint: String, color: Int = Theme.TEXT_SOFT): Boolean {
    val touch = touch(id, box)
    val hover = animate("$id.hover", touch.isHovered)
    if (hover > 0f) canvas.roundRect(box, Theme.SMALL_RADIUS, Theme.TRACK.fade(hover))
    canvas.icon(icon, box.centerX, box.centerY, 15f, mix(color, Theme.TEXT, hover))
    if (touch.isHovered) tooltip(hint)
    if (touch.isClicked) clickSound()
    return touch.isClicked
}

// --- Réglages

const val TOGGLE_WIDTH = 36f
const val TOGGLE_HEIGHT = 20f

/** Interrupteur. Renvoie son nouvel état. */
fun Ui.toggle(id: String, box: Box, isOn: Boolean, isRowHovered: Boolean = false): Boolean {
    val on = animate(id, isOn, speed = 22f)
    val hover = animate("$id.hover", isRowHovered)
    if (on > 0f) canvas.glow(box, box.height / 2, 8f, Theme.ACCENT.fade(0.25f * on))
    canvas.roundRect(box, box.height / 2, mix(mix(Theme.TRACK, Theme.LOSS, hover * 0.4f), Theme.ACCENT_TOP, on))
    val radius = box.height / 2 - 3f
    canvas.circle(box.x + 3f + radius + (box.width - 6f - 2 * radius) * on, box.centerY, radius, mix(Theme.TEXT_SOFT, Theme.ON_ACCENT, on))
    return isClicked(id, box) != isOn
}

/** Curseur. [position] va de 0 à 1 ; renvoie la nouvelle. */
fun Ui.slider(id: String, box: Box, position: Float): Float {
    val touch = touch(id, box)
    val track = trackIn(box)
    val result = if (touch.isHeld) ((input.mouseX - track.x) / track.width).coerceIn(0f, 1f) else position
    val hover = animate("$id.hover", touch.isHovered || touch.isHeld)
    canvas.roundRect(track, 2f, Theme.TRACK)
    canvas.roundRect(track.left(track.width * result), 2f, Theme.ACCENT_TOP)
    knob(track.x + track.width * result, track.centerY, hover)
    return result
}

/** Curseur à deux boutons : le premier ne dépasse jamais le second. */
fun Ui.rangeSlider(id: String, box: Box, low: Float, high: Float): Pair<Float, Float> {
    val touch = touch(id, box)
    val track = trackIn(box)
    val mouse = ((input.mouseX - track.x) / track.width).coerceIn(0f, 1f)
    if (touch.isPressed) {
        // Au même endroit, on prend celui qui peut encore bouger du côté de la souris
        val isLow = if (low == high) mouse < low else mouse - low < high - mouse
        heldKnob = if (isLow) "$id.low" else "$id.high"
    }
    val result = when {
        !touch.isHeld -> low to high
        heldKnob == "$id.low" -> minOf(mouse, high) to high
        else -> low to maxOf(mouse, low)
    }
    val hover = animate("$id.hover", touch.isHovered || touch.isHeld)
    canvas.roundRect(track, 2f, Theme.TRACK)
    canvas.rect(Box(track.x + track.width * result.first, track.y, track.width * (result.second - result.first), track.height), Theme.ACCENT_TOP)
    knob(track.x + track.width * result.first, track.centerY, hover)
    knob(track.x + track.width * result.second, track.centerY, hover)
    return result
}

private fun trackIn(box: Box) = Box(box.x + KNOB_RADIUS, box.centerY - 2f, box.width - 2 * KNOB_RADIUS, 4f)

private fun Ui.knob(x: Float, y: Float, hover: Float) {
    if (hover > 0f) canvas.circle(x, y, KNOB_RADIUS + 4f * hover, Theme.ACCENT.fade(0.22f * hover))
    canvas.circle(x, y, KNOB_RADIUS, Theme.CARD)
    canvas.circle(x, y, KNOB_RADIUS - 1f, Theme.TEXT)
}

/** Choix entre quelques options, toutes visibles. Renvoie le numéro de celle choisie. */
fun Ui.segmented(id: String, box: Box, options: List<String>, selected: Int): Int {
    canvas.roundRect(box, Theme.SMALL_RADIUS, Theme.FIELD)
    val widths = segmentWidths(options, box.width - 4f)
    val lefts = widths.runningFold(box.x + 2f, Float::plus)
    val x = animate("$id.x", lefts[selected] - box.x)
    val width = animate("$id.width", widths[selected])
    canvas.roundRect(Box(box.x + x, box.y + 2f, width, box.height - 4f), Theme.SMALL_RADIUS - 2f, Theme.TRACK)

    var result = selected
    options.forEachIndexed { i, option ->
        val part = Box(lefts[i], box.y, widths[i], box.height)
        val touch = touch("$id.$i", part)
        val light = animate("$id.$i.light", i == selected || touch.isHovered)
        canvas.text(option, part.centerX, part.centerY, Theme.SMALL, mix(Theme.TEXT_SOFT, Theme.TEXT, light), Align.CENTER, part.width - 4f)
        if (touch.isClicked && i != selected) {
            result = i
            clickSound()
        }
    }
    return result
}

/** Largeur idéale d'un [segmented]. */
fun Ui.segmentedWidth(options: List<String>): Float =
    options.sumOf { canvas.textWidth(it, Theme.SMALL).toDouble() + 24.0 }.toFloat() + 4f

private fun Ui.segmentWidths(options: List<String>, total: Float): List<Float> {
    val natural = options.map { canvas.textWidth(it, Theme.SMALL) + 24f }
    return natural.map { it * total / natural.sum() }
}

/** Liste déroulante. [onSelect] reçoit le numéro de l'option choisie. */
fun Ui.dropdown(id: String, box: Box, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val touch = touch(id, box)
    val hover = animate("$id.hover", touch.isHovered || isOpen(id))
    canvas.roundRect(box, Theme.SMALL_RADIUS, mix(Theme.FIELD, Theme.TRACK, hover * 0.6f))
    canvas.outline(box, Theme.SMALL_RADIUS, Theme.LINE)
    canvas.text(options.getOrElse(selected) { "" }, box.x + 12f, box.centerY, Theme.SMALL, Theme.TEXT, maxWidth = box.width - 38f)
    canvas.icon(Icon.CARET_DOWN, box.right - 15f, box.centerY, 12f, Theme.TEXT_SOFT)
    if (touch.isClicked) {
        clickSound()
        open(OptionList(id, box, options, selected, onSelect))
    }
}

private class OptionList(
    override val id: String, anchor: Box,
    private val options: List<String>, private val selected: Int, private val onSelect: (Int) -> Unit
) : Popup {
    private val height = options.size * ROW + 10f
    private val anchor = anchor
    override var area = anchor
        private set

    override fun draw(ui: Ui) {
        val canvas = ui.canvas
        // Vers le haut quand il n'y a pas la place en dessous
        val below = anchor.bottom + 5f
        val y = if (below + height > canvas.height - 8f) anchor.y - 5f - height else below
        area = Box(anchor.x, maxOf(8f, y), anchor.width, height)
        canvas.glow(area.moved(0f, 6f), Theme.RADIUS, 20f, 0xAA shl 24)
        canvas.roundRect(area, Theme.RADIUS, Theme.POPUP)
        canvas.outline(area, Theme.RADIUS, Theme.TRACK)
        options.forEachIndexed { i, option ->
            val row = Box(area.x + 5f, area.y + 5f + i * ROW, area.width - 10f, ROW)
            val touch = ui.touch("$id.$i", row)
            if (touch.isHovered) canvas.roundRect(row, Theme.SMALL_RADIUS - 2f, Theme.TRACK)
            canvas.text(option, row.x + 8f, row.centerY, Theme.SMALL, if (i == selected) Theme.TEXT else Theme.TEXT_SOFT, maxWidth = row.width - 32f)
            if (i == selected) canvas.icon(Icon.CHECK, row.right - 13f, row.centerY, 13f, Theme.ACCENT)
            if (touch.isClicked) {
                ui.clickSound()
                ui.closePopup()
                onSelect(i)
            }
        }
    }

    private companion object {
        const val ROW = 26f
    }
}

/**
 * Champ de texte. Renvoie le texte affiché, modifié ou non. [hint] s'affiche quand il est vide.
 *
 * @param raw ce que l'on modifie quand ce n'est pas ce qui est affiché : un nombre sans son unité
 * @param onFinish reçoit le texte à la fin de la saisie, sauf si elle est annulée
 */
fun Ui.textField(
    id: String, box: Box, value: String, maxLength: Int,
    hint: String = "", icon: Icon? = null, style: TextStyle = Theme.BODY, align: Align = Align.LEFT,
    raw: String = value, onFinish: (String) -> Unit = {}
): String {
    val touch = touch(id, box)
    val textX = box.x + if (icon == null) 10f else 30f
    val textWidth = box.right - 10f - textX
    var editing = editor?.takeIf { it.id == id }
    if (touch.isPressed) {
        if (editing == null) startEditing(id, raw, maxLength, onFinish) else editing.moveTo(caretAt(editing.text, textX, style), keepSelection = false)
        editing = editor
        editing?.wasTouched = true
    }
    if (editing != null) {
        for (key in input.keys) editing.onKey(key, clipboard)
        input.keys.clear()
        if (editing.isFinished) stopEditing()
    }
    val focus = animate("$id.focus", editing != null)
    val hover = animate("$id.hover", touch.isHovered)
    val text = editing?.text ?: value

    canvas.roundRect(box, Theme.SMALL_RADIUS, mix(Theme.FIELD, Theme.TRACK, hover * 0.4f * (1 - focus)))
    canvas.outline(box, Theme.SMALL_RADIUS, mix(Theme.LINE, Theme.ACCENT, focus))
    if (icon != null) canvas.icon(icon, box.x + 17f, box.centerY, 14f, Theme.TEXT_FAINT)
    if (text.isEmpty() && editing == null) canvas.text(hint, textX, box.centerY, style, Theme.TEXT_FAINT, maxWidth = textWidth)
    canvas.clip(Box(textX - 1f, box.y, textWidth + 2f, box.height)) {
        when {
            editing != null -> drawEditor(editing, textX, box, textWidth, style)
            align == Align.CENTER -> canvas.text(text, textX + textWidth / 2, box.centerY, style, Theme.TEXT, Align.CENTER)
            else -> canvas.text(text, textX, box.centerY, style, Theme.TEXT, maxWidth = textWidth)
        }
    }
    return text
}

private fun Ui.drawEditor(editor: TextEditor, textX: Float, box: Box, width: Float, style: TextStyle) {
    val caretX = canvas.textWidth(editor.text.substring(0, editor.caret), style)
    // Un texte trop long glisse pour que le curseur reste visible
    val x = textX - maxOf(0f, caretX - width)
    val selection = editor.selection
    if (!selection.isEmpty()) {
        val from = canvas.textWidth(editor.text.substring(0, selection.first), style)
        val to = canvas.textWidth(editor.text.substring(0, selection.last + 1), style)
        canvas.roundRect(Box(x + from - 1f, box.centerY - 9f, to - from + 2f, 18f), 3f, Theme.ACCENT.fade(0.35f))
    }
    canvas.text(editor.text, x, box.centerY, style, Theme.TEXT)
    if (now / 530 % 2 == 0L) canvas.rect(Box(x + caretX, box.centerY - 8f, 1f, 16f), Theme.TEXT)
}

private fun Ui.caretAt(text: String, textX: Float, style: TextStyle): Int {
    val x = input.mouseX - textX
    return (0..text.length).minByOrNull { kotlin.math.abs(canvas.textWidth(text.substring(0, it), style) - x) } ?: text.length
}

// --- Défilement

/**
 * Zone qui défile à la molette. [content] reçoit le haut de son contenu et renvoie le bas : c'est ce
 * qui donne sa hauteur.
 */
fun Ui.scrollArea(id: String, area: Box, content: (Float) -> Float) {
    val scroll = scrolls.getOrPut(id) { Ui.Scroll() }
    val overflow = maxOf(0f, scroll.contentHeight - area.height)
    if (input.wheel != 0f && isHovered(area)) {
        scroll.target -= input.wheel * WHEEL_STEP
        input.wheel = 0f
    }
    scroll.target = scroll.target.coerceIn(0f, overflow)
    val offset = animate("$id.scroll", scroll.target, speed = 20f)

    canvas.clip(area) {
        val top = area.y - offset
        scroll.contentHeight = content(top) - top
    }
    if (overflow > 0f) scrollBar(id, area, scroll, offset, overflow)
}

/** Remet la zone tout en haut, sans glisser. */
fun Ui.scrollToTop(id: String) {
    scrolls.remove(id)
    forgetAnimation("$id.scroll")
}

private fun Ui.scrollBar(id: String, area: Box, scroll: Ui.Scroll, offset: Float, overflow: Float) {
    val lane = Box(area.right - 9f, area.y + 4f, 9f, area.height - 8f)
    val touch = touch("$id.bar", lane)
    val size = maxOf(28f, lane.height * area.height / scroll.contentHeight)
    if (touch.isHeld) scroll.target = ((input.mouseY - lane.y - size / 2) / (lane.height - size)).coerceIn(0f, 1f) * overflow
    val hover = animate("$id.bar.hover", touch.isHovered || touch.isHeld)
    val y = lane.y + (lane.height - size) * (offset / overflow).coerceIn(0f, 1f)
    canvas.roundRect(Box(lane.right - 5f - hover, y, 3f + hover, size), 2f, mix(Theme.TRACK, Theme.LOSS, hover))
}

private const val ICON_ROOM = 20f
private const val KNOB_RADIUS = 7f
private const val WHEEL_STEP = 60f
