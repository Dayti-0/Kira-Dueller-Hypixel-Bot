package best.spaghetcodes.kira.bot.features

import best.spaghetcodes.kira.bot.player.Movement
import best.spaghetcodes.kira.utils.Clock
import best.spaghetcodes.kira.utils.RandomUtils
import kotlin.math.abs

/** Côté vers lequel se décaler. */
enum class Side {
    LEFT, RIGHT, NONE;

    val opposite: Side
        get() = when (this) {
            LEFT -> RIGHT
            RIGHT -> LEFT
            NONE -> NONE
        }

    companion object {
        fun left(isLeft: Boolean): Side = if (isLeft) LEFT else RIGHT

        fun random(): Side = if (RandomUtils.randomIntInRange(0, 1) == 1) RIGHT else LEFT
    }
}

/**
 * Rythme de pas de côté difficile à suivre : des allers-retours très rapides, puis un côté tenu un
 * court moment, et ainsi de suite.
 *
 * @param burstChance chances, sur 100, de choisir les allers-retours
 */
class BurstStrafe(
    private val burstWindow: IntRange,
    private val burstFlip: IntRange,
    private val holdWindow: IntRange,
    private val burstChance: Int = 50
) {
    /** Côté du moment. Peut être imposé : le rythme repart de là. */
    var side = Side.random()

    private var isBurst = true
    private var windowEndsAt = 0L
    private var flipAt = 0L

    /** À appeler à chaque passage. */
    fun update() {
        val now = Clock.now()
        if (now >= windowEndsAt) {
            val roll = RandomUtils.randomIntInRange(0, 99)
            isBurst = roll < burstChance
            if (isBurst) {
                windowEndsAt = now + RandomUtils.randomIntInRange(burstWindow)
                flipAt = now + RandomUtils.randomIntInRange(burstFlip)
            } else {
                windowEndsAt = now + RandomUtils.randomIntInRange(holdWindow)
                side = Side.left(roll < (burstChance + 100) / 2)
            }
        } else if (isBurst && now >= flipAt) {
            side = side.opposite
            flipAt = now + RandomUtils.randomIntInRange(burstFlip)
        }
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

    /** Se décale vers [side], sans pas de côté aléatoires. Sans préférence, tire un côté au hasard. */
    fun towards(side: Side) {
        Movement.stopRandomStrafe()
        when (side) {
            Side.LEFT -> { Movement.stopRight(); Movement.startLeft() }
            Side.RIGHT -> { Movement.stopLeft(); Movement.startRight() }
            Side.NONE -> if (RandomUtils.randomBool()) Movement.startLeft() else Movement.startRight()
        }
    }

    /** Change de côté tout seul de temps en temps. */
    fun wander() = Movement.startRandomStrafe(1000, 2000)

    fun stop() {
        Movement.stopRandomStrafe()
        Movement.clearLeftRight()
    }
}
