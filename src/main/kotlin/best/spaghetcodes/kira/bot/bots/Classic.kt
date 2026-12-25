package best.spaghetcodes.kira.bot.bots

import best.spaghetcodes.kira.bot.Match
import best.spaghetcodes.kira.bot.player.Movement
import best.spaghetcodes.kira.bot.tuning.ParamValues
import best.spaghetcodes.kira.utils.EntityUtils
import best.spaghetcodes.kira.utils.RandomUtils
import best.spaghetcodes.kira.utils.WorldUtils
import net.minecraft.entity.player.EntityPlayer

/** Classic, première version : fonce en sautant dès le début, jusqu'au premier tir à l'arc. */
class Classic(match: Match, values: ParamValues) : RodBowFighter(match, ClassicParams(values)) {

    private val parryMinDist = values["parryMinDist"].toFloat()
    private val parryCloseCancelDist = values["parryCloseCancelDist"].toFloat()
    private val parryDelayMs = values["allowParryDelayMs"].toLong()

    private var isRushing = true
    private var jumpedAt = 0L

    override fun onStart() {
        super.onStart()
        startFight()
        Movement.startSprinting()
    }

    override fun updateJump(player: EntityPlayer, distance: Float) {
        if (isRushing) Movement.startJumping() else Movement.stopJumping()
        if (parry.isActive && distance < parryCloseCancelDist) parry.cancel()
    }

    override fun onBowDrawn() {
        isRushing = false
    }

    override fun jumpOverBlock(player: EntityPlayer, distance: Float) {
        if (distance > 2.2f && player.onGround && !WorldUtils.isPathClear(player, 2f)) hop(150..240)
    }

    override fun jumpToClose(player: EntityPlayer, opponent: EntityPlayer, distance: Float) {
        if (isRushing || !player.onGround) return
        val pause = when {
            distance > 8f -> 520
            distance >= 4.5f && (opponentWatch.stillFor >= 6 || EntityUtils.entityFacingAway(player, opponent)) -> 720
            else -> return
        }
        if (now() - jumpedAt >= pause) hop(150..230)
    }

    override fun shouldParry(distance: Float): Boolean =
        !isRushing && distance >= parryCloseCancelDist && distance >= parryMinDist &&
            now() >= fightStartedAt + parryDelayMs

    private fun hop(holdMs: IntRange) {
        Movement.singleJump(RandomUtils.randomIntInRange(holdMs))
        jumpedAt = now()
    }
}
