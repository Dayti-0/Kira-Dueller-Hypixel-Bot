package best.spaghetcodes.kira.bot.bots

import best.spaghetcodes.kira.bot.tuning.ParamValues
import best.spaghetcodes.kira.bot.tuning.paramSpace

/** Réglages du mode Bow. */
class BowParams(v: ParamValues) {
    /** Distance gardée avec l'adversaire, en blocs. Plus loin, on esquive mieux mais on touche moins. */
    val fightDistance by v.float

    companion object {

        val BOW = paramSpace("bowduel_tuner.json") {
            param("fightDistance", 14, 34, 1, 24)
        }
    }
}
