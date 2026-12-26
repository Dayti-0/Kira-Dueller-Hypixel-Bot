package best.spaghetcodes.kira.bot.bots

import best.spaghetcodes.kira.bot.tuning.ParamValues
import best.spaghetcodes.kira.bot.tuning.paramSpace

/** Réglages du mode Combo. Distances en blocs, durées en millisecondes. */
class ComboParams(v: ParamValues) {
    val closeInnerThreshold by v.float
    val closeMidThreshold by v.float
    val closeInnerDelayMs by v.int
    val closeMidDelayMs by v.int
    val closeFarDelayMs by v.int
    val farJumpCooldownMs by v.int
    val quickPearlDistanceMin by v.float
    val defensivePearlMinMotionY by v.double

    companion object {

        val COMBO = paramSpace("combo_tuner.json") {
            param("closeInnerThreshold", 1.1, 1.8, 0.05, 1.4)
            param("closeMidThreshold", 1.6, 2.4, 0.05, 2)
            param("closeInnerDelayMs", 260, 420, 10, 340)
            param("closeMidDelayMs", 200, 320, 10, 260)
            param("closeFarDelayMs", 160, 280, 10, 200)
            param("farJumpCooldownMs", 420, 720, 20, 540)
            param("quickPearlDistanceMin", 20, 28, 0.5, 24)
            param("defensivePearlMinMotionY", 0.12, 0.2, 0.01, 0.15)
        }
    }
}
