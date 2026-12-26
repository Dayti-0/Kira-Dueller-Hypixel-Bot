package best.spaghetcodes.kira.bot.control

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.bot.Script
import best.spaghetcodes.kira.bot.pause
import best.spaghetcodes.kira.bot.player.Aim
import best.spaghetcodes.kira.bot.player.Movement
import best.spaghetcodes.kira.utils.Clock
import best.spaghetcodes.kira.utils.Extensions.getVelocity
import best.spaghetcodes.kira.utils.RandomUtils
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemFood
import net.minecraft.item.ItemPotion
import net.minecraft.util.Vec3

/**
 * Nargue un adversaire qui prend le large pour se soigner : un ou deux accroupissements, mais pas à chaque
 * fois. Un objet par partie.
 */
class Taunt {

    private val gesture = Script()
    private val retreat = RetreatDetector()
    private var tauntedAt = 0L

    /** À appeler une fois par tick, après la stratégie. */
    fun tick(player: EntityPlayer, opponent: EntityPlayer, distance: Float) {
        // S'accroupir ralentit : pas pendant l'esquive d'une flèche, ni quand il revient se battre
        if (gesture.isRunning && (Aim.heldYaw != null || distance < RetreatDetector.CLOSE)) stop()
        if (!retreat.hasStarted(distance, isLeaving(player, opponent)) || !Kira.settings.tauntSneak) return
        if (Clock.now() - tauntedAt < PAUSE_MS || RandomUtils.randomIntInRange(1, 100) > CHANCE) return
        tauntedAt = Clock.now()
        gesture.run {
            pause(50..400)
            repeat(RandomUtils.randomIntInRange(1, 2)) {
                Movement.startSneaking()
                pause(120..200)
                Movement.stopSneaking()
                pause(90..150)
            }
        }
    }

    private fun stop() {
        gesture.cancel()
        Movement.stopSneaking()
    }

    /** Il s'éloigne, ou il mange ou boit. */
    private fun isLeaving(player: EntityPlayer, opponent: EntityPlayer): Boolean {
        val held = opponent.heldItem?.item
        if (opponent.isUsingItem && (held is ItemFood || held is ItemPotion)) return true
        val away = Vec3(opponent.posX - player.posX, 0.0, opponent.posZ - player.posZ).normalize()
        return opponent.getVelocity().dotProduct(away) > LEAVING_SPEED
    }

    private companion object {
        const val CHANCE = 40
        const val PAUSE_MS = 12_000L

        /** Un joueur qui marche fait 0,2 bloc par tick. */
        const val LEAVING_SPEED = 0.1
    }
}

/** Repère un adversaire qui rompt le contact pour de bon, et pas un simple recul après un coup. */
internal class RetreatDetector {

    private var leavingFor = 0
    private var wasClose = false

    /** À appeler une fois par tick. Ne répond oui qu'une fois, jusqu'au retour au contact. */
    fun hasStarted(distance: Float, isLeaving: Boolean): Boolean {
        if (distance < CLOSE) {
            wasClose = true
            leavingFor = 0
        }
        if (!wasClose) return false
        leavingFor = (leavingFor + if (isLeaving) 1 else -1).coerceAtLeast(0)
        if (distance < FAR || leavingFor < LEAVING_TICKS) return false
        wasClose = false
        return true
    }

    companion object {
        const val CLOSE = 5f
        private const val FAR = 8f
        private const val LEAVING_TICKS = 12
    }
}
