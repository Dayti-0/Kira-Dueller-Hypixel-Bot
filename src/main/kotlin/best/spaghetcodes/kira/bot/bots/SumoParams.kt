package best.spaghetcodes.kira.bot.bots

import best.spaghetcodes.kira.bot.tuning.ParamValues
import best.spaghetcodes.kira.bot.tuning.paramSpace

/** Réglages du mode Sumo. Distances en blocs, durées en millisecondes. */
class SumoParams(v: ParamValues) {

    // Sauts
    val startHopDelayMs by v.int
    val blockZoneLockMs by v.int
    val rearmInnerDist by v.float
    val zoneRearmDelayMs by v.int

    // Coups
    val attackStartDist by v.float
    val attackLatchMs by v.int
    val hardAttackDist by v.float
    val preAimDot by v.double
    val wTapShortMs by v.int
    val wTapLongMs by v.int
    val postHitDriveMs by v.int

    // Avancer, et ne pas tomber
    val stopForwardDist by v.float
    val reForwardDist by v.float
    val edgeProbeFar by v.float
    val predictiveProbeBonus by v.float
    val startAntivoidDisableMs by v.int

    // Pas de côté
    val strafePeriodMs by v.int
    val centerBiasIntervalMs by v.int
    val antiStallEps by v.float
    val antiStallDelayMs by v.int

    companion object {

        val SUMO = paramSpace("sumo_tuner.json") {
            param("startHopDelayMs", 40, 320, 20, 60)
            param("blockZoneLockMs", 400, 900, 10, 600)
            param("rearmInnerDist", 5.6, 6.8, 0.05, 6.2)
            param("zoneRearmDelayMs", 1000, 2400, 20, 1400)
            param("attackStartDist", 3.8, 4.6, 0.02, 4.05)
            param("attackLatchMs", 180, 260, 5, 220)
            param("hardAttackDist", 4.6, 5.1, 0.02, 4.9)
            param("preAimDot", 0.92, 0.995, 0.005, 0.96)
            param("wTapShortMs", 40, 80, 5, 50)
            param("wTapLongMs", 90, 130, 5, 100)
            param("postHitDriveMs", 100, 220, 10, 140)
            param("stopForwardDist", 1, 1.4, 0.01, 1.18)
            param("reForwardDist", 1.6, 2.6, 0.02, 2)
            param("edgeProbeFar", 2, 4, 0.1, 3)
            param("predictiveProbeBonus", 0, 1, 0.05, 0.6)
            param("startAntivoidDisableMs", 400, 900, 50, 600)
            param("strafePeriodMs", 350, 650, 15, 575)
            param("centerBiasIntervalMs", 200, 420, 10, 300)
            param("antiStallEps", 0.005, 0.03, 0.001, 0.01)
            param("antiStallDelayMs", 260, 520, 10, 380)
        }
    }
}
