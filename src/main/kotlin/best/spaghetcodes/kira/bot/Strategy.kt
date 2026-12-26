package best.spaghetcodes.kira.bot

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.core.Settings
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.utils.Clock
import best.spaghetcodes.kira.utils.EntityUtils
import best.spaghetcodes.kira.utils.Task
import best.spaghetcodes.kira.utils.Tasks
import net.minecraft.entity.player.EntityPlayer

/**
 * Façon de jouer un mode.
 *
 * Une nouvelle instance est créée à chaque partie : aucun compteur ni verrou ne peut déborder
 * d'un combat sur le suivant. Tout est appelé sur le thread du jeu.
 */
abstract class Strategy(protected val match: Match) {

    protected val settings: Settings
        get() = Kira.settings

    /** Le duel commence. L'adversaire n'est pas forcément déjà visible. */
    open fun onStart() {}

    open fun onOpponentFound() {}

    /** Remplace [onTick] tant que l'adversaire n'est pas visible. */
    open fun onSearch(player: EntityPlayer) {}

    /** Appelé deux fois par tick (début et fin) tant que l'adversaire est visible. */
    abstract fun onTick(player: EntityPlayer, opponent: EntityPlayer, distance: Float)

    open fun onHitLanded() {}

    /** Le duel est terminé. [won] vaut null si le résultat est inconnu, par exemple après un départ. */
    open fun onEnd(won: Boolean?) {}

    protected fun now(): Long = Clock.now()

    /** Distance à l'adversaire en ce moment, sans la hauteur. Très grande s'il n'est pas visible. */
    protected fun distanceToOpponent(): Float {
        val player = mc.thePlayer ?: return Float.MAX_VALUE
        return match.opponent?.let { EntityUtils.getDistanceNoY(player, it) } ?: Float.MAX_VALUE
    }

    /** Prévoit un geste, abandonné d'office si le combat se termine avant. */
    protected fun after(delayMs: Int, action: () -> Unit): Task = Tasks.match.after(delayMs, action)
}
