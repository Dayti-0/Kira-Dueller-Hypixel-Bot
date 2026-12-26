package best.spaghetcodes.kira.bot.bots

import best.spaghetcodes.kira.bot.features.fixedRodTimings
import best.spaghetcodes.kira.bot.tuning.ParamValues
import best.spaghetcodes.kira.bot.tuning.paramSpace

/** Réglages propres au mode OP, à part ceux de la canne. Distances en blocs, durées en millisecondes. */
class OpParams(v: ParamValues) {
    val longStrafeChance by v.int
    val feetSplashSafeDistance by v.float
    val feetSplashRetreatMaxMs by v.int
    val secondRegenGapDelayMs by v.int

    companion object {

        val OP = paramSpace("op_tuner.json") {
            param("longStrafeChance", 10, 45, 5, 30)
            param("rodCdCloseMsBase", 300, 420, 20, 320)
            param("rodCdBiasMax", 1.05, 1.3, 0.03, 1.2)
            param("rodBanMeleeDist", 3.5, 4.5, 0.1, 4)
            param("rodCloseMin", 1.6, 2.6, 0.1, 2)
            param("rodCloseMax", 2.6, 4, 0.1, 3.2)
            param("rodMainMin", 2.5, 4, 0.15, 3.5)
            param("rodMainMax", 5, 7.2, 0.1, 6)
            param("rodInterceptMin", 4.5, 6.5, 0.1, 5.8)
            param("rodInterceptMax", 6, 7.6, 0.1, 7.2)
            param("rodMaxRangeHard", 6.2, 7.8, 0.1, 7.2)
            param("rodMidInstantMin", 4.8, 6.4, 0.1, 5.5)
            param("rodMidInstantMax", 6, 7.6, 0.1, 7)
            param("farThreshold", 9, 13, 0.2, 11)
            param("stillFrameThreshold", 0.008, 0.02, 0.001, 0.014)
            param("stillFramesNeeded", 6, 14, 2, 10)
            param("bowSlowThreshold", 0.04, 0.12, 0.005, 0.08)
            param("bowSlowFramesNeeded", 2, 6, 1, 3)
            param("feetSplashSafeDistance", 4.5, 6.5, 0.1, 5.8)
            param("feetSplashRetreatMaxMs", 500, 1100, 40, 800)
            param("secondRegenGapDelayMs", 20000, 45000, 1000, 25000)

            fixedRodTimings()
        }
    }
}
