package best.spaghetcodes.kira.stats

import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date

/**
 * Historique des parties, une ligne par partie, dans un fichier qui s'ouvre avec Excel ou LibreOffice.
 */
internal class MatchHistory(private val file: File, private val now: () -> Date = ::Date) {

    // Parties pas encore écrites : Windows refuse l'écriture tant que le fichier est ouvert dans Excel
    private val pending = mutableListOf<String>()

    @Synchronized
    fun add(win: Boolean, category: String) {
        val moment = now()
        pending += listOf(
            SimpleDateFormat("yyyy-MM-dd").format(moment),
            SimpleDateFormat("HH:mm:ss").format(moment),
            category,
            if (win) "victoire" else "défaite"
        ).joinToString(SEPARATOR)

        try {
            file.absoluteFile.parentFile.mkdirs()
            if (file.length() == 0L) file.writeText(HEADER)
            file.appendText(pending.joinToString("") { it + NEW_LINE })
            pending.clear()
        } catch (e: IOException) {
            println("Match history not written yet, will retry after the next game: ${e.message}")
        }
    }

    private companion object {
        const val SEPARATOR = ";"
        const val NEW_LINE = "\r\n"

        // Le premier caractère (BOM) indique à Excel que les accents sont en UTF-8
        const val HEADER = "\uFEFFdate;heure;mode;résultat$NEW_LINE"
    }
}
