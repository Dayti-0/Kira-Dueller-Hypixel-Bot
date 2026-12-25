package best.spaghetcodes.kira.bot.control

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.bot.Match
import best.spaghetcodes.kira.bot.player.Mouse
import best.spaghetcodes.kira.core.HitBlockMode
import best.spaghetcodes.kira.utils.Clock
import best.spaghetcodes.kira.utils.EntityUtils
import best.spaghetcodes.kira.utils.RandomUtils
import best.spaghetcodes.kira.utils.Tasks
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemSword
import net.minecraft.util.Vec3
import kotlin.math.hypot

/** « Hit & Block » : bloque brièvement à l'épée juste après avoir touché. Un objet par partie. */
class HitBlock(private val match: Match) {

    private var blockingUntil = 0L
    private var hitsSinceBlock = 0
    private var hitsWanted = 0
    private var previousHitAt = 0L

    val isActive: Boolean
        get() = Clock.now() < blockingUntil

    fun onHitLanded(player: EntityPlayer) {
        val opponent = match.opponent ?: return
        if (!Kira.settings.hitBlock || !match.mode.hasSwordBlock) return
        if (player.heldItem?.item !is ItemSword) return
        val distance = EntityUtils.getDistanceNoY(player, opponent)
        if (distance > MAX_DISTANCE) return

        when (Kira.settings.blockMode) {
            HitBlockMode.CHANCE -> if (!isActive && isLucky()) block()
            HitBlockMode.HITS -> countHit()
            HitBlockMode.PREDICTION -> if (!isActive && isTradeLikely(player, opponent, distance) && isLucky()) {
                block((Kira.settings.hitBlockDurationTicks * TICK_MS).coerceAtLeast(10), 0)
            }
        }
        previousHitAt = Clock.now()
    }

    private fun countHit() {
        if (Clock.now() - previousHitAt > FORGET_HITS_MS) {
            hitsSinceBlock = 0
            hitsWanted = 0
        }
        hitsSinceBlock++
        if (isActive) return
        if (hitsWanted == 0) {
            val range = Kira.settings.hitsBeforeBlock
            hitsWanted = RandomUtils.randomIntInRange(range.first, range.last)
        }
        if (hitsSinceBlock >= hitsWanted) {
            block()
            hitsSinceBlock = 0
            hitsWanted = 0
        }
    }

    private fun isLucky(): Boolean {
        val chance = Kira.settings.hitBlockChance
        return chance > 0 && RandomUtils.randomIntInRange(1, 100) <= chance
    }

    private fun block(
        durationMs: Int = RandomUtils.randomIntInRange(40, 80),
        delayMs: Int = RandomUtils.randomIntInRange(0, 20)
    ) {
        blockingUntil = Clock.now() + delayMs + durationMs
        Tasks.match.after(delayMs) { Mouse.rightClick(durationMs) }
    }

    /** Bloquer ne sert que si l'adversaire peut rendre le coup, pas quand il est en train de reculer. */
    private fun isTradeLikely(player: EntityPlayer, opponent: EntityPlayer, distance: Float): Boolean {
        val settings = Kira.settings
        if (distance >= settings.hitBlockTradeDistance) return false

        val now = Clock.now()
        val sinceLanded = now - match.lastHitLandedAt
        if (sinceLanded > settings.recentHitTargetTicks * TICK_MS) return false

        val isPushedBack = (match.previousDistance > 0f && distance - match.previousDistance > 0.05f) ||
            hypot(opponent.posX - opponent.lastTickPosX, opponent.posZ - opponent.lastTickPosZ) > 0.35
        val hitBack = match.lastHitTakenAt > match.lastHitLandedAt
        if (sinceLanded <= settings.hitBlockComboTicks * TICK_MS && isPushedBack && !hitBack) return false

        val wasHitRecently = match.lastHitTakenAt > 0 && now - match.lastHitTakenAt <= settings.recentHitSelfTicks * TICK_MS
        return wasHitRecently || distance <= settings.hitBlockTradeDistance - 0.3f || isFacing(opponent, player)
    }

    private fun isFacing(from: EntityPlayer, to: EntityPlayer): Boolean {
        val look = Vec3(from.lookVec.xCoord, 0.0, from.lookVec.zCoord).normalize()
        val direction = Vec3(to.posX - from.posX, 0.0, to.posZ - from.posZ).normalize()
        return look.dotProduct(direction) > 0.7
    }

    private companion object {
        const val MAX_DISTANCE = 4f
        const val FORGET_HITS_MS = 2000L
        const val TICK_MS = 50
    }
}
