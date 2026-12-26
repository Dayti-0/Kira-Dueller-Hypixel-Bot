package best.spaghetcodes.kira.bot

import net.minecraft.entity.player.EntityPlayer

/** Ce que le bot sait du duel en cours. Un nouvel objet est créé à chaque partie. */
class Match(val mode: BotMode, val startedAt: Long) {

    var opponent: EntityPlayer? = null
        internal set

    var opponentName: String? = null
        internal set

    /** Coups donnés d'affilée sans en prendre, remis à zéro quand l'adversaire s'éloigne. */
    var combo = 0
        internal set

    /** Coups reçus d'affilée sans en rendre, remis à zéro de la même façon. */
    var opponentCombo = 0
        internal set

    /** Heure du dernier coup donné et du dernier coup reçu, 0 s'il n'y en a pas encore eu. */
    var lastHitLandedAt = 0L
        private set
    var lastHitTakenAt = 0L
        private set

    var hitsLanded = 0
        private set
    var hitsTaken = 0
        private set

    val hasContact: Boolean
        get() = hitsLanded + hitsTaken > 0

    /** Vrai dès qu'un des deux joueurs a bandé un arc. */
    var bowSeen = false
        internal set

    /** Distance à l'adversaire au tick précédent, 0 s'il n'était pas visible. */
    var previousDistance = 0f
        internal set

    /** Vrai si le duel est gagné, faux s'il est perdu, null tant que le résultat n'est pas connu. */
    var won: Boolean? = null
        internal set

    /**
     * Note de la partie pour l'apprentissage, entre 0 et 1 : le résultat compte pour 70 %, la part
     * des coups donnés pour le reste. Une victoire serrée vaut moins qu'une victoire facile.
     */
    fun score(won: Boolean): Double {
        val hitShare = if (hasContact) hitsLanded.toDouble() / (hitsLanded + hitsTaken) else 0.5
        return (if (won) 0.7 else 0.0) + 0.3 * hitShare
    }

    internal fun hitLanded(now: Long) {
        lastHitLandedAt = now
        hitsLanded++
        combo++
        opponentCombo = 0
    }

    internal fun hitTaken(now: Long) {
        lastHitTakenAt = now
        hitsTaken++
        combo = 0
        opponentCombo++
    }

    /** À appeler après la stratégie, une fois par passage. */
    internal fun endOfTick(distance: Float) {
        if (distance > COMBO_BREAK_DISTANCE) {
            combo = 0
            opponentCombo = 0
        }
        previousDistance = distance
    }

    private companion object {
        const val COMBO_BREAK_DISTANCE = 5f
    }
}
