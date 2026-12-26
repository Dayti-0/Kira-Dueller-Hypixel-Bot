package best.spaghetcodes.kira.bot.bots

import best.spaghetcodes.kira.bot.features.fixedRodTimings
import best.spaghetcodes.kira.bot.tuning.ParamValues
import best.spaghetcodes.kira.bot.tuning.paramSpace

/** Réglages du mode Blitz. Distances en blocs. */
class BlitzParams(v: ParamValues) {
    val jumpAggroDist by v.float
    val stopForwardDist by v.float
    val stopForwardComboDist by v.float

    /** Points de vie en dessous desquels se soigner. */
    val healHealth = v["potionHpThreshold"].toFloat()

    companion object {

        val BLITZ = paramSpace("blitz_tuner.json") {
            param("jumpAggroDist", 2.5, 4, 0.1, 3)
            param("stopForwardDist", 0.8, 1.6, 0.05, 1.2)
            param("stopForwardComboDist", 2, 3.5, 0.05, 2.5)
            param("potionHpThreshold", 10, 18, 0.5, 14)

            // Seuls certains kits ont une canne : elle garde les réglages de départ du mode OP
            fixed("rodCdCloseMsBase", 320)
            fixed("rodCdBiasMax", 1.2)
            fixed("rodBanMeleeDist", 4)
            fixed("rodCloseMin", 2)
            fixed("rodCloseMax", 3.2)
            fixed("rodMainMin", 3.5)
            fixed("rodMainMax", 6)
            fixed("rodInterceptMin", 5.8)
            fixed("rodInterceptMax", 7.2)
            fixed("rodMaxRangeHard", 7.2)
            fixed("rodMidInstantMin", 5.5)
            fixed("rodMidInstantMax", 7)
            fixed("farThreshold", 11)
            fixedRodTimings()
        }
    }
}
