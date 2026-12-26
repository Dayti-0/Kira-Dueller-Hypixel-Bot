package best.spaghetcodes.kira.bot.bots

import best.spaghetcodes.kira.bot.Match
import best.spaghetcodes.kira.bot.Strategy
import best.spaghetcodes.kira.bot.features.BurstStrafe
import best.spaghetcodes.kira.bot.features.Side
import best.spaghetcodes.kira.bot.features.StallDetector
import best.spaghetcodes.kira.bot.features.Strafe
import best.spaghetcodes.kira.bot.player.Aim
import best.spaghetcodes.kira.bot.player.Inventory
import best.spaghetcodes.kira.bot.player.Mouse
import best.spaghetcodes.kira.bot.player.Movement
import best.spaghetcodes.kira.bot.tuning.ParamValues
import best.spaghetcodes.kira.utils.EntityUtils
import best.spaghetcodes.kira.utils.Extensions.getVelocity
import best.spaghetcodes.kira.utils.RandomUtils
import best.spaghetcodes.kira.utils.WorldUtils
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.util.MathHelper
import net.minecraft.util.Vec3
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/**
 * Boxing : cent coups pour gagner, et personne ne perd de vie.
 *
 * Reste collé à l'adversaire tant que les coups s'enchaînent, change de côté sans arrêt le reste du
 * temps, et revient vers le milieu dès qu'un mur approche.
 */
class Boxing(match: Match, values: ParamValues) : Strategy(match) {

    private val params = BoxingParams(values)

    private var center: Vec3? = null
    private var arenaRadius = 0f

    // Sauts
    private var isRushing = true
    private var jumpedAt = 0L

    // Pas de côté
    private val burstStrafe = BurstStrafe(params.burstWindow, params.burstFlip, params.holdWindow, burstChance = 55)
    private val stall = StallDetector(params.antiStallEps, params.antiStallDelay)
    private var comboUntil = 0L
    private var jitterAt = 0L
    private var longStrafeUntil = 0L
    private var wallEscapeUntil = 0L
    private var opponentYaw = 0f
    private var opponentTurnedAt = 0L

    override fun onStart() {
        Aim.start()
        Mouse.startClicking()
        Movement.startForward()
        Movement.startSprinting()
        if (settings.boxingFish) after(RandomUtils.randomIntInRange(50_000, 80_000)) { Inventory.select("fish") }
    }

    override fun onHitLanded() {
        isRushing = false
        Movement.wTap(100)
        comboUntil = now() + RandomUtils.randomIntInRange(params.comboLock)
    }

    override fun onTick(player: EntityPlayer, opponent: EntityPlayer, distance: Float) {
        if (center == null) {
            center = Vec3((player.posX + opponent.posX) / 2, 0.0, (player.posZ + opponent.posZ) / 2)
            arenaRadius = max(6f, distance / 2.2f + 1.5f)
        }
        if (!player.isSprinting) Movement.startSprinting()
        Mouse.startClicking()

        val isComboing = match.combo >= 2 || now() < comboUntil
        val isRecovering = now() - match.lastHitTakenAt < params.kbRecoveryMs
        keepDistance(distance, isComboing, isRecovering)
        jump(player, opponent, distance, isComboing || isRecovering)
        strafe(player, opponent, distance, isComboing, isRecovering)
    }

    private fun keepDistance(distance: Float, isComboing: Boolean, isRecovering: Boolean) {
        val target = when {
            isComboing -> params.targetDistCombo
            isRecovering -> params.targetDistRecovery
            else -> params.targetDistNeutralMin..params.targetDistNeutralMin
        }
        if (distance < target.start) Movement.stopForward() else if (distance >= target.endInclusive) Movement.startForward()
    }

    private fun jump(player: EntityPlayer, opponent: EntityPlayer, distance: Float, isExchanging: Boolean) {
        if (!player.onGround) return
        val sinceJump = now() - jumpedAt
        if (distance <= params.warmupDistanceStop) isRushing = false
        if (isRushing) {
            if (sinceJump >= RandomUtils.randomIntInRange(params.warmupJumpEvery)) hop(130..190)
            return
        }
        if (sinceJump < params.jumpCooldownMs) return

        val isBlocked = !WorldUtils.isPathClear(player, 2f)
        val isOpponentIdle = opponent.getVelocity().let { abs(it.xCoord) + abs(it.zCoord) } < 0.06 ||
            EntityUtils.entityFacingAway(player, opponent)
        if (isBlocked || (!isExchanging && (distance > 8f || (distance > 4.8f && isOpponentIdle)))) hop(150..230)
    }

    private fun hop(holdMs: IntRange) {
        jumpedAt = now()
        Movement.singleJump(RandomUtils.randomIntInRange(holdMs))
    }

    private fun strafe(
        player: EntityPlayer, opponent: EntityPlayer, distance: Float, isComboing: Boolean, isRecovering: Boolean
    ) {
        val now = now()
        val turned = hasOpponentTurned(opponent)
        if (isNearWall(player)) wallEscapeUntil = max(wallEscapeUntil, now + RandomUtils.randomIntInRange(params.wallEscapeTimeMs))
        if (now < wallEscapeUntil || EntityUtils.entityFacingAway(player, opponent)) {
            val towardsCenter = WorldUtils.leftOrRightToPoint(player, center ?: WorldUtils.CENTER)
            return Strafe.towards(Side.left(towardsCenter))
        }

        when {
            turned -> burstStrafe.side = burstStrafe.side.opposite
            isComboing -> if (now >= jitterAt) {
                burstStrafe.side = burstStrafe.side.opposite
                jitterAt = now + RandomUtils.randomIntInRange(params.microJitter)
            }
            isRecovering || now < longStrafeUntil -> Unit
            distance <= params.longStrafeDistanceCap &&
                RandomUtils.randomIntInRange(1, 100) <= params.longStrafeBaseChance -> {
                longStrafeUntil = now + RandomUtils.randomIntInRange(params.longStrafe)
                burstStrafe.side = Side.random()
            }
            distance in 7.5f..16f -> return Strafe.wander()
            else -> burstStrafe.update()
        }
        if (!isComboing && stall.isStalled(distance)) burstStrafe.side = burstStrafe.side.opposite
        Strafe.towards(burstStrafe.side)
    }

    /** L'adversaire vient de tourner brusquement la tête : changer de côté l'oblige à recommencer. */
    private fun hasOpponentTurned(opponent: EntityPlayer): Boolean {
        val turn = abs(MathHelper.wrapAngleTo180_float(opponent.rotationYaw - opponentYaw))
        opponentYaw = opponent.rotationYaw
        if (turn < params.aimSpikeDeg || now() - opponentTurnedAt <= params.aimSpikeCooldown) return false
        opponentTurnedAt = now()
        return true
    }

    private fun isNearWall(player: EntityPlayer): Boolean {
        val center = center ?: return false
        return hypot(player.posX - center.xCoord, player.posZ - center.zCoord) > arenaRadius - params.wallNearMargin
    }
}
