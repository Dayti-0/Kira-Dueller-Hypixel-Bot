package best.spaghetcodes.kira.gui.ui

import best.spaghetcodes.kira.gui.render.FontFace
import best.spaghetcodes.kira.gui.render.TextStyle

/**
 * Couleurs et textes de l'interface, tirés du logo : bleu nuit, gris acier et rouge lumineux.
 *
 * Le rouge ne sert qu'à ce qui est actif ou à faire ; les victoires sont vertes et les défaites grises,
 * pour ne jamais confondre les deux.
 */
object Theme {
    val WINDOW = rgb(0x0C0F18)
    val SIDEBAR = rgb(0x080A11)
    val CARD = rgb(0x151A28)
    val CARD_HOVER = rgb(0x1B2134)
    val FIELD = rgb(0x0D111C)
    val TRACK = rgb(0x2B3249)
    val LINE = rgb(0x232A3D)
    val POPUP = rgb(0x1C2235)

    val TEXT = rgb(0xECEEF5)
    val TEXT_SOFT = rgb(0xA6AFC4)
    val TEXT_FAINT = rgb(0x8590A8)
    val ON_ACCENT = rgb(0xFFFFFF)

    val ACCENT = rgb(0xF0353F)
    val ACCENT_TOP = rgb(0xDE2F3A)
    val ACCENT_BOTTOM = rgb(0xBF2330)

    val WIN = rgb(0x35C08E)
    val WIN_TRACK = rgb(0x1C3A35)
    val LOSS = rgb(0x5D6883)
    val WARNING = rgb(0xF2B13C)

    val HERO = TextStyle(FontFace.SEMIBOLD, 30f)
    val NUMBER = TextStyle(FontFace.SEMIBOLD, 22f)
    val TITLE = TextStyle(FontFace.SEMIBOLD, 18f)
    val HEADING = TextStyle(FontFace.SEMIBOLD, 13.5f)
    val LABEL = TextStyle(FontFace.MEDIUM, 13f)
    val BODY = TextStyle(FontFace.REGULAR, 12.5f)
    val SMALL = TextStyle(FontFace.MEDIUM, 11.5f)

    const val RADIUS = 10f
    const val SMALL_RADIUS = 7f

    private fun rgb(value: Int): Int = value or (0xFF shl 24)
}
