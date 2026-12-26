package best.spaghetcodes.kira.gametest

import best.spaghetcodes.kira.core.KiraLog
import best.spaghetcodes.kira.core.mc
import net.minecraft.client.gui.GuiChat

/** Une étape de l'essai avance d'un pas par tick : elle attend avec `yield`, sans jamais bloquer le jeu. */
typealias Steps = SequenceScope<Unit>

suspend fun Steps.pause(ms: Long) {
    val end = System.currentTimeMillis() + ms
    while (System.currentTimeMillis() < end) yield(Unit)
}

/** Attend que [condition] soit vraie, pendant [seconds] secondes au plus. */
suspend fun Steps.expect(what: String, seconds: Int, condition: () -> Boolean): Boolean {
    val end = System.currentTimeMillis() + seconds * 1000L
    while (!condition()) {
        if (System.currentTimeMillis() > end) return Report.check(what, false, "toujours pas après $seconds s")
        yield(Unit)
    }
    return Report.check(what, true)
}

/** Envoie [text] depuis le chat du jeu, avec la vraie touche Entrée. */
suspend fun Steps.say(text: String) {
    mc.displayGuiScreen(GuiChat(text))
    pause(500)
    RealInput.press("Return")
}

private var knownErrors = 0

/** Kira note lui-même ses erreurs : il ne doit pas y en avoir de nouvelle. */
fun noErrors(moment: String) {
    val count = KiraLog.errorCount - knownErrors
    knownErrors = KiraLog.errorCount
    val last = KiraLog.recent().lastOrNull { it.level == KiraLog.Level.ERROR }?.message
    Report.check("Aucune erreur de Kira $moment", count == 0, if (count == 0) null else "$count, dont : $last")
}
