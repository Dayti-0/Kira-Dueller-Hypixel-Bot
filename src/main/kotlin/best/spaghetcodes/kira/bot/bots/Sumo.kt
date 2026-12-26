package best.spaghetcodes.kira.bot.bots

import best.spaghetcodes.kira.bot.Match
import best.spaghetcodes.kira.bot.Strategy
import best.spaghetcodes.kira.bot.features.Side
import best.spaghetcodes.kira.bot.features.StallDetector
import best.spaghetcodes.kira.bot.features.Strafe
import best.spaghetcodes.kira.bot.player.Aim
import best.spaghetcodes.kira.bot.player.Mouse
import best.spaghetcodes.kira.bot.player.Movement
import best.spaghetcodes.kira.bot.tuning.ParamValues
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.utils.EntityUtils
import best.spaghetcodes.kira.utils.Extensions.getVelocity
import best.spaghetcodes.kira.utils.RandomUtils
import best.spaghetcodes.kira.utils.WorldUtils
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.util.Vec3
import kotlin.math.hypot

/**
 * Sumo : le premier qui tombe a perdu.
 *
 * Fonce, relance son sprint à chaque coup pour projeter l'adversaire plus loin, et se décale vers
 * le centre de la plateforme dès que le vide approche.
 */
class Sumo(match: Match, values: ParamValues) : Strategy(match) {

    private val params = SumoParams(values)

    /** Milieu entre les deux points de départ. */
    private var center: Vec3? = null
    private var spawn: Vec3? = null

    // Sauts
    private var hasHopped = false
    private var isJumpArmed = true
    private var jumpedAt = 0L
    private var noJumpUntil = 0L

    // Coups
    private var clickUntil = 0L
    private var pushUntil = 0L
    private var isShortTap = false

    // Pas de côté
    private var side = Side.random()
    private var sideChangedAt = 0L
    private val stall = StallDetector(params.antiStallEps, params.antiStallDelayMs)

    override fun onStart() {
        spawn = mc.thePlayer?.positionVector
        Aim.start()
        Movement.startForward()
        Movement.startSprinting()
    }

    override fun onHitLanded() {
        val duration = if (isShortTap) params.wTapShortMs else params.wTapLongMs
        isShortTap = !isShortTap
        Movement.wTap(duration)
        noJumpUntil = now() + duration + 25
        pushUntil = now() + params.postHitDriveMs
    }

    override fun onTick(player: EntityPlayer, opponent: EntityPlayer, distance: Float) {
        if (center == null) center = spawn?.let { middle(it, opponent.positionVector) }
        if (WorldUtils.isFallingOff(opponent)) {
            // C'est gagné : surtout ne pas le suivre dans le vide
            Mouse.stopClicking()
            Movement.clearAll()
            return
        }
        if (!player.isSprinting) Movement.startSprinting()

        val isFacingVoid = isVoidAhead(player, params.edgeProbeFar)
        val alignment = alignmentWith(player, opponent)
        updateClicks(distance, alignment)
        moveForward(player, distance, isFacingVoid)
        jump(player, distance, isFacingVoid)
        strafe(player, distance, isFacingVoid)
    }

    private fun middle(a: Vec3, b: Vec3) = Vec3((a.xCoord + b.xCoord) / 2, 0.0, (a.zCoord + b.zCoord) / 2)

    /** Cosinus de l'angle entre le regard et l'adversaire, vu de dessus : 1 quand il est pile en face. */
    private fun alignmentWith(player: EntityPlayer, opponent: EntityPlayer): Double {
        val look = EntityUtils.get2dLookVec(player)
        val dx = opponent.posX - player.posX
        val dz = opponent.posZ - player.posZ
        val length = hypot(dx, dz)
        return if (length < 1e-6) 1.0 else (look.xCoord * dx + look.zCoord * dz) / length
    }

    /** Regarde plus loin quand on va vite : on ne s'arrête pas d'un coup. */
    private fun isVoidAhead(player: EntityPlayer, distance: Float): Boolean {
        if (now() - match.startedAt < params.startAntivoidDisableMs) return false
        val velocity = player.getVelocity()
        val isFast = hypot(velocity.xCoord, velocity.zCoord) > 0.18
        return WorldUtils.isVoidAhead(player, distance + if (isFast) params.predictiveProbeBonus else 0f)
    }

    private fun updateClicks(distance: Float, alignment: Double) {
        val now = now()
        if (distance <= params.attackStartDist || (distance <= params.hardAttackDist && alignment >= params.preAimDot)) {
            clickUntil = now + params.attackLatchMs
        }
        if (now < clickUntil) Mouse.startClicking() else Mouse.stopClicking()
    }

    private fun moveForward(player: EntityPlayer, distance: Float, isFacingVoid: Boolean) {
        when {
            WorldUtils.isVoidBehind(player, 2) && player.onGround -> Movement.startForward()
            isFacingVoid || distance < params.stopForwardDist -> Movement.stopForward()
            distance > params.reForwardDist || now() < pushUntil -> Movement.startForward()
        }
    }

    // --- Sauts

    /** Un saut pour démarrer, puis un seul à chaque fois que l'adversaire est loin. */
    private fun jump(player: EntityPlayer, distance: Float, isFacingVoid: Boolean) {
        val now = now()
        if (!hasHopped) {
            if (player.onGround && now - match.startedAt >= params.startHopDelayMs) {
                hasHopped = true
                hop()
            }
            return
        }
        if (isJumpArmed) {
            val isAllowed = now >= noJumpUntil && !isFacingVoid && now - jumpedAt >= params.blockZoneLockMs
            if (isAllowed && distance > JUMP_DISTANCE) {
                isJumpArmed = false
                hop()
            }
        } else if (distance <= params.rearmInnerDist && now - jumpedAt >= params.zoneRearmDelayMs) {
            isJumpArmed = true
        }
    }

    private fun hop() {
        jumpedAt = now()
        Movement.singleJump(RandomUtils.randomIntInRange(120, 160))
    }

    // --- Pas de côté

    private fun strafe(player: EntityPlayer, distance: Float, isFacingVoid: Boolean) {
        val now = now()
        val towardsCenter = center?.let { Side.left(WorldUtils.leftOrRightToPoint(player, it)) } ?: side
        if (isFacingVoid) return Strafe.towards(towardsCenter)

        // Pendant l'échange de coups, on reste bien en face
        if (now < clickUntil || now < pushUntil || distance < 2f) return Strafe.stop()

        val sinceChange = now - sideChangedAt
        if (side != towardsCenter && sinceChange > params.centerBiasIntervalMs) {
            turnTo(towardsCenter)
        } else if (sinceChange > params.strafePeriodMs || stall.isStalled(distance)) {
            turnTo(side.opposite)
        }
        Strafe.towards(side)
    }

    private fun turnTo(newSide: Side) {
        side = newSide
        sideChangedAt = now()
    }

    private companion object {
        /** De plus près, un saut laisserait le temps à l'adversaire de frapper le premier. */
        const val JUMP_DISTANCE = 7f
    }
}
