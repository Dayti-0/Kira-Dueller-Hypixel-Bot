package best.spaghetcodes.kira.bot.bots

import best.spaghetcodes.kira.bot.Match
import best.spaghetcodes.kira.bot.player.Inventory
import best.spaghetcodes.kira.bot.player.Movement
import best.spaghetcodes.kira.bot.tuning.ParamValues
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.utils.EntityUtils
import best.spaghetcodes.kira.utils.RandomUtils
import best.spaghetcodes.kira.utils.WorldUtils
import net.minecraft.entity.player.EntityPlayer
import kotlin.math.max

/**
 * Classic, deuxième version : attend que la partie soit bien lancée, ne saute que loin de
 * l'adversaire, et pare dès que l'arc d'en face est bandé.
 */
class ClassicV2(match: Match, values: ParamValues) : RodBowFighter(match, ClassicParams(values)) {

    private val noJumpDist = values["antiJumpZoneDist"].toFloat()
    private val firstJumpDelayMs = values["startupJumpDelayMs"].toInt()
    private val jumpPauseMs = values["continuousJumpMinIntervalMs"].toLong()
    private val parryCloseCancelDist = values["parryCloseCancelDist"].toFloat()
    private val parryDelayMs = values["allowParryDelayMs"].toLong()
    private val readsDrawnBow = values["bowDrawParryEnabled"] > 0

    private var readyTicks = 0
    private var isStarted = false
    private var bowUsed = false

    // Sauts
    private var isJumping = false
    private var jumpedAt = 0L
    private var closingJumpAt = 0L
    private var reachedMelee = false
    private var leftMeleeAt = 0L

    // Quelques coups dans le vide en approchant, une seule fois par partie
    private var swungEarly = false
    private var wasInSwingRange = false

    override val isBowThreat: Boolean
        get() = opponentWatch.isAiming || opponentWatch.isDrawingBow

    /** Le tableau des scores apparaît quand la partie est vraiment lancée : avant, on ne touche à rien. */
    override fun isReady(player: EntityPlayer): Boolean {
        if (isStarted) return true
        readyTicks = if (isScoreboardShown() && player.onGround) readyTicks + 1 else 0
        val isLate = now() - match.startedAt > START_TIMEOUT_MS
        if (readyTicks < START_TICKS && !isLate) return false

        isStarted = true
        startFight()
        if (!isLate) Movement.startSprinting()
        after(firstJumpDelayMs) {
            val opponent = match.opponent ?: return@after
            if (EntityUtils.getDistanceNoY(player, opponent) > noJumpDist && !bow.isDrawing) hop(150..230)
        }
        return true
    }

    override fun onSearch(player: EntityPlayer) {
        isReady(player)
    }

    private fun isScoreboardShown(): Boolean {
        val scoreboard = mc.theWorld?.scoreboard ?: return false
        return scoreboard.getObjectiveInDisplaySlot(1) != null || scoreboard.getObjectiveInDisplaySlot(0) != null
    }

    override fun updateJump(player: EntityPlayer, distance: Float) {
        isJumping = !bow.isDrawing && wantsToJump(distance)
        if (isJumping) {
            Movement.startForward()
            Movement.startSprinting()
            Movement.startJumping()
        } else {
            Movement.stopJumping()
        }
        swingWhileClosing(player, distance)
    }

    /** Avant le premier contact, saute tout le temps ; ensuite, seulement après 3 s passées loin. */
    private fun wantsToJump(distance: Float): Boolean {
        if (distance <= noJumpDist) {
            reachedMelee = true
            leftMeleeAt = 0L
            return false
        }
        if (!reachedMelee) return true
        if (leftMeleeAt == 0L) leftMeleeAt = now()
        return now() - leftMeleeAt >= BACK_TO_JUMP_MS
    }

    private fun swingWhileClosing(player: EntityPlayer, distance: Float) {
        val inRange = distance in 14f..20f
        if (inRange && !wasInSwingRange && !swungEarly) {
            swungEarly = true
            var delay = 0
            repeat(RandomUtils.randomIntInRange(2, 4)) {
                after(delay) {
                    if (isBusy()) return@after
                    Inventory.select("sword")
                    player.swingItem()
                }
                delay += RandomUtils.randomIntInRange(110, 170)
            }
        }
        wasInSwingRange = inRange
    }

    override fun jumpOverBlock(player: EntityPlayer, distance: Float) {
        if (bow.isDrawing || distance <= max(noJumpDist, 2.2f) || !player.onGround || !canHop()) return
        if (!WorldUtils.isPathClear(player, 2f)) {
            hop(150..240)
            closingJumpAt = now()
        }
    }

    override fun jumpToClose(player: EntityPlayer, opponent: EntityPlayer, distance: Float) {
        if (isJumping || distance <= noJumpDist || !player.onGround || !canHop()) return
        val pause = when {
            distance >= noJumpDist + 2f -> 520
            opponentWatch.stillFor >= 6 || EntityUtils.entityFacingAway(player, opponent) -> 720
            else -> return
        }
        if (now() - closingJumpAt < pause) return
        hop(150..230)
        closingJumpAt = now()
    }

    override fun canHop(): Boolean = now() - jumpedAt >= jumpPauseMs

    override fun onHop() {
        jumpedAt = now()
    }

    private fun hop(holdMs: IntRange) {
        Movement.singleJump(RandomUtils.randomIntInRange(holdMs))
        jumpedAt = now()
    }

    override fun shouldParry(distance: Float): Boolean =
        bowUsed && now() >= fightStartedAt + parryDelayMs &&
            (distance >= parryCloseCancelDist || (readsDrawnBow && opponentWatch.isDrawingBow))

    override fun onBowDrawn() {
        bowUsed = true
        isJumping = false
        Movement.releaseJump()
    }

    private companion object {
        const val START_TIMEOUT_MS = 1500L

        /** Deux passages par tick : le joueur est au sol depuis deux ticks et demi. */
        const val START_TICKS = 5
        const val BACK_TO_JUMP_MS = 3000L
    }
}
