package best.spaghetcodes.kira.bot.bots

import best.spaghetcodes.kira.bot.tuning.ParamValues
import best.spaghetcodes.kira.bot.tuning.paramSpace

/** Réglages communs aux deux façons de jouer Classic. Distances en blocs, durées en millisecondes. */
class ClassicParams(v: ParamValues) {

    // Arc
    val bowMinUseDist by v.float
    val bowCancelCloseDist by v.float
    val bowAimPitchBias by v.float
    val openVolleyMax by v.int
    val openSpacing = v.ints("openSpacingMin", "openSpacingMax")
    val openShotMinDist by v.float
    val reactiveCdMs by v.int
    val reserveTightMs by v.int
    val earlyReserve by v.int
    val midReserve by v.int

    // Observation de l'adversaire
    val stillFrameThreshold by v.double
    val stillFramesNeeded by v.int
    val bowSlowThreshold by v.double
    val bowSlowFramesNeeded by v.int

    // Canne
    val rodCdCloseMsBase by v.int
    val rodCdBiasMax by v.float
    val rodBanMeleeDist by v.float
    val rodClose = v.floats("rodCloseMin", "rodCloseMax")
    val rodMain = v.floats("rodMainMin", "rodMainMax")
    val rodIntercept = v.floats("rodInterceptMin", "rodInterceptMax")
    val rodMidInstant = v.floats("rodMidInstantMin", "rodMidInstantMax")
    val rodMaxRangeHard by v.float
    val farThreshold by v.float
    val reentryRodGraceMs by v.int
    val rodHoldMid = v.ints("rodHoldMidMinMs", "rodHoldMidMaxMs")
    val rodAntiSpamClosePassive = v.ints("rodAntiSpamClosePassiveMin", "rodAntiSpamClosePassiveMax")
    val rodAntiSpamMidPassive = v.ints("rodAntiSpamMidPassiveMin", "rodAntiSpamMidPassiveMax")
    val rodAntiSpamFarPassive = v.ints("rodAntiSpamFarPassiveMin", "rodAntiSpamFarPassiveMax")
    val rodAntiSpamCloseActive = v.ints("rodAntiSpamCloseActiveMin", "rodAntiSpamCloseActiveMax")
    val rodAntiSpamMidActive = v.ints("rodAntiSpamMidActiveMin", "rodAntiSpamMidActiveMax")
    val rodAntiSpamFarActive = v.ints("rodAntiSpamFarActiveMin", "rodAntiSpamFarActiveMax")

    // Parade à l'épée
    val parryCloseCancelDist by v.float
    val parryCooldownMs by v.int
    val parryHold = v.ints("parryHoldMinMs", "parryHoldMaxMs")
    val parryJumpCd by v.int
    val allowParryDelayMs by v.int

    // Au corps à corps
    val closeBurstWindow = v.ints("closeBurstWindowMinMs", "closeBurstWindowMaxMs")
    val closeBurstFlip = v.ints("closeBurstFlipMinMs", "closeBurstFlipMaxMs")
    val closeHoldWindow = v.ints("closeHoldWindowMinMs", "closeHoldWindowMaxMs")
    val forwardStick = v.ints("forwardStickMinMs", "forwardStickMaxMs")

    companion object {

        val CLASSIC = paramSpace("classic_tuner.json") {
            param("openSpacingMin", 500, 800, 10, 650)
            param("openSpacingMax", 700, 1100, 10, 900)
            param("openShotMinDist", 7, 11, 0.1, 9)
            param("bowCancelCloseDist", 6, 10, 0.1, 8)
            param("bowMinUseDist", 7, 12, 0.1, 9)
            param("stillFrameThreshold", 0.006, 0.02, 0.0005, 0.0125)
            param("stillFramesNeeded", 4, 16, 1, 10)
            param("bowSlowThreshold", 0.03, 0.09, 0.001, 0.06)
            param("bowSlowFramesNeeded", 1, 6, 1, 3)
            param("reactiveCdMs", 500, 900, 10, 650)
            param("reserveTightMs", 8000, 12000, 100, 10000)
            param("rodCdCloseMsBase", 260, 360, 10, 300)
            param("rodCdBiasMax", 1.1, 1.5, 0.01, 1.25)
            param("rodBanMeleeDist", 3, 4.5, 0.05, 3.5)
            param("rodCloseMin", 1.5, 2.5, 0.05, 2)
            param("rodCloseMax", 3, 4.5, 0.05, 3.4)
            param("rodMainMin", 2.5, 4, 0.05, 3)
            param("rodMainMax", 5, 8, 0.05, 6.8)
            param("rodInterceptMin", 4.5, 6.5, 0.05, 5.8)
            param("rodInterceptMax", 6, 8, 0.05, 7.2)
            param("rodMaxRangeHard", 6, 8, 0.05, 7.2)
            param("rodMidInstantMin", 4.5, 6.5, 0.05, 5.5)
            param("rodMidInstantMax", 6, 8, 0.05, 7)
            param("farThreshold", 9, 13, 0.1, 11)
            param("parryMinDist", 9, 15, 0.2, 12)
            param("parryCloseCancelDist", 10, 16, 0.2, 12)
            param("parryCooldownMs", 700, 1100, 10, 900)
            param("parryHoldMinMs", 520, 760, 10, 650)
            param("parryHoldMaxMs", 780, 1100, 10, 980)
            param("parryJumpCd", 400, 800, 10, 580)

            fixed("bowAimPitchBias", 0)
            fixed("openVolleyMax", 2)
            fixed("earlyReserve", 3)
            fixed("midReserve", 2)
            fixed("reentryRodGraceMs", 300)
            fixed("rodHoldMidMinMs", 208)
            fixed("rodHoldMidMaxMs", 232)
            fixed("rodAntiSpamClosePassiveMin", 340)
            fixed("rodAntiSpamClosePassiveMax", 420)
            fixed("rodAntiSpamMidPassiveMin", 520)
            fixed("rodAntiSpamMidPassiveMax", 680)
            fixed("rodAntiSpamFarPassiveMin", 520)
            fixed("rodAntiSpamFarPassiveMax", 700)
            fixed("rodAntiSpamCloseActiveMin", 260)
            fixed("rodAntiSpamCloseActiveMax", 320)
            fixed("rodAntiSpamMidActiveMin", 380)
            fixed("rodAntiSpamMidActiveMax", 520)
            fixed("rodAntiSpamFarActiveMin", 400)
            fixed("rodAntiSpamFarActiveMax", 560)
            fixed("allowParryDelayMs", 2800)
            fixed("closeBurstWindowMinMs", 280)
            fixed("closeBurstWindowMaxMs", 420)
            fixed("closeBurstFlipMinMs", 60)
            fixed("closeBurstFlipMaxMs", 110)
            fixed("closeHoldWindowMinMs", 220)
            fixed("closeHoldWindowMaxMs", 340)
            fixed("forwardStickMinMs", 220)
            fixed("forwardStickMaxMs", 280)
        }

        val CLASSIC_V2 = paramSpace("classicv2_tuner.json") {
            param("bowCancelCloseDist", 6, 8, 0.1, 6.8)
            param("bowMinUseDist", 7, 10, 0.1, 8.9)
            param("bowAimPitchBias", -0.3, 0.1, 0.05, -0.1)
            param("bowDrawParryEnabled", 0, 1, 1, 1)
            param("openSpacingMin", 650, 850, 10, 750)
            param("openSpacingMax", 850, 920, 10, 900)
            param("openShotMinDist", 9.5, 11, 0.1, 10.1)
            param("reactiveCdMs", 550, 700, 10, 610)
            param("stillFrameThreshold", 0.015, 0.022, 0.0005, 0.0195)
            param("stillFramesNeeded", 6, 16, 1, 10)
            param("bowSlowThreshold", 0.04, 0.07, 0.002, 0.05)
            param("bowSlowFramesNeeded", 2, 6, 1, 2)
            param("reserveTightMs", 11000, 13000, 100, 12300)
            param("earlyReserve", 2, 4, 1, 2)
            param("midReserve", 2, 4, 1, 3)
            param("rodCdCloseMsBase", 320, 400, 10, 340)
            param("rodCdBiasMax", 1.05, 1.5, 0.01, 1.25)
            param("rodBanMeleeDist", 4.2, 5, 0.05, 4.85)
            param("rodMainMin", 3.2, 3.8, 0.05, 3.55)
            param("rodMainMax", 6, 7, 0.05, 6.5)
            param("rodInterceptMin", 4.8, 6.4, 0.05, 5.8)
            param("rodInterceptMax", 6.2, 8.2, 0.05, 7.2)
            param("rodMaxRangeHard", 6.5, 8, 0.05, 7.2)
            param("rodMidInstantMin", 4.8, 6.2, 0.05, 5.5)
            param("rodMidInstantMax", 6.2, 7.6, 0.05, 7)
            param("farThreshold", 9, 14, 0.1, 11)
            param("reentryRodGraceMs", 200, 500, 10, 300)
            param("rodHoldMidMinMs", 180, 220, 5, 190)
            param("rodHoldMidMaxMs", 180, 300, 5, 232)
            param("rodAntiSpamMidPassiveMin", 400, 640, 10, 420)
            param("rodAntiSpamMidPassiveMax", 520, 820, 10, 680)
            param("rodAntiSpamFarPassiveMin", 400, 640, 10, 520)
            param("rodAntiSpamFarPassiveMax", 540, 860, 10, 700)
            param("rodAntiSpamMidActiveMin", 280, 480, 10, 380)
            param("rodAntiSpamMidActiveMax", 400, 640, 10, 430)
            param("rodAntiSpamFarActiveMin", 320, 520, 10, 400)
            param("rodAntiSpamFarActiveMax", 420, 700, 10, 560)
            param("parryCloseCancelDist", 11, 19, 0.2, 15)
            param("parryCooldownMs", 600, 1200, 10, 900)
            param("parryHoldMinMs", 520, 820, 10, 650)
            param("parryHoldMaxMs", 820, 1200, 10, 980)
            param("parryJumpCd", 400, 800, 10, 580)
            param("allowParryDelayMs", 2000, 3600, 50, 2800)
            param("closeBurstWindowMinMs", 200, 360, 10, 210)
            param("closeBurstWindowMaxMs", 320, 520, 10, 320)
            param("closeBurstFlipMinMs", 40, 100, 5, 60)
            param("closeBurstFlipMaxMs", 80, 160, 5, 110)
            param("closeHoldWindowMinMs", 160, 300, 10, 200)
            param("closeHoldWindowMaxMs", 240, 300, 10, 260)
            param("forwardStickMinMs", 160, 300, 10, 170)
            param("forwardStickMaxMs", 250, 310, 10, 270)
            param("antiJumpZoneDist", 8, 8.4, 0.05, 8.15)
            param("startupJumpDelayMs", 255, 270, 5, 260)
            param("continuousJumpMinIntervalMs", 180, 210, 5, 190)

            fixed("openVolleyMax", 1)
            fixed("rodCloseMin", 2)
            fixed("rodCloseMax", 2.7)
            // Toujours en dessous de rodBanMeleeDist : la canne n'est jamais lancée d'aussi près
            fixed("rodAntiSpamClosePassiveMin", 340)
            fixed("rodAntiSpamClosePassiveMax", 350)
            fixed("rodAntiSpamCloseActiveMin", 290)
            fixed("rodAntiSpamCloseActiveMax", 320)
        }
    }
}
