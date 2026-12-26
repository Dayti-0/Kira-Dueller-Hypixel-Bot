package best.spaghetcodes.kira.bot.features

import best.spaghetcodes.kira.bot.Bot
import best.spaghetcodes.kira.bot.player.Aim
import best.spaghetcodes.kira.bot.player.Inventory
import best.spaghetcodes.kira.bot.player.Mouse
import best.spaghetcodes.kira.bot.player.Projectile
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
    val rodClose = v.floats("rodCloseMin", "rodCloseMax")
    val rodMain = v.floats("rodMainMin", "rodMainMax")
    val rodIntercept = v.floats("rodInterceptMin", "rodInterceptMax")
    val rodMidInstant = v.floats("rodMidInstantMin", "rodMidInstantMax")
    val rodMaxRangeHard by v.float
    val farThreshold by v.float
    val reentryRodGraceMs by v.int
    val rodAntiSpamClosePassive = v.ints("rodAntiSpamClosePassiveMin", "rodAntiSpamClosePassiveMax")
    val rodAntiSpamMidPassive = v.ints("rodAntiSpamMidPassiveMin", "rodAntiSpamMidPassiveMax")
    val rodAntiSpamFarPassive = v.ints("rodAntiSpamFarPassiveMin", "rodAntiSpamFarPassiveMax")
    val rodAntiSpamCloseActive = v.ints("rodAntiSpamCloseActiveMin", "rodAntiSpamCloseActiveMax")
    val rodAntiSpamMidActive = v.ints("rodAntiSpamMidActiveMin", "rodAntiSpamMidActiveMax")
    val rodAntiSpamFarActive = v.ints("rodAntiSpamFarActiveMin", "rodAntiSpamFarActiveMax")
}

/** Temps de repos de la canne, dans les modes où l'apprentissage n'y touche pas. */
fun ParamList.fixedRodTimings() {
    fixed("reentryRodGraceMs", 300)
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
}

/** Décide quand lancer la canne, d'après la distance et ce que fait l'adversaire. */
class RodTactics(
    private val params: RodParams,
    private val opponentWatch: OpponentWatch,
    private val bow: BowShooter
) {
    private val rod = RodCaster(params.rodCdCloseMsBase, params.rodCdBiasMax)
    private var antiSpamUntil = 0L

    private var previousDistance = 0f
    private var isClosing = false
    private var farSince = 0L
    private var reentryUntil = 0L

    val isBusy: Boolean
        get() = rod.isBusy

    val isReady: Boolean
        get() = rod.isReady && Clock.now() >= antiSpamUntil

    /** À appeler à chaque passage, après [OpponentWatch.update]. */
    fun observe(opponent: EntityPlayer, distance: Float) {
        rod.watch(opponent)
        // Hors de portée d'épée, garder le viseur là où l'hameçon doit partir évite d'attendre pour lancer
        if (!isBusy && !bow.isBusy) {
            val isRodRange = distance > params.rodBanMeleeDist && distance <= params.rodMaxRangeHard + 1f && Inventory.has("rod")
            Aim.projectile = if (isRodRange) Projectile.FISHING_HOOK else null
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
        val areHandsTaken = bow.isBusy || isBusy || (Mouse.isRightDown && !Bot.isBlocking)
        if (areHandsTaken && !isReentry) return false
        if (distance <= params.rodBanMeleeDist || !Inventory.has("rod")) return false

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
        val isUseful = rodSeen || distance in params.rodMain || distance in params.rodIntercept ||
            (distance in params.rodClose && (player.hurtTime > 0 || isClosing))
        val shouldCast = interruptsBow ||
            (antiSpamOver && isMidRange && !bow.isBusy && !isBusy) ||
            (antiSpamOver && isUseful && !EntityUtils.entityFacingAway(player, opponent) && (rod.isReady || isReentry))
        if (shouldCast) cast(opponent, distance)
        return shouldCast
    }

    /** Lance la canne sans se demander si c'est le bon moment. */
    fun cast(opponent: EntityPlayer, distance: Float) {
        bow.cancel()
        val passive = !opponentWatch.usedRodWithin(5000)
        val pause = when {
            distance < 3.0f -> if (passive) params.rodAntiSpamClosePassive else params.rodAntiSpamCloseActive
            distance <= 6.2f -> if (passive) params.rodAntiSpamMidPassive else params.rodAntiSpamMidActive
            else -> if (passive) params.rodAntiSpamFarPassive else params.rodAntiSpamFarActive
        }
        rod.cast(opponent)
        reentryUntil = 0L
        antiSpamUntil = Clock.now() + RandomUtils.randomIntInRange(pause)
    }
}
