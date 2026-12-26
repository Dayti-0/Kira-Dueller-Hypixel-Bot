package best.spaghetcodes.kira.bot.bots

import best.spaghetcodes.kira.bot.tuning.ParamValues
import best.spaghetcodes.kira.bot.tuning.paramSpace

/** Réglages du mode Bow. Distances en blocs, durées en millisecondes. */
class BowParams(v: ParamValues) {
    /** Temps de marche entre deux tirs : bander l'arc ralentit, c'est là qu'on est facile à toucher. */
    val shotPauseMs by v.int
    val pearlCooldownMs by v.int
    val pearlEscapeDist by v.float

    companion object {

        val BOW = paramSpace("bowduel_tuner.json") {
            param("shotPauseMs", 0, 600, 100, 200)
            param("pearlCooldownMs", 4000, 9000, 100, 6000)
            param("pearlEscapeDist", 15, 28, 0.5, 20)
        }
    }
}
