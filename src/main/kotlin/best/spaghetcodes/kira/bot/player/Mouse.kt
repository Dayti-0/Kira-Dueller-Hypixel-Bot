package best.spaghetcodes.kira.bot.player

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.utils.Clock
import best.spaghetcodes.kira.utils.EntityUtils
import best.spaghetcodes.kira.utils.RandomUtils
import best.spaghetcodes.kira.utils.Task
import best.spaghetcodes.kira.utils.Tasks
import net.minecraft.entity.player.EntityPlayer

/** Clics du bot. La visée est dans [Aim]. */
object Mouse {

    private const val LEFT_HOLD_TICKS_MIN = 1
    private const val LEFT_HOLD_TICKS_MAX = 3
    private const val JITTER_MS = 20
    private const val MIN_DELAY_MS = 5

    private var clicking = false
    private var leftHoldTicks = 0
    private var nextClickAt = 0L
    private var rightRelease: Task? = null

    /** Cadence du moment, ou 0 si le bot ne clique pas. */
    var clicksPerSecond = 0
        private set

    val isRightDown: Boolean
        get() = Keys.isHeld(Key.USE)

    fun startClicking() {
        if (Kira.settings.kiraHit) clicking = true
    }

    fun stopClicking() {
        clicking = false
        nextClickAt = 0L
        clicksPerSecond = 0
    }

    /** Clic droit maintenu [durationMs] millisecondes. Sans effet si le bouton est déjà enfoncé. */
    fun rightClick(durationMs: Int) {
        if (isRightDown) return
        Keys.press(Key.USE)
        rightRelease = Tasks.match.after(durationMs, ::releaseRight)
    }

    /** Relâche tout de suite, et oublie la durée prévue : elle ne doit pas couper le clic suivant. */
    fun releaseRight() {
        rightRelease?.cancel()
        rightRelease = null
        Keys.release(Key.USE)
    }

    /** Appelé à chaque demi-tick : le clic part au plus près du moment prévu. */
    fun tick(player: EntityPlayer, target: EntityPlayer?) {
        if (clicking && target != null) clickWhenDue(player, target)
        if (leftHoldTicks > 0) leftHoldTicks-- else Keys.release(Key.ATTACK)
    }

    private fun clickWhenDue(player: EntityPlayer, target: EntityPlayer) {
        if (!Kira.settings.kiraHit || player.isUsingItem) return
        if (EntityUtils.getDistanceNoY(player, target) > Kira.settings.maxDistanceAttack) return

        if (nextClickAt == 0L) scheduleNextClick()
        if (Clock.now() >= nextClickAt) {
            click(player)
            scheduleNextClick()
        }
    }

    private fun click(player: EntityPlayer) {
        player.swingItem()
        Keys.press(Key.ATTACK)
        leftHoldTicks = RandomUtils.randomIntInRange(LEFT_HOLD_TICKS_MIN, LEFT_HOLD_TICKS_MAX)
        mc.objectMouseOver?.entityHit?.let { mc.playerController.attackEntity(player, it) }
    }

    /** La cadence varie d'un clic par seconde au plus à chaque clic, sans jamais s'arrêter net. */
    private fun scheduleNextClick() {
        val range = Kira.settings.clicksPerSecond
        clicksPerSecond = if (clicksPerSecond == 0) {
            RandomUtils.randomIntInRange(range.first, range.last)
        } else {
            (clicksPerSecond + RandomUtils.randomIntInRange(-1, 1)).coerceIn(range)
        }
        val delay = 1000 / clicksPerSecond + RandomUtils.randomIntInRange(-JITTER_MS, JITTER_MS)
        nextClickAt = Clock.now() + delay.coerceAtLeast(MIN_DELAY_MS)
    }
}
