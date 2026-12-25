package best.spaghetcodes.kira.bot.player

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.bot.LobbyWalk
import best.spaghetcodes.kira.utils.RandomUtils
import best.spaghetcodes.kira.utils.Tasks
import net.minecraft.entity.player.EntityPlayer
import kotlin.math.PI
import kotlin.math.cos

/**
 * Fait bouger le joueur dans la salle d'attente.
 *
 * - [LobbyWalk.FAST_FORWARD] : court et saute tout droit, avec un demi-tour arrondi toutes les 8,5 s.
 * - [LobbyWalk.SUMO] : tourne en rond en sautant, car la plateforme est petite.
 */
object LobbyMovement {

    private var walk: Walk? = null
    private var kind: LobbyWalk? = null

    fun start(wanted: LobbyWalk) {
        if (!Kira.settings.lobbyMovement || wanted == kind) return
        stop()
        kind = wanted
        walk = when (wanted) {
            LobbyWalk.FAST_FORWARD -> ForwardWalk()
            LobbyWalk.SUMO -> CircleWalk()
        }
    }

    fun stop() {
        val current = walk ?: return
        walk = null
        kind = null
        current.stop()
        Movement.clearAll()
    }

    /** Appelé une fois par tick. */
    fun tick(player: EntityPlayer) {
        val current = walk ?: return
        if (!Kira.settings.lobbyMovement) return stop()
        Movement.startForward()
        Movement.startSprinting()
        current.tick(player)
    }

    private interface Walk {
        fun tick(player: EntityPlayer)
        fun stop() {}
    }

    private class ForwardWalk : Walk {
        private var turn: Turn? = null
        private var turnsRight = true
        private var strafeTicks = 0

        private val turnTask = Tasks.match.every(TURN_EVERY_MS) {
            turnsRight = !turnsRight
            val ticks = RandomUtils.randomIntInRange(13, 20)
            val angle = (if (turnsRight) 180f else -180f) + RandomUtils.randomDoubleInRange(-6.0, 6.0).toFloat()
            turn = Turn(angle, ticks) { t -> easeInOut(t, 5) }
            strafeTicks = ticks * RandomUtils.randomIntInRange(55, 75) / 100
        }

        override fun tick(player: EntityPlayer) {
            Movement.startJumping()
            player.rotationPitch = 0f
            turn?.advance(player)
            // Un pas de côté pendant le virage lui donne un vrai rayon
            when {
                strafeTicks > 0 -> { strafeTicks--; if (turnsRight) Movement.startRight() else Movement.startLeft() }
                else -> Movement.clearLeftRight()
            }
        }

        override fun stop() = turnTask.cancel()
    }

    private class CircleWalk : Walk {
        private val firstTurnRight = RandomUtils.randomBool()
        private val pitch = RandomUtils.randomDoubleInRange(-3.0, 6.0).toFloat()
        private var turn: Turn? = Turn(if (firstTurnRight) 45f else -45f, 2, ::easeSine)
        private var jumps = 0
        private var wasOnGround: Boolean? = null
        private var airTicks = 0
        private var lastAirTicks = 4

        override fun tick(player: EntityPlayer) {
            player.rotationPitch = pitch
            val tookOff = wasOnGround == true && !player.onGround
            val landed = wasOnGround != true && player.onGround

            if (tookOff) {
                airTicks = 0
                // Le premier saut se fait tout droit, les suivants tournent dans l'autre sens que le départ
                if (jumps >= 2) turn = Turn(if (firstTurnRight) -60f else 60f, (lastAirTicks / 2).coerceIn(1, 4), ::easeSine)
            }
            if (!player.onGround) airTicks++
            if (landed) {
                if (jumps > 0) lastAirTicks = airTicks
                Movement.singleJump(RandomUtils.randomIntInRange(80, 150))
                jumps++
            }
            turn?.advance(player)
            wasOnGround = player.onGround
        }
    }

    /** Rotation de [angle] degrés, étalée sur [ticks]. */
    private class Turn(private val angle: Float, private val ticks: Int, private val ease: (Float) -> Float) {
        private var elapsed = 0
        private var done = 0f

        fun advance(player: EntityPlayer) {
            if (elapsed >= ticks) return
            elapsed++
            val progress = ease(elapsed.toFloat() / ticks)
            player.rotationYaw += angle * (progress - done)
            done = progress
        }
    }

    private fun easeSine(t: Float): Float = ((1.0 - cos(PI * t)) / 2.0).toFloat()

    private fun easeInOut(t: Float, power: Int): Float {
        var half = 1f
        repeat(power) { half *= if (t < 0.5f) 2f * t else 2f - 2f * t }
        return if (t < 0.5f) half / 2f else 1f - half / 2f
    }

    private const val TURN_EVERY_MS = 8500L
}
