package best.spaghetcodes.kira.bot.features

import best.spaghetcodes.kira.bot.player.Inventory
import best.spaghetcodes.kira.bot.player.Mouse
import best.spaghetcodes.kira.bot.player.Movement
import best.spaghetcodes.kira.utils.Clock
import best.spaghetcodes.kira.utils.RandomUtils

/** Bloque à l'épée pour encaisser une flèche, en continuant d'avancer par petits sauts de côté. */
class SwordParry(
    private val holdMs: IntRange,
    private val cooldownMs: Int,
    private val jumpCooldownMs: Int
) {
    private var startedAt = 0L
    private var endsAt = 0L
    private var lockedUntil = 0L
    private var flipAt = 0L
    private var jumpedAt = 0L

    /** Côté vers lequel se décaler pendant la parade. */
    var side = Side.random()
        private set

    val isActive: Boolean
        get() = Mouse.isRightDown && Clock.now() < endsAt && Inventory.isHolding("sword")

    val isReady: Boolean
        get() {
            val now = Clock.now()
            return !Mouse.isRightDown && now >= lockedUntil && now - startedAt > cooldownMs
        }

    fun start() {
        val now = Clock.now()
        val duration = RandomUtils.randomIntInRange(holdMs)
        startedAt = now
        endsAt = now + duration
        side = Side.random()
        flipAt = now + RandomUtils.randomIntInRange(260, 420)
        Mouse.rightClick(duration)
    }

    /** L'adversaire arrive au contact : mieux vaut frapper. */
    fun cancel() {
        if (!isActive) return
        Mouse.releaseRight()
        endsAt = 0L
        lockedUntil = Clock.now() + 700
    }

    /** Petit saut de côté, si le précédent est assez loin. Renvoie vrai s'il a eu lieu. */
    fun hop(): Boolean {
        val now = Clock.now()
        if (now - jumpedAt < jumpCooldownMs) return false
        if (RandomUtils.randomIntInRange(0, 1) == 1 || now >= flipAt) {
            side = side.opposite
            flipAt = now + RandomUtils.randomIntInRange(260, 420)
        }
        Movement.singleJump(RandomUtils.randomIntInRange(140, 210))
        Movement.startForward()
        Movement.startSprinting()
        jumpedAt = now
        return true
    }
}
