package best.spaghetcodes.kira.gametest

import best.spaghetcodes.kira.bot.Bot
import best.spaghetcodes.kira.bot.player.Key
import best.spaghetcodes.kira.bot.player.Mouse
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.utils.EntityUtils
import java.io.File
import java.util.Locale

/**
 * Le déroulé d'un duel, une ligne par tick : de quoi comprendre un combat raté sans l'avoir vu.
 *
 * Colonnes : tick, distance vue par le joueur, distance réelle, objet tenu, touches enfoncées, adversaire
 * dans le viseur, temps de recul des deux joueurs, vie des deux, puis coups d'épée, de canne, de flèche et reçus,
 * la cadence des clics, et les ticks d'affilée passés dans le feu.
 */
class Trace(private val name: String) {

    private val lines = ArrayList<String>()

    fun add(duel: Duel) {
        val player = mc.thePlayer ?: return
        val opponent = Bot.match?.opponent
        val seen = opponent?.let { EntityUtils.getDistanceNoY(player, it) } ?: -1f
        val keys = KEYS.entries.joinToString("") { (key, letter) -> if (key.binding.isKeyDown) letter else "." }
        val target = if (mc.objectMouseOver?.entityHit != null) "X" else "."
        val (health, rivalHealth) = duel.healths
        lines += "%4d %5.2f %5.2f %d %s %s %2d %2d %5.1f %5.1f %2d %2d %2d %2d %2d %2d".format(
            Locale.ROOT, duel.fightTicks, seen, duel.distance, player.inventory.currentItem, keys, target,
            player.hurtTime, opponent?.hurtTime ?: 0, health, rivalHealth,
            duel.swordHits, duel.rodHits, duel.arrowHits, duel.hitsTaken, Mouse.clicksPerSecond, duel.burnFor
        )
    }

    fun save() = File(Report.folder, "deroule-$name.txt").writeText(lines.joinToString("\n", postfix = "\n"))

    private companion object {
        val KEYS = mapOf(
            Key.FORWARD to "F", Key.BACK to "B", Key.LEFT to "L", Key.RIGHT to "R",
            Key.JUMP to "J", Key.SPRINT to "S", Key.SNEAK to "N", Key.USE to "U"
        )
    }
}
