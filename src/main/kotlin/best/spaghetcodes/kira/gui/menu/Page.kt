package best.spaghetcodes.kira.gui.menu

import best.spaghetcodes.kira.core.Settings
import best.spaghetcodes.kira.gui.render.Align
import best.spaghetcodes.kira.gui.render.Box
import best.spaghetcodes.kira.gui.render.Canvas
import best.spaghetcodes.kira.gui.render.Icon
import best.spaghetcodes.kira.gui.ui.Theme
import best.spaghetcodes.kira.gui.ui.Ui
import best.spaghetcodes.kira.utils.tr

/** Ce dont chaque page a besoin pour s'afficher. */
class MenuContext(val ui: Ui, val host: MenuHost) {
    val canvas: Canvas get() = ui.canvas
    val settings: Settings get() = host.settings

    /** Un réglage a changé : il sera enregistré dès que la souris et le clavier auront fini. */
    var hasUnsavedChanges = false
        private set

    fun settingChanged() {
        hasUnsavedChanges = true
    }

    fun save() {
        if (!hasUnsavedChanges) return
        hasUnsavedChanges = false
        settings.save()
    }
}

/** Une page du menu. Son titre est le texte `kira.page.<id>`. */
abstract class Page(val id: String, val icon: Icon) {

    /** Dessine la page dans une colonne qui commence à [top], et renvoie le bas de son contenu. */
    abstract fun draw(menu: MenuContext, column: Box, top: Float): Float

    val title: String
        get() = tr("kira.page.$id")

    protected fun card(menu: MenuContext, box: Box) {
        menu.canvas.roundRect(box, Theme.RADIUS, Theme.CARD)
    }

    protected fun heading(menu: MenuContext, column: Box, top: Float, text: String): Float {
        menu.canvas.text(text, column.x + 2f, top + 9f, Theme.HEADING, Theme.TEXT, maxWidth = column.width)
        return top + HEADING_HEIGHT
    }

    /** Un chiffre important et ce qu'il mesure. */
    protected fun tile(menu: MenuContext, box: Box, label: String, value: String, icon: Icon, iconColor: Int = Theme.TEXT_FAINT) {
        card(menu, box)
        menu.canvas.text(label, box.x + 16f, box.y + 22f, Theme.SMALL, Theme.TEXT_SOFT, maxWidth = box.width - 48f)
        menu.canvas.text(value, box.x + 16f, box.y + 49f, Theme.NUMBER, Theme.TEXT, maxWidth = box.width - 24f)
        menu.canvas.icon(icon, box.right - 22f, box.y + 22f, 16f, iconColor)
    }

    /** Range [count] éléments sur une ligne, de largeur égale. */
    protected inline fun row(column: Box, top: Float, height: Float, count: Int, gap: Float = GAP, draw: (Int, Box) -> Unit) {
        val width = (column.width - gap * (count - 1)) / count
        for (i in 0 until count) draw(i, Box(column.x + i * (width + gap), top, width, height))
    }

    /** Message centré quand il n'y a rien à montrer. */
    protected fun emptyMessage(menu: MenuContext, box: Box, text: String) =
        menu.canvas.text(text, box.centerX, box.centerY, Theme.BODY, Theme.TEXT_FAINT, Align.CENTER, box.width - 32f)

    companion object {
        const val GAP = 12f
        const val HEADING_HEIGHT = 28f
        const val SECTION_GAP = 22f
        const val TILE_HEIGHT = 72f
    }
}
