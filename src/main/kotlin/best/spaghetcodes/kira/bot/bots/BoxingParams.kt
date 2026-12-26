package best.spaghetcodes.kira.bot.bots

import best.spaghetcodes.kira.bot.tuning.ParamValues
import best.spaghetcodes.kira.bot.tuning.paramSpace

/** Réglages du mode Boxing. Distances en blocs, durées en millisecondes. */
class BoxingParams(v: ParamValues) {

    // Sauts
    val jumpCooldownMs by v.int
    val warmupDistanceStop by v.float
    val warmupJumpEvery = v.ints("warmupJumpEveryMin", "warmupJumpEveryMax")

    // Distance à tenir
    val comboLock = v.ints("comboLockMin", "comboLockMax")
    val targetDistCombo = v.floats("targetDistComboMin", "targetDistComboMax")
    val targetDistNeutralMin by v.float
    val targetDistRecovery = v.floats("stopForwardCloseDistDefault", "resumeForwardDistDefault")
    val kbRecoveryMs by v.int

    // Pas de côté
    val burstFlip = v.ints("burstFlipMin", "burstFlipMax")
    val burstWindow = v.ints("burstWindowMin", "burstWindowMax")
    val holdWindow = v.ints("holdWindowMin", "holdWindowMax")

    companion object {

        val BOXING = paramSpace("boxing_tuner.json") {
            param("jumpCooldownMs", 700, 1200, 10, 900)
            param("warmupDistanceStop", 6, 8, 0.1, 7)
            param("warmupJumpEveryMin", 200, 320, 5, 240)
            param("warmupJumpEveryMax", 320, 480, 5, 380)
            param("comboLockMin", 480, 720, 5, 560)
            param("comboLockMax", 640, 900, 5, 760)
            param("targetDistComboMin", 0.9, 1.2, 0.01, 1.08)
            param("targetDistComboMax", 1.3, 1.7, 0.01, 1.5)
            param("targetDistNeutralMin", 1.5, 2, 0.01, 1.75)
            param("stopForwardCloseDistDefault", 0.95, 1.3, 0.01, 1.1)
            param("resumeForwardDistDefault", 1.4, 1.9, 0.01, 1.6)
            param("kbRecoveryMs", 600, 1400, 50, 1100)
            param("burstFlipMin", 40, 80, 1, 55)
            param("burstFlipMax", 80, 130, 1, 95)
            param("burstWindowMin", 180, 320, 5, 240)
            param("burstWindowMax", 320, 480, 5, 380)
            param("holdWindowMin", 160, 300, 5, 220)
            param("holdWindowMax", 280, 420, 5, 340)
        }
    }
}
