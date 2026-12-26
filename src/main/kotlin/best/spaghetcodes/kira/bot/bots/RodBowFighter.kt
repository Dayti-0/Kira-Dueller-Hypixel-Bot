package best.spaghetcodes.kira.bot.bots

import best.spaghetcodes.kira.bot.Match
import best.spaghetcodes.kira.bot.Strategy
import best.spaghetcodes.kira.bot.features.BowShooter
import best.spaghetcodes.kira.bot.features.BurstStrafe
import best.spaghetcodes.kira.bot.features.OpponentWatch
import best.spaghetcodes.kira.bot.features.RodParams
import best.spaghetcodes.kira.bot.features.RodTactics
import best.spaghetcodes.kira.bot.features.Side
import best.spaghetcodes.kira.bot.features.Strafe
import best.spaghetcodes.kira.bot.features.SwordParry
import best.spaghetcodes.kira.bot.player.Aim
import best.spaghetcodes.kira.bot.player.Inventory
import best.spaghetcodes.kira.bot.player.Mouse
import best.spaghetcodes.kira.bot.player.Movement
import best.spaghetcodes.kira.bot.tuning.ParamValues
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
abstract class RodBowFighter(match: Match, values: ParamValues) : Strategy(match) {

    private val params = ClassicParams(values)
    private val rodParams = RodParams(values)
    protected val opponentWatch = OpponentWatch(values)
    protected val bow = BowShooter()
    protected val parry = SwordParry(params.parryHold, params.parryCooldownMs, params.parryJumpCd)
    private val rod = RodTactics(rodParams, opponentWatch, bow)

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

    // Déplacement
    private var pushForwardUntil = 0L
    private val burstStrafe = BurstStrafe(params.closeBurstWindow, params.closeBurstFlip, params.closeHoldWindow)
    private var strafeChangedAt = 0L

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

        opponentWatch.update(opponent)
        rod.observe(opponent, distance)
        if (player.hurtTime > 0) hurtAt = now

        jumpOverBlock(player, distance)
        moveForward(now, distance)
        if (distance < 1.5f && !isBusy() && !Inventory.isHolding("sword")) Inventory.select("sword")
        if (bow.isDrawing && distance < params.bowCancelCloseDist) bow.cancel()
        updateParry(player, distance)
        if (!isBusy() && !Mouse.isRightDown && now - hurtAt > 260) jumpToClose(player, opponent, distance)

        if (rod.tryCast(player, opponent, distance, isBowThreat)) return
        val turnsAway = EntityUtils.entityFacingAway(player, opponent)
        if (tryBow(player, distance, turnsAway)) return
        strafe(player, distance, turnsAway)
    }

    /** Un projectile est en route : ni canne, ni arc, ni parade pour l'instant. */
    protected fun isBusy(): Boolean = Aim.leadsTarget || rod.isBusy

    private fun moveForward(now: Long, distance: Float) {
        val approaching = match.previousDistance > 0f && match.previousDistance - distance >= 0.15f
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

    // --- Arc

    private fun tryBow(player: EntityPlayer, distance: Float, turnsAway: Boolean): Boolean {
        val now = now()
        if (isBusy() || Mouse.isRightDown || distance < params.bowMinUseDist) return false

        val reserve = if (now - fightStartedAt < params.reserveTightMs) params.earlyReserve else params.midReserve
        if (Inventory.count("arrow") <= reserve) return false
        // Un adversaire arrêté à cette distance se prend mieux avec la canne
        if (opponentWatch.isStill && distance in rodParams.rodMidInstant) return false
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
        bow.shoot(onDone = onDone)
    }

    // --- Pas de côté

    private fun strafe(player: EntityPlayer, distance: Float, turnsAway: Boolean) {
        when {
            parry.isActive -> Strafe.towards(parry.side)
            turnsAway -> Strafe.towards(Side.left(WorldUtils.leftOrRightToPoint(player, WorldUtils.CENTER)))
            distance < 2.6f -> {
                burstStrafe.update()
                Strafe.towards(burstStrafe.side)
                Movement.startForward()
                Movement.startSprinting()
            }
            else -> {
                updateMidStrafe(distance)
                if (distance in 8f..15f) Strafe.wander() else Strafe.towards(burstStrafe.side)
            }
        }
    }

    private fun updateMidStrafe(distance: Float) {
        val sinceChange = now() - strafeChangedAt
        val isRoutine = distance < 6.5f && sinceChange > RandomUtils.randomIntInRange(820, 1100)
        val isStuck = distance in 1.8f..3.6f && match.previousDistance > 0f &&
            abs(distance - match.previousDistance) < 0.03f && sinceChange > 260
        if (isRoutine || isStuck) {
            burstStrafe.side = burstStrafe.side.opposite
            strafeChangedAt = now()
        }
    }
}
