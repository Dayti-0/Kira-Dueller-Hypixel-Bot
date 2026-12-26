package best.spaghetcodes.kira.bot.bots

import best.spaghetcodes.kira.bot.tuning.ParamValues
import best.spaghetcodes.kira.bot.tuning.paramSpace

/** Réglages du mode Combo. Distances en blocs, durées en millisecondes. */
class ComboParams(v: ParamValues) {
    val farJumpCooldownMs by v.int
    val quickPearlDistanceMin by v.float
    val defensivePearlMinMotionY by v.double

    companion object {

        val COMBO = paramSpace("combo_tuner.json") {
            param("farJumpCooldownMs", 420, 720, 20, 540)
            param("quickPearlDistanceMin", 20, 28, 0.5, 24)
            param("defensivePearlMinMotionY", 0.12, 0.2, 0.01, 0.15)
        }
    }
}
