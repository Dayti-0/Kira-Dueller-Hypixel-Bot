package best.spaghetcodes.kira.gametest

import best.spaghetcodes.kira.core.mc
import org.apache.logging.log4j.LogManager
import java.io.File

/** Les résultats de l'essai, écrits au fur et à mesure dans essai/resultats.txt et dans le journal du jeu. */
object Report {

    val folder = File(mc.mcDataDir, "essai").apply { mkdirs() }

    private val file = File(folder, "resultats.txt")
    private val logger = LogManager.getLogger("Essai")
    private val lines = ArrayList<String>()
    private var passed = 0
    private var failed = 0

    val hasFailures: Boolean
        get() = failed > 0

    fun title(text: String) = write("== $text")

    fun note(text: String) = write("       $text")

    fun check(what: String, isOk: Boolean, detail: Any? = null): Boolean {
        if (isOk) passed++ else failed++
        write((if (isOk) "OK     " else "ECHEC  ") + what + if (detail == null) "" else " : $detail")
        return isOk
    }

    fun error(what: String, error: Throwable) {
        logger.error(what, error)
        check(what, false, error)
    }

    /** Dernière ligne : le script qui a lancé le jeu la cherche pour savoir si l'essai est allé au bout. */
    fun finish() = write("TERMINE : $passed reussites, $failed echecs")

    private fun write(line: String) {
        lines += line
        logger.info(line)
        file.writeText(lines.joinToString("\n", postfix = "\n"))
    }
}
