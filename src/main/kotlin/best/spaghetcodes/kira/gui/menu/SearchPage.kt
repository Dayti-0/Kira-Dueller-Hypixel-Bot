package best.spaghetcodes.kira.gui.menu

import best.spaghetcodes.kira.gui.render.Box
import best.spaghetcodes.kira.gui.render.Icon
import best.spaghetcodes.kira.gui.render.mix
import best.spaghetcodes.kira.gui.settings.Setting
import best.spaghetcodes.kira.gui.settings.SettingsSection
import best.spaghetcodes.kira.gui.ui.Theme
import best.spaghetcodes.kira.utils.tr
import java.text.Normalizer

/** Résultats de la recherche : les pages et les réglages qui contiennent tous les mots tapés. */
class SearchPage(
    private val pages: List<Page>, private val sections: List<SettingsSection>, private val open: (Page) -> Unit
) : Page("search", Icon.SEARCH) {

    var query = ""

    override fun draw(menu: MenuContext, column: Box, top: Float): Float {
        val search = Search(query)
        val foundPages = pages.filter { search.matches(it.title) }
        val foundSections = sections.map { it to search.settingsIn(it, menu) }.filter { it.second.isNotEmpty() }
        if (foundPages.isEmpty() && foundSections.isEmpty()) {
            val box = Box(column.x, top, column.width, 96f)
            card(menu, box)
            emptyMessage(menu, box, tr("kira.search.empty", query))
            return box.bottom
        }
        var y = top
        for (page in foundPages) y = pageRow(menu, Box(column.x, y, column.width, 44f), page) + 10f
        if (foundPages.isNotEmpty()) y += SECTION_GAP - 10f
        for ((section, settings) in foundSections) y = SettingRows.section(menu, column, y, section, settings) + SECTION_GAP
        return y - SECTION_GAP
    }

    private fun pageRow(menu: MenuContext, box: Box, page: Page): Float {
        val canvas = menu.canvas
        val touch = menu.ui.touch("search.${page.id}", box)
        val hover = menu.ui.animate("search.${page.id}.hover", touch.isHovered)
        canvas.roundRect(box, Theme.RADIUS, mix(Theme.CARD, Theme.CARD_HOVER, hover))
        canvas.icon(page.icon, box.x + 25f, box.centerY, 16f, mix(Theme.TEXT_FAINT, Theme.TEXT, hover))
        canvas.text(page.title, box.x + 44f, box.centerY, Theme.LABEL, Theme.TEXT, maxWidth = box.width - 80f)
        canvas.icon(Icon.CARET_RIGHT, box.right - 20f, box.centerY, 13f, Theme.TEXT_FAINT)
        if (touch.isClicked) {
            menu.ui.clickSound()
            open(page)
        }
        return box.bottom
    }
}

/** Compare des textes aux mots de [query], sans tenir compte des accents ni des majuscules. */
class Search(query: String) {

    private val words = simplify(query).split(" ").filter { it.isNotEmpty() }

    fun matches(vararg texts: String): Boolean {
        val text = texts.joinToString(" ", transform = ::simplify)
        return words.isNotEmpty() && words.all { it in text }
    }

    /**
     * Les réglages de [section] qui correspondent. Si l'un d'eux est caché, toute la section est donnée :
     * on y trouve l'interrupteur qui le fera apparaître.
     */
    fun settingsIn(section: SettingsSection, menu: MenuContext): List<Setting> {
        val title = tr("kira.section.${section.id}")
        val found = section.settings.filter { matches(title, tr("kira.setting.${it.id}"), tr("kira.setting.${it.id}.info")) }
        return if (found.all { it.isVisible(menu.settings) }) found else section.settings
    }

    private fun simplify(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).filter { Character.getType(it) != ACCENT }

    private companion object {
        const val ACCENT = Character.NON_SPACING_MARK.toInt()
    }
}
