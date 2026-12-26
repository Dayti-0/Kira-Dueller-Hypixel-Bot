package best.spaghetcodes.kira.bot.bots

import best.spaghetcodes.kira.bot.Match
import best.spaghetcodes.kira.bot.Strategy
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
import kotlin.math.abs

/**
 * Boxing : cent coups pour gagner, et personne ne perd de vie.
 *
 * Court droit sur l'adversaire, relance sa course après chaque coup pour le repousser plus loin, et
 * reste collé à lui tant que les coups s'enchaînent.
 */
class Boxing(match: Match, values: ParamValues) : Strategy(match) {

    private val params = BoxingParams(values)

    // Sauts
    private var isRushing = true
    private var jumpedAt = 0L

    private var comboUntil = 0L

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
        if (!player.isSprinting) Movement.startSprinting()
        Mouse.startClicking()

        val isComboing = match.combo >= 2 || now() < comboUntil
        val isRecovering = now() - match.lastHitTakenAt < params.kbRecoveryMs
        keepDistance(distance, isComboing, isRecovering)
        jump(player, opponent, distance, isComboing || isRecovering)
        if (distance < Strafe.MIN_DISTANCE) Strafe.stop() else Strafe.wander()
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
}
