package best.spaghetcodes.kira.gametest

import java.util.Random
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * La façon de se battre de l'adversaire : celle d'un joueur correct, ni débutant ni robot.
 *
 * Il voit l'autre avec le retard du réseau, met un instant à suivre ses changements de direction, et ne le
 * touche que s'il l'a dans son viseur, à trois blocs au plus. Rien ici ne dépend de Minecraft.
 */
class Fighter(private val random: Random) {

    /** Un endroit, au niveau des pieds. */
    class Point(val x: Double, val y: Double, val z: Double)

    var yaw = 180f
        private set
    var pitch = 0f
        private set
    var forward = 0f
        private set
    var strafe = 0f
        private set
    var isSprinting = false
        private set

    /** Vrai pendant le tick où il clique avec l'autre dans son viseur. */
    var isStriking = false
        private set

    /** Distance à laquelle il voit l'autre. */
    var distance = 0.0
        private set

    private val places = ArrayDeque<Point>()
    private var tremble = 0f
    private var clickIn = 0
    private var strafeFor = 0
    private var restFor = 0

    /** Un coup en courant repousse plus loin, mais une seule fois : il faut lâcher la course puis la reprendre. */
    private var hasLostSprint = false

    /**
     * @param keepsAway il se bat à l'arc : inutile de venir au contact
     * @param isSlowed il se sert d'un objet, ce qui interdit de courir
     */
    fun tick(me: Point, target: Point, keepsAway: Boolean = false, isSlowed: Boolean = false) {
        places.addLast(target)
        if (places.size > DISPLAY_TICKS + REACTION_TICKS + 1) places.removeFirst()
        val shown = places[(places.size - 1 - DISPLAY_TICKS).coerceAtLeast(0)]
        distance = hypot(shown.x - me.x, shown.z - me.z)

        tremble += random.nextGaussian().toFloat() * TREMBLE - tremble * 0.2f
        look(me, expected(REACTION_TICKS), -CHEST_BELOW_EYES)
        walk(keepsAway, isSlowed)
        isStriking = false
        if (--clickIn <= 0) {
            clickIn = 2 + random.nextInt(2)
            isStriking = reach(me, shown) <= REACH && isAimingAt(me, shown)
        }
    }

    /** Vise pour une flèche : l'autre aura bougé d'ici [flightTicks], et elle retombe en chemin. */
    fun aimArrow(me: Point, flightTicks: Double, drop: Double) =
        look(me, expected(DISPLAY_TICKS + REACTION_TICKS + flightTicks.toInt()), drop - CHEST_BELOW_EYES)

    /** Il vient de toucher en courant. Une fois sur deux, il pense à relancer sa course. */
    fun onSprintHit() {
        hasLostSprint = true
        if (random.nextBoolean()) restFor = 2
    }

    /** Là où il croit trouver l'autre [ticks] plus tard que ce à quoi il a eu le temps de réagir. */
    private fun expected(ticks: Int): Point {
        val old = places.first()
        val next = places[minOf(2, places.size - 1)]
        return Point(old.x + (next.x - old.x) / 2 * ticks, old.y, old.z + (next.z - old.z) / 2 * ticks)
    }

    /** [height] : hauteur visée, depuis ses yeux si les deux sont au même niveau. */
    private fun look(me: Point, at: Point, height: Double) {
        yaw += wrap(yawTo(me, at) + tremble - yaw).coerceIn(-TURN_SPEED, TURN_SPEED)
        pitch = -Math.toDegrees(atan2(at.y - me.y + height, hypot(at.x - me.x, at.z - me.z))).toFloat()
    }

    private fun walk(keepsAway: Boolean, isSlowed: Boolean) {
        if (--strafeFor <= 0) {
            strafeFor = 8 + random.nextInt(20)
            strafe = (random.nextInt(3) - 1).toFloat()
        }
        if (restFor > 0) restFor--
        forward = if (restFor > 0 || keepsAway && distance < 18) 0f else 1f
        isSprinting = forward > 0 && !isSlowed && !hasLostSprint
        if (forward == 0f) hasLostSprint = false
    }

    private fun isAimingAt(me: Point, shown: Point): Boolean {
        val error = abs(wrap(yawTo(me, shown) - yaw))
        return error < Math.toDegrees(atan(HALF_WIDTH / distance.coerceAtLeast(HALF_WIDTH)))
    }

    /** Distance entre ses yeux et le corps de l'autre. */
    private fun reach(me: Point, at: Point): Double {
        val x = me.x.coerceIn(at.x - HALF_WIDTH, at.x + HALF_WIDTH) - me.x
        val y = (me.y + EYES).coerceIn(at.y, at.y + BODY_HEIGHT) - (me.y + EYES)
        val z = me.z.coerceIn(at.z - HALF_WIDTH, at.z + HALF_WIDTH) - me.z
        return sqrt(x * x + y * y + z * z)
    }

    private fun yawTo(me: Point, at: Point) = Math.toDegrees(atan2(at.z - me.z, at.x - me.x)).toFloat() - 90f

    private fun wrap(angle: Float): Float {
        val turned = angle % 360f
        return if (turned >= 180f) turned - 360f else if (turned < -180f) turned + 360f else turned
    }

    private companion object {
        /** Retard de ce qu'il voit, le même que pour le bot : un tick de trajet et trois pour lisser les déplacements. */
        const val DISPLAY_TICKS = 4

        /** Temps pour réagir à ce qu'il voit. */
        const val REACTION_TICKS = 3

        /** En degrés par tick. */
        const val TURN_SPEED = 25f

        /** Imprécision de sa main, en degrés. */
        const val TREMBLE = 1f

        const val REACH = 3.0
        const val EYES = 1.62
        const val CHEST_BELOW_EYES = 0.4
        const val BODY_HEIGHT = 1.8

        /** Le jeu laisse un dixième de bloc de marge autour du corps. */
        const val HALF_WIDTH = 0.4
    }
}
