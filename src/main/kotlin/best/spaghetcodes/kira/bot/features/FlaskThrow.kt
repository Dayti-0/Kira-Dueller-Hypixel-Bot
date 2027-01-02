package best.spaghetcodes.kira.bot.features

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Comment jeter une potion sur l'adversaire sans la prendre soi-même.
 *
 * Elle éclate sur son corps, ou au sol, et agit jusqu'à quatre blocs de là : le bon lancer le touche de face, d'assez loin.
 * Ne dépend pas de Minecraft.
 */
object FlaskThrow {

    /**
     * [pitch] : hauteur du regard, en degrés. [ticks] : durée du vol. [onHim] et [onMe] : part de la potion que chacun
     * reçoit, de 0 à 1.
     */
    class Throw(val pitch: Float, val ticks: Int, val onHim: Double, val onMe: Double) {
        val worth: Double
            get() = onHim - onMe * SELF_COST - ticks * WAIT
    }

    /**
     * Le meilleur lancer.
     *
     * @param distance blocs entre les deux joueurs, vus par le bot
     * @param closing blocs que l'adversaire parcourt vers le bot à chaque tick, négatif s'il s'éloigne
     * @param backing blocs que le bot parcourt en reculant à chaque tick
     * @param delay ticks entre la décision et le départ de la potion, connexion comprise
     */
    fun best(distance: Double, closing: Double, backing: Double, delay: Double): Throw =
        PITCHES.map { fly(it.toFloat(), distance - closing * delay, closing, backing) }.maxByOrNull { it.worth }!!

    /** Part de ce lancer que recevrait le bot s'il courait vers l'adversaire, à [pace] blocs par tick, dès la potion partie. */
    fun onMeIfRushing(pitch: Float, distance: Double, closing: Double, pace: Double): Double = fly(pitch, distance, closing, -pace).onMe

    /**
     * Millisecondes entre le départ d'une potion et le moment où ses volutes se voient sur l'adversaire, ou jamais si elle l'a
     * manqué : elle vole [ticks], part avec le retard du serveur, et tombe plus longtemps vers un adversaire plus bas.
     */
    fun answerMs(ticks: Int, serverDelayMs: Long): Long = ticks * 50L + serverDelayMs + SHOW_MS

    private fun fly(pitch: Float, distance: Double, closing: Double, backing: Double): Throw {
        val ahead = cos(Math.toRadians(pitch.toDouble()))
        val up = -sin(Math.toRadians(pitch - RAISED))
        val length = hypot(ahead, up)
        val push = ahead / length * SPEED
        var vx = push
        var vy = up / length * SPEED
        var x = 0.0
        var y = HAND
        for (tick in 1..MAX_TICKS) {
            val him = distance - closing * tick
            val me = -backing * tick
            val isOnBody = abs(x + vx - him) <= REACH && y + vy <= BODY && y + vy >= -MARGIN
            if (isOnBody || y + vy <= 0) {
                val landing = if (isOnBody || vy == 0.0) x + vx else x + vx * (y / -vy).coerceIn(0.0, 1.0)
                return Throw(pitch, tick, if (isOnBody) 1.0 else share(him - landing), share(me - landing))
            }
            x += vx
            y += vy
            vx *= DRAG
            vy = vy * DRAG - GRAVITY
        }
        return Throw(pitch, MAX_TICKS, 0.0, 0.0)
    }

    private fun share(distance: Double): Double = (1 - abs(distance) / RANGE).coerceAtLeast(0.0)

    private val PITCHES = -50..40 step 3

    /** Le jeu lance les potions 20° plus haut que le regard. */
    private const val RAISED = 20.0
    private const val SPEED = 0.5
    private const val DRAG = 0.99
    private const val GRAVITY = 0.05
    private const val HAND = 1.52
    private const val RANGE = 4.0

    /** Une potion touche un corps à 30 cm près : ici un peu moins, par prudence. */
    private const val REACH = 0.5
    private const val MARGIN = 0.1
    private const val BODY = 2.0
    private const val MAX_TICKS = 24

    /** Le temps que le jeu montre les volutes, et un peu de marge sur le vol. */
    private const val SHOW_MS = 500L

    /** Prendre sa propre potion coûte plus que de la manquer, et un vol long laisse à l'adversaire le temps de tourner. */
    private const val SELF_COST = 1.3
    private const val WAIT = 0.015
}
