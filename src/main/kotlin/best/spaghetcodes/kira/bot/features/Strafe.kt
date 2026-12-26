package best.spaghetcodes.kira.bot.features

import best.spaghetcodes.kira.bot.player.Movement
import best.spaghetcodes.kira.utils.Clock
import best.spaghetcodes.kira.utils.RandomUtils
import kotlin.math.abs

/** Côté vers lequel se décaler. */
enum class Side {
    LEFT, RIGHT;

    val opposite: Side
        get() = if (this == LEFT) RIGHT else LEFT

    companion object {
        fun left(isLeft: Boolean): Side = if (isLeft) LEFT else RIGHT

        fun random(): Side = if (RandomUtils.randomIntInRange(0, 1) == 1) RIGHT else LEFT
    }
}

/** Repère un face-à-face figé : l'écart ne change plus de [step] blocs pendant [delayMs]. */
class StallDetector(private val step: Float, private val delayMs: Int) {
    private var reference = 0f
    private var since = 0L

    /** À appeler à chaque passage. Ne répond oui qu'une fois par période. */
    fun isStalled(distance: Float): Boolean {
        val now = Clock.now()
        if (since == 0L || abs(distance - reference) >= step) {
            reference = distance
            since = now
        }
        if (now - since < delayMs) return false
        since = now
        return true
    }
}

object Strafe {

    /**
     * Plus près, courir droit sur l'adversaire rapporte plus : se décaler ralentit l'approche et fait
     * sortir du viseur au moment de frapper.
     */
    const val MIN_DISTANCE = 6.5f

    /** Se décale vers [side], sans pas de côté aléatoires. */
    fun towards(side: Side) {
        Movement.stopRandomStrafe()
        when (side) {
            Side.LEFT -> { Movement.stopRight(); Movement.startLeft() }
            Side.RIGHT -> { Movement.stopLeft(); Movement.startRight() }
        }
    }

    /** Change de côté tout seul de temps en temps. */
    fun wander() = Movement.startRandomStrafe(1000, 2000)

    fun stop() {
        Movement.stopRandomStrafe()
        Movement.clearLeftRight()
    }
}
