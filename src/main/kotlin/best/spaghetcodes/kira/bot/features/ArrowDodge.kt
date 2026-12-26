package best.spaghetcodes.kira.bot.features

import best.spaghetcodes.kira.bot.player.ArrowFlight
import best.spaghetcodes.kira.bot.player.Mouse
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.utils.Clock
import best.spaghetcodes.kira.utils.Extensions.getVelocity
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.entity.projectile.EntityArrow
import net.minecraft.util.Vec3
import kotlin.math.abs

/**
 * Esquive les flèches : se tourne sur le côté, saute en courant, puis revient sur l'adversaire.
 *
 * On ne court vite que là où l'on regarde. Se décaler en gardant l'adversaire dans le viseur déplace deux
 * fois moins loin pendant le vol de la flèche. De près, tourner la tête coûterait plus cher que la flèche :
 * l'esquive ne sert que de loin.
 */
class ArrowDodge(private val bow: BowShooter, private val dash: Dash = Dash()) {

    private var arrow: EntityArrow? = null
    private var startedAt = 0L

    /** Une flèche va toucher, mais il n'y a ni le temps ni la place de l'éviter. */
    var isCornered = false
        private set

    val isActive: Boolean
        get() = arrow != null

    /**
     * À appeler à chaque passage. Vrai pendant l'esquive : la stratégie ne doit alors toucher ni au regard
     * ni aux déplacements.
     */
    fun tick(player: EntityPlayer, distance: Float): Boolean {
        isCornered = false
        val current = arrow
        if (current != null) {
            if (isOver(player, current, distance)) stop() else dash.tick(player)
        } else if (distance >= MIN_DISTANCE && !isAboutToShoot()) {
            findThreat(player)?.let { start(player, it) }
        }
        return isActive
    }

    /** L'arc est presque bandé : autant tirer d'abord. */
    private fun isAboutToShoot(): Boolean = bow.isDrawing && bow.remainingMs < FINISH_SHOT_MS

    fun stop() {
        if (!isActive) return
        arrow = null
        dash.stop()
    }

    // --- Repérer la flèche

    private class Threat(val arrow: EntityArrow, val flight: ArrowFlight, val pass: ArrowFlight.Pass)

    private fun findThreat(player: EntityPlayer): Threat? = mc.theWorld.loadedEntityList.asSequence()
        .filterIsInstance<EntityArrow>()
        .filter { isFlying(it) && !isShotBy(player, it) }
        .mapNotNull { arrow ->
            val flight = ArrowFlight.of(arrow, arrow.shootingEntity)
            flight.passAt(player.posX, player.posY, player.posZ, MAX_FLIGHT_TICKS)?.let { Threat(arrow, flight, it) }
        }
        .filter { it.pass.ticks >= MIN_FLIGHT_TICKS && willHit(player, it) }
        .minByOrNull { it.pass.ticks }

    /** Une flèche plantée ne bouge plus. */
    private fun isFlying(arrow: EntityArrow) = !arrow.isDead && (arrow.posX != arrow.prevPosX || arrow.posZ != arrow.prevPosZ)

    /** Vrai si la flèche touchera en continuant d'avancer comme maintenant. */
    private fun willHit(player: EntityPlayer, threat: Threat): Boolean {
        val drift = sideOf(threat.flight, player.getVelocity()) * threat.pass.ticks
        return abs(sideOf(threat) - drift) < DANGER && threat.pass.height in -DANGER..PLAYER_HEIGHT + DANGER
    }

    /** Position de la flèche à son passage, comptée vers la gauche de celui qui l'a tirée. */
    private fun sideOf(threat: Threat): Double = sideOf(threat.flight, Vec3(threat.pass.dx, 0.0, threat.pass.dz))

    private fun sideOf(flight: ArrowFlight, vector: Vec3): Double =
        vector.xCoord * flight.directionZ - vector.zCoord * flight.directionX

    // --- L'éviter

    private fun start(player: EntityPlayer, threat: Threat) {
        val arrowSide = sideOf(threat)
        val drift = sideOf(threat.flight, player.getVelocity()) * DRIFT_TICKS
        val reach = reachIn(threat.pass.ticks)
        // Du côté où elle passera le plus loin, s'il y a la place d'y courir
        val best = listOf(-1, 1)
            .sortedByDescending { abs(arrowSide - drift - it * reach) }
            .firstOrNull { abs(arrowSide - drift - it * reach) >= SAFE && Dash.hasRoom(player, direction(threat.flight, it)) }
        if (best == null) {
            isCornered = true
            return
        }
        arrow = threat.arrow
        startedAt = Clock.now()
        // Un joueur qui bande son arc ou bloque à l'épée marche cinq fois moins vite
        bow.giveUp()
        if (!bow.isBusy) Mouse.releaseRight()
        dash.start(player, direction(threat.flight, best))
    }

    /** Direction de course : de côté, et un peu vers l'adversaire pour ne pas perdre de terrain. */
    private fun direction(flight: ArrowFlight, side: Int): Vec3 =
        Vec3(flight.directionZ * side - flight.directionX * ADVANCE, 0.0, -flight.directionX * side - flight.directionZ * ADVANCE).normalize()

    /** Chemin parcouru de côté en [ticks] ticks : le temps de se tourner, puis un saut en sprint. */
    private fun reachIn(ticks: Double): Double =
        if (ticks <= TURN_TICKS) 0.15 * ticks else 0.15 * TURN_TICKS + SPRINT_JUMP_SPEED * (ticks - TURN_TICKS)

    private fun isOver(player: EntityPlayer, arrow: EntityArrow, distance: Float): Boolean {
        if (distance < GIVE_UP_DISTANCE || Clock.now() - startedAt > MAX_MS || !isFlying(arrow)) return true
        return ArrowFlight.of(arrow, arrow.shootingEntity).passAt(player.posX, player.posY, player.posZ, 1) != null
    }

    private companion object {
        /** De plus près, la flèche arrive avant la fin du saut, et l'adversaire profiterait de ne plus être visé. */
        const val MIN_DISTANCE = 14f
        const val GIVE_UP_DISTANCE = 9f

        /** Déjà trop près pour que bouger y change quelque chose : autant finir son tir. */
        const val MIN_FLIGHT_TICKS = 3
        const val MAX_FLIGHT_TICKS = 40
        const val MAX_MS = 1000L
        const val FINISH_SHOT_MS = 200L

        /** Écart sous lequel une flèche risque de toucher : la moitié du corps, la marge du jeu et un peu de doute. */
        const val DANGER = 1.0

        /** Écart à atteindre pour que l'esquive vaille la peine. */
        const val SAFE = 0.8
        const val PLAYER_HEIGHT = 1.8

        const val TURN_TICKS = 2.0
        const val SPRINT_JUMP_SPEED = 0.37

        /** L'élan se perd vite au sol. */
        const val DRIFT_TICKS = 2.0
        const val ADVANCE = 0.25
    }
}
