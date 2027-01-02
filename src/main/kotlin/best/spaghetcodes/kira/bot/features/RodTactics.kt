package best.spaghetcodes.kira.bot.features

import best.spaghetcodes.kira.bot.Bot
import best.spaghetcodes.kira.bot.player.Aim
import best.spaghetcodes.kira.bot.player.Mouse
import best.spaghetcodes.kira.bot.tuning.ParamList
import best.spaghetcodes.kira.bot.tuning.ParamValues
import best.spaghetcodes.kira.utils.Clock
import best.spaghetcodes.kira.utils.EntityUtils
import best.spaghetcodes.kira.utils.RandomUtils
import net.minecraft.entity.player.EntityPlayer

/** Réglages de la canne à pêche. Distances en blocs, durées en millisecondes. */
class RodParams(v: ParamValues) {
    val rodCdCloseMsBase by v.int
    val rodCdBiasMax by v.float
    val rodBanMeleeDist by v.float
    val rodMainMax by v.float
    val rodIntercept = v.floats("rodInterceptMin", "rodInterceptMax")
    val rodMidInstant = v.floats("rodMidInstantMin", "rodMidInstantMax")
    val rodMaxRangeHard by v.float
    val farThreshold by v.float
    val reentryRodGraceMs by v.int
    val rodAntiSpamMidPassive = v.ints("rodAntiSpamMidPassiveMin", "rodAntiSpamMidPassiveMax")
    val rodAntiSpamFarPassive = v.ints("rodAntiSpamFarPassiveMin", "rodAntiSpamFarPassiveMax")
    val rodAntiSpamMidActive = v.ints("rodAntiSpamMidActiveMin", "rodAntiSpamMidActiveMax")
    val rodAntiSpamFarActive = v.ints("rodAntiSpamFarActiveMin", "rodAntiSpamFarActiveMax")
}

/** Temps de repos de la canne, dans les modes où l'apprentissage n'y touche pas. */
fun ParamList.fixedRodTimings() {
    fixed("reentryRodGraceMs", 300)
    fixed("rodAntiSpamMidPassiveMin", 520)
    fixed("rodAntiSpamMidPassiveMax", 680)
    fixed("rodAntiSpamFarPassiveMin", 520)
    fixed("rodAntiSpamFarPassiveMax", 700)
    fixed("rodAntiSpamMidActiveMin", 380)
    fixed("rodAntiSpamMidActiveMax", 520)
    fixed("rodAntiSpamFarActiveMin", 400)
    fixed("rodAntiSpamFarActiveMax", 560)
}

/**
 * Décide quand lancer la canne, d'après la distance et ce que fait l'adversaire.
 *
 * @param findThrower ce qui sert de canne en ce moment, ou null si le bot n'a rien à lancer
 */
class RodTactics(
    private val params: RodParams,
    private val opponentWatch: OpponentWatch,
    private val bow: BowShooter,
    private val findThrower: () -> Thrower? = { Thrower.ROD.ifHeld() }
) {
    private val rod = RodCaster(params.rodCdCloseMsBase, params.rodCdBiasMax)
    private var antiSpamUntil = 0L

    private var previousDistance = 0f
    private var isClosing = false
    private var farSince = 0L
    private var reentryUntil = 0L

    val isBusy: Boolean
        get() = rod.isBusy

    /** Voir [RodCaster.holdsHands]. */
    val holdsHands: Boolean
        get() = rod.holdsHands

    val isReady: Boolean
        get() = rod.isReady && Clock.now() >= antiSpamUntil

    /** À appeler à chaque passage, après [OpponentWatch.update]. */
    fun observe(opponent: EntityPlayer, distance: Float) {
        rod.watch(opponent)
        // Hors de portée d'épée, garder le viseur là où l'hameçon doit partir évite d'attendre pour lancer. Même
        // pendant le vol du précédent : tourner la tête ne le dévie pas
        if (!rod.isAiming && !bow.isBusy) {
            val thrower = findThrower()
            val isInRange = if (thrower == Thrower.BALL) distance in BallTiming.RANGE
                else distance > params.rodBanMeleeDist && distance <= params.rodMaxRangeHard + 1f
            Aim.projectile = if (isInRange) thrower?.projectile else null
        }
        isClosing = previousDistance > 0f && previousDistance - distance >= 0.15f
        previousDistance = distance

        val now = Clock.now()
        if (distance > params.farThreshold) {
            if (farSince == 0L) farSince = now
            return
        }
        // L'adversaire revient de loin : la canne est permise tout de suite pour l'accueillir
        if (farSince != 0L && now - farSince >= 500 && isClosing) reentryUntil = now + params.reentryRodGraceMs
        farSince = 0L
    }

    /** Lance la canne si la situation s'y prête. [isBowThreat] : l'adversaire va sans doute tirer à l'arc. */
    fun tryCast(player: EntityPlayer, opponent: EntityPlayer, distance: Float, isBowThreat: Boolean): Boolean {
        val now = Clock.now()
        val isReentry = now < reentryUntil
        val areHandsTaken = bow.isBusy || (Mouse.isRightDown && !Bot.isBlocking)
        if (isBusy || areHandsTaken && !isReentry) return false
        val thrower = findThrower() ?: return false
        if (thrower == Thrower.BALL) return tryBall(player, opponent, distance)
        if (distance <= params.rodBanMeleeDist) return false

        val rodSeen = opponentWatch.usedRodWithin(2500)
        val antiSpamOver = now >= antiSpamUntil || isReentry || rodSeen
        val isMidRange = distance in params.rodMidInstant
        if (opponentWatch.isStill && isMidRange && antiSpamOver) {
            cast(opponent, distance)
            antiSpamUntil = now + RandomUtils.randomIntInRange(300, 380)
            return true
        }
        if (distance > params.rodMaxRangeHard) return false

        val interruptsBow = isBowThreat && distance <= 10f
        val isUseful = rodSeen || distance <= params.rodMainMax || distance in params.rodIntercept
        val shouldCast = interruptsBow ||
            (antiSpamOver && isMidRange && !bow.isBusy) ||
            (antiSpamOver && isUseful && !EntityUtils.entityFacingAway(player, opponent) && (rod.isReady || isReentry))
        if (shouldCast) cast(opponent, distance)
        return shouldCast
    }

    /** Une boule, puis une autre quand la première a fait son effet. */
    private fun tryBall(player: EntityPlayer, opponent: EntityPlayer, distance: Float): Boolean {
        if (Clock.now() < antiSpamUntil) return false
        if (!BallTiming.isRight(distance, opponent.hurtTime, EntityUtils.speedAway(player, opponent), EntityUtils.hasTurnedBack(player, opponent))) return false
        cast(opponent, distance)
        antiSpamUntil = Clock.now() + BallTiming.PAUSE_MS
        return true
    }

    /** Lance la canne sans se demander si c'est le bon moment. */
    fun cast(opponent: EntityPlayer, distance: Float) {
        val thrower = findThrower() ?: return
        bow.cancel()
        val isFar = distance > 6.2f
        val pause = if (opponentWatch.usedRodWithin(5000)) {
            if (isFar) params.rodAntiSpamFarActive else params.rodAntiSpamMidActive
        } else {
            if (isFar) params.rodAntiSpamFarPassive else params.rodAntiSpamMidPassive
        }
        rod.cast(opponent, thrower)
        reentryUntil = 0L
        antiSpamUntil = Clock.now() + RandomUtils.randomIntInRange(pause)
    }
}
