package best.spaghetcodes.kira.utils

import java.util.Locale
import kotlin.math.roundToInt

/** Façon d'écrire les nombres et les durées dans la langue du jeu. */
object Format {

    /** Au plus [decimals] chiffres après la virgule, sans zéro inutile. */
    fun number(value: Float, decimals: Int = 0): String {
        val text = String.format(Locale.ROOT, "%.${decimals}f", value)
        return localized(if (decimals == 0) text else text.trimEnd('0').trimEnd('.'))
    }

    /** [share] va de 0 à 1. Un tiret remplace un pourcentage inconnu. */
    fun percent(share: Float?): String = if (share == null) "–" else tr("kira.format.percent", (share * 100).roundToInt())

    /** Victoires par défaite, toujours avec deux décimales : « 1,50 ». */
    fun ratio(value: Float): String = localized(String.format(Locale.ROOT, "%.2f", value))

    /** « 1 h 05 », « 12 min », « 45 s ». */
    fun duration(ms: Long): String {
        val minutes = ms / 60_000
        return when {
            minutes >= 60 -> tr("kira.format.hours", minutes / 60, String.format(Locale.ROOT, "%02d", minutes % 60))
            minutes >= 1 -> tr("kira.format.minutes", minutes)
            else -> tr("kira.format.seconds", ms / 1000)
        }
    }

    /** Durée d'un duel : « 1:05 ». */
    fun clock(ms: Long): String = String.format(Locale.ROOT, "%d:%02d", ms / 60_000, ms / 1000 % 60)

    /** « À l'instant », « Il y a 5 min », « Il y a 3 h », « Il y a 2 j ». */
    fun ago(ms: Long): String {
        val minutes = ms / 60_000
        return when {
            minutes < 1 -> tr("kira.format.now")
            minutes < 60 -> tr("kira.format.ago", tr("kira.format.minutes", minutes))
            minutes < 48 * 60 -> tr("kira.format.ago", tr("kira.format.wholeHours", minutes / 60))
            else -> tr("kira.format.ago", tr("kira.format.days", minutes / 60 / 24))
        }
    }

    fun games(count: Int): String = tr(if (count == 1) "kira.format.game" else "kira.format.games", count)

    private fun localized(number: String) = number.replace(".", tr("kira.format.decimal"))
}
