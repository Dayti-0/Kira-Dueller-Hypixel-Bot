package best.spaghetcodes.kira.bot.features

/**
 * Quand lancer une boule de neige comme un hameçon : pour arrêter l'adversaire qui vient, et le frapper à l'arrivée.
 *
 * Réglé avec le simulateur, kit Troll. Ne dépend pas de Minecraft.
 */
object BallTiming {
    /** De plus près, l'épée ; de plus loin, trop de boules manqueraient. */
    val RANGE = 5f..13f

    /** D'un lancer au suivant, quand le premier a manqué. */
    const val PAUSE_MS = 300L

    /**
     * @param hurtTime ticks pendant lesquels l'adversaire est encore protégé du coup d'avant
     * @param speedAway vitesse à laquelle il s'éloigne, en blocs par tick
     * @param hasTurnedBack il regarde à l'opposé du bot
     */
    fun isRight(distance: Float, hurtTime: Int, speedAway: Double, hasTurnedBack: Boolean): Boolean {
        // La boule doit l'atteindre juste après sa protection
        if (distance !in RANGE || hurtTime > distance / SPEED + EARLY_TICKS) return false
        // Repoussé par un coup, il va revenir. Sinon il s'enfuit : le repousser l'aiderait à partir, et userait les boules pour rien
        return speedAway <= LEAVING || hurtTime > 0 && !hasTurnedBack
    }

    private const val SPEED = 1.5f

    /** Le temps de prendre la boule en main et que le serveur la voie partir. */
    private const val EARLY_TICKS = 4

    /** Il s'éloigne pour de bon. */
    const val LEAVING = 0.05
}
