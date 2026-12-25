package best.spaghetcodes.kira.bot.features

import best.spaghetcodes.kira.bot.player.Movement
import best.spaghetcodes.kira.utils.RandomUtils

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
