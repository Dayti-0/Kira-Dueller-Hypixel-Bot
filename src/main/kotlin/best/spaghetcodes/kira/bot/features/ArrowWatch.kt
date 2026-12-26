package best.spaghetcodes.kira.bot.features

import best.spaghetcodes.kira.bot.player.Aim
import best.spaghetcodes.kira.bot.player.ArrowFlight
import best.spaghetcodes.kira.bot.tuning.ArrowShot
import best.spaghetcodes.kira.core.mc
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.entity.projectile.EntityArrow
import kotlin.math.hypot

/**
 * Regarde où passent les flèches du bot par rapport à l'adversaire, pour corriger les suivantes : [onPass]
 * est appelé pour chacune, avec sa visée, son vol, son passage, et vrai si elle a touché.
 *
 * Le jeu montre l'adversaire un peu en retard sur les flèches, parce qu'il lisse ses déplacements : le vol
 * est refait ici avec le même retard, pour comparer les deux au même instant.
 */
class ArrowWatch(private val onPass: (ArrowShot, ArrowFlight, ArrowFlight.Pass, Boolean) -> Unit) {

    private class Tracked(val shot: ArrowShot, val flight: ArrowFlight) {
        /** Le vol a déjà un tick quand la flèche apparaît. */
        var ticks = -SMOOTHING_TICKS - 1
        var pass: ArrowFlight.Pass? = null
        var passedFor = 0
    }

    private val tracked = ArrayList<Tracked>()
    private var lastShot = Aim.lastArrow
    private var expected: ArrowShot? = null
    private var expectedFor = 0
    private var lastArrowId = -1

    /** À appeler à la fin de chaque tick. */
    fun tick(player: EntityPlayer, opponent: EntityPlayer) {
        val latest = Aim.lastArrow
        if (latest !== lastShot) {
            lastShot = latest
            expected = latest
            expectedFor = 0
        }
        val shot = expected
        if (shot != null) {
            val arrow = newArrow(player)
            if (arrow != null) {
                lastArrowId = arrow.entityId
                tracked += Tracked(shot, ArrowFlight.of(arrow, player))
                expected = null
            } else if (++expectedFor > MAX_LATENCY_TICKS) {
                expected = null
            }
        }
        tracked.removeAll { follow(it, opponent) }
    }

    private fun newArrow(player: EntityPlayer): EntityArrow? =
        mc.theWorld.loadedEntityList.firstOrNull {
            it is EntityArrow && it.ticksExisted <= 2 && it.entityId != lastArrowId && isShotBy(player, it) && isFlying(it)
        } as EntityArrow?

    /** Le jeu ne reçoit pas toujours la vitesse des flèches : sans elle, impossible de dire où elles passent. */
    private fun isFlying(arrow: EntityArrow): Boolean = hypot(arrow.motionX, arrow.motionZ) > MIN_SPEED

    /** Vrai une fois la flèche passée, ou perdue. */
    private fun follow(arrow: Tracked, opponent: EntityPlayer): Boolean {
        if (++arrow.ticks <= 0) return false
        val pass = arrow.pass
        if (pass == null) {
            arrow.pass = arrow.flight.step(opponent.posX, opponent.posY, opponent.posZ)
            return arrow.ticks > MAX_FLIGHT_TICKS
        }
        // Le serveur annonce la blessure à peu près quand la flèche arrive : on lui laisse un peu de temps
        if (++arrow.passedFor < SMOOTHING_TICKS) return false
        if (pass.side <= MAX_SIDE) onPass(arrow.shot, arrow.flight, pass, opponent.hurtTime > 0)
        return true
    }

    private companion object {
        const val SMOOTHING_TICKS = 2
        const val MAX_LATENCY_TICKS = 40
        const val MAX_FLIGHT_TICKS = 80

        /** En blocs par tick. L'arc à peine bandé tire déjà à 0,3. */
        const val MIN_SPEED = 0.1

        /** Plus loin de lui, l'adversaire n'est plus celui qu'on visait : perle, mort, retour au départ. */
        const val MAX_SIDE = 5.0
    }
}

/** Certains serveurs ne disent pas qui a tiré : une flèche qui apparaît juste devant le joueur est la sienne. */
internal fun isShotBy(player: EntityPlayer, arrow: EntityArrow): Boolean {
    val shooter = arrow.shootingEntity ?: return player.getDistanceToEntity(arrow) < OWN_ARROW_DISTANCE
    return shooter === player
}

private const val OWN_ARROW_DISTANCE = 6f
