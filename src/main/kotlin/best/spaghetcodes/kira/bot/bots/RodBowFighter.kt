package best.spaghetcodes.kira.bot.bots

import best.spaghetcodes.kira.bot.Bot
import best.spaghetcodes.kira.bot.Match
import best.spaghetcodes.kira.bot.Strategy
import best.spaghetcodes.kira.bot.features.BowShooter
import best.spaghetcodes.kira.bot.features.OpponentWatch
import best.spaghetcodes.kira.bot.features.RodCaster
import best.spaghetcodes.kira.bot.features.Side
import best.spaghetcodes.kira.bot.features.Strafe
import best.spaghetcodes.kira.bot.features.SwordParry
import best.spaghetcodes.kira.bot.player.Aim
import best.spaghetcodes.kira.bot.player.Inventory
import best.spaghetcodes.kira.bot.player.Mouse
import best.spaghetcodes.kira.bot.player.Movement
import best.spaghetcodes.kira.utils.EntityUtils
import best.spaghetcodes.kira.utils.RandomUtils
import best.spaghetcodes.kira.utils.WorldUtils
import net.minecraft.entity.player.EntityPlayer
import kotlin.math.abs
import kotlin.math.max

/**
 * Façon de jouer Classic : canne à moyenne distance, arc de loin, épée au contact.
 *
 * [Classic] et [ClassicV2] partagent tout le combat et ne diffèrent que par leurs réglages, leur
 * début de partie, leurs sauts et la façon de parer les flèches.
 */
abstract class RodBowFighter(match: Match, private val params: ClassicParams) : Strategy(match) {

    protected val bow = BowShooter()
    protected val rod = RodCaster(params.rodCdCloseMsBase, params.rodCdBiasMax)
    protected val parry = SwordParry(params.parryHold, params.parryCooldownMs, params.parryJumpCd)
    protected val opponentWatch = OpponentWatch(
        params.stillFrameThreshold, params.stillFramesNeeded, params.bowSlowThreshold, params.bowSlowFramesNeeded
    )

    /** Début réel du combat, une fois le joueur en état de bouger. */
    protected var fightStartedAt = 0L

    protected var hurtAt = 0L
        private set

    // Arc
    private val openVolleySize = if (params.openVolleyMax > 1) RandomUtils.randomIntInRange(1, params.openVolleyMax) else 1
    private var openVolleyShots = 0
    private var openFrom = 0L
    private var openUntil = 0L
    private var openShotAt = 0L
    private var reactiveShotAt = 0L

    // Canne
    private var antiSpamUntil = 0L
    private var farSince = 0L
    private var reentryUntil = 0L

    // Déplacement
    private var pushForwardUntil = 0L
    private var strafeSide = Side.random()
    private var strafeChangedAt = 0L
    private var isBurstStrafing = true
    private var closeStrafeUntil = 0L
    private var strafeFlipAt = 0L

    // --- Ce qui change d'une version à l'autre

    /** Appelé à chaque passage avant tout le reste. Faux tant que le combat ne doit pas commencer. */
    protected open fun isReady(player: EntityPlayer): Boolean = true

    protected abstract fun updateJump(player: EntityPlayer, distance: Float)

    protected abstract fun jumpToClose(player: EntityPlayer, opponent: EntityPlayer, distance: Float)

    protected abstract fun jumpOverBlock(player: EntityPlayer, distance: Float)

    protected abstract fun shouldParry(distance: Float): Boolean

    /** Vrai si l'adversaire bande ou va sans doute bander son arc. */
    protected open val isBowThreat: Boolean
        get() = opponentWatch.isAiming

    protected open fun onBowDrawn() {}

    // --- Déroulement

    protected fun startFight() {
        val now = now()
        fightStartedAt = now
        Aim.bowPitchBias = params.bowAimPitchBias
        Aim.start()
        Movement.startForward()
        Mouse.startClicking()
    }

    override fun onStart() {
        openUntil = now() + 4500
        openFrom = now() + RandomUtils.randomIntInRange(700, 1100)
    }

    override fun onHitLanded() {
        Movement.wTap(100)
        pushForwardUntil = now() + RandomUtils.randomIntInRange(params.forwardStick)
        after(80) {
            Movement.startForward()
            Movement.startSprinting()
        }
        if (match.combo > 3) Movement.clearLeftRight()
    }

    override fun onTick(player: EntityPlayer, opponent: EntityPlayer, distance: Float) {
        if (!isReady(player)) return
        val now = now()

        if (!player.isSprinting) Movement.startSprinting()
        Mouse.startClicking()
        updateJump(player, distance)

        val approaching = match.previousDistance > 0f && match.previousDistance - distance >= 0.15f
        noticeReentry(now, distance, approaching)
        opponentWatch.update(opponent)
        if (player.hurtTime > 0) hurtAt = now

        jumpOverBlock(player, distance)
        moveForward(now, distance, approaching)
        if (distance < 1.5f && !isBusy() && !Inventory.isHolding("sword")) Inventory.select("sword")
        if (bow.isDrawing && distance < params.bowCancelCloseDist) bow.cancel()
        rod.watch(opponent)
        updateParry(player, distance)
        if (!isBusy() && !Mouse.isRightDown && now - hurtAt > 260) jumpToClose(player, opponent, distance)

        val turnsAway = EntityUtils.entityFacingAway(player, opponent)
        if (tryRod(player, opponent, distance, approaching, turnsAway)) return
        if (tryBow(player, distance, turnsAway)) return
        strafe(player, distance, turnsAway)
    }

    /** Un projectile est en route : ni canne, ni arc, ni parade pour l'instant. */
    protected fun isBusy(): Boolean = Aim.leadsTarget || rod.isBusy

    private fun noticeReentry(now: Long, distance: Float, approaching: Boolean) {
        if (distance > params.farThreshold) {
            if (farSince == 0L) farSince = now
            return
        }
        // L'adversaire revient de loin : la canne est permise tout de suite pour l'accueillir
        if (farSince != 0L && now - farSince >= 500 && approaching) reentryUntil = now + params.reentryRodGraceMs
        farSince = 0L
    }

    private fun moveForward(now: Long, distance: Float, approaching: Boolean) {
        val pushedBack = match.previousDistance > 0f && distance - match.previousDistance > 0.6f
        if (pushedBack) pushForwardUntil = max(pushForwardUntil, now + 200)

        val tooClose = distance < 0.75f || (distance < 2.4f && match.combo >= 2 && approaching)
        if (tooClose && now >= pushForwardUntil) Movement.stopForward() else Movement.startForward()
    }

    // --- Parade

    private fun updateParry(player: EntityPlayer, distance: Float) {
        when {
            parry.isActive -> if (
                distance >= params.parryCloseCancelDist && player.onGround && now() - hurtAt > 260 && canHop()
            ) {
                if (parry.hop()) onHop()
            }
            isBowThreat && shouldParry(distance) && !isBusy() && parry.isReady &&
                Inventory.isHolding("sword") && WorldUtils.isPathClear(player, distance) -> parry.start()
        }
    }

    protected open fun canHop(): Boolean = true

    protected open fun onHop() {}

    // --- Canne

    private fun tryRod(
        player: EntityPlayer, opponent: EntityPlayer, distance: Float, approaching: Boolean, turnsAway: Boolean
    ): Boolean {
        val now = now()
        val isReentry = now < reentryUntil
        if (isBusy() && !isReentry) return false
        if (Mouse.isRightDown && !Bot.isBlocking && !isReentry) return false
        if (distance <= params.rodBanMeleeDist) return false

        val rodSeen = opponentWatch.usedRodWithin(2500)
        val antiSpamOver = now >= antiSpamUntil || isReentry || rodSeen
        val isMidRange = distance in params.rodMidInstant
        if (opponentWatch.isStill && isMidRange && antiSpamOver) {
            castRod(opponent, distance)
            antiSpamUntil = now + RandomUtils.randomIntInRange(300, 380)
            return true
        }
        if (distance > params.rodMaxRangeHard) return false

        val interruptsBow = isBowThreat && distance <= 10f
        val isUseful = rodSeen || distance in params.rodMain || distance in params.rodIntercept ||
            (distance in params.rodClose && (player.hurtTime > 0 || approaching))
        val shouldCast = interruptsBow ||
            (antiSpamOver && isMidRange && !isBusy()) ||
            (antiSpamOver && isUseful && !turnsAway && (rod.isReady || isReentry))
        if (shouldCast) castRod(opponent, distance)
        return shouldCast
    }

    private fun castRod(opponent: EntityPlayer, distance: Float) {
        bow.cancel()
        val passive = !opponentWatch.usedRodWithin(5000)
        val pause = when {
            distance < 3.0f -> if (passive) params.rodAntiSpamClosePassive else params.rodAntiSpamCloseActive
            distance <= 6.2f -> if (passive) params.rodAntiSpamMidPassive else params.rodAntiSpamMidActive
            else -> if (passive) params.rodAntiSpamFarPassive else params.rodAntiSpamFarActive
        }
        val hold = when {
            distance < 4.8f -> 0..0
            distance <= 6.2f -> params.rodHoldMid
            else -> 210..235
        }
        rod.cast(opponent, RandomUtils.randomIntInRange(hold))
        reentryUntil = 0L
        antiSpamUntil = now() + RandomUtils.randomIntInRange(pause)
    }

    // --- Arc

    private fun tryBow(player: EntityPlayer, distance: Float, turnsAway: Boolean): Boolean {
        val now = now()
        if (isBusy() || Mouse.isRightDown || distance < params.bowMinUseDist) return false

        val reserve = if (now - fightStartedAt < params.reserveTightMs) params.earlyReserve else params.midReserve
        if (ARROWS - bow.shots <= reserve) return false
        // Un adversaire arrêté à cette distance se prend mieux avec la canne
        if (opponentWatch.isStill && distance in params.rodMidInstant) return false
        if (isBowThreat && distance <= 10f) return false

        val isOpening = openVolleyShots < openVolleySize && now in openFrom until openUntil &&
            distance >= params.openShotMinDist &&
            now - openShotAt >= RandomUtils.randomIntInRange(params.openSpacing)
        if (isOpening) {
            shoot { openVolleyShots++; openShotAt = now() }
            return true
        }
        val isReply = isBowThreat && distance >= 12f && now - reactiveShotAt >= params.reactiveCdMs &&
            WorldUtils.isPathClear(player, distance)
        if (isReply) {
            shoot { reactiveShotAt = now() }
            return true
        }
        val isFreeShot = if (turnsAway) distance <= 30f else distance in 28f..33f
        if (isFreeShot) shoot {}
        return isFreeShot
    }

    private fun shoot(onDone: () -> Unit) {
        onBowDrawn()
        bow.shoot(onDone)
    }

    // --- Pas de côté

    private fun strafe(player: EntityPlayer, distance: Float, turnsAway: Boolean) {
        when {
            parry.isActive -> Strafe.towards(parry.side)
            turnsAway -> Strafe.towards(Side.left(WorldUtils.leftOrRightToPoint(player, WorldUtils.CENTER)))
            distance < 2.6f -> {
                updateCloseStrafe()
                Strafe.towards(strafeSide)
                Movement.startForward()
                Movement.startSprinting()
            }
            else -> {
                updateMidStrafe(distance)
                if (distance in 8f..15f) Strafe.wander() else Strafe.towards(strafeSide)
            }
        }
    }

    /** Au contact : une fois sur deux des petits pas très rapides, sinon un côté tenu un court moment. */
    private fun updateCloseStrafe() {
        val now = now()
        if (now >= closeStrafeUntil) {
            val roll = RandomUtils.randomIntInRange(0, 99)
            isBurstStrafing = roll < 50
            if (isBurstStrafing) {
                closeStrafeUntil = now + RandomUtils.randomIntInRange(params.closeBurstWindow)
                strafeFlipAt = now + RandomUtils.randomIntInRange(params.closeBurstFlip)
            } else {
                closeStrafeUntil = now + RandomUtils.randomIntInRange(params.closeHoldWindow)
                strafeSide = Side.left(roll < 75)
            }
        } else if (isBurstStrafing && now >= strafeFlipAt) {
            strafeSide = strafeSide.opposite
            strafeFlipAt = now + RandomUtils.randomIntInRange(params.closeBurstFlip)
        }
    }

    private fun updateMidStrafe(distance: Float) {
        val sinceChange = now() - strafeChangedAt
        val isRoutine = distance < 6.5f && sinceChange > RandomUtils.randomIntInRange(820, 1100)
        val isStuck = distance in 1.8f..3.6f && match.previousDistance > 0f &&
            abs(distance - match.previousDistance) < 0.03f && sinceChange > 260
        if (isRoutine || isStuck) {
            strafeSide = strafeSide.opposite
            strafeChangedAt = now()
        }
    }

    private companion object {
        /** Nombre de flèches données au début d'un duel Classic. */
        const val ARROWS = 5
    }
}
