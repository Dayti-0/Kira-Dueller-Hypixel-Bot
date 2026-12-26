package best.spaghetcodes.kira.bot.player

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.min

/**
 * Trajectoire d'un projectile, telle que Minecraft la calcule : à chaque tick il avance, ralentit un
 * peu, puis tombe un peu plus vite.
 *
 * @param speed vitesse de départ, en blocs par tick
 * @param drag part de la vitesse gardée d'un tick au suivant
 * @param gravity vitesse de chute gagnée à chaque tick
 */
class Projectile private constructor(
    private val speed: Double, private val drag: Double, private val gravity: Double, val isArrow: Boolean = false
) {

    /** Comment lancer : [pitch] en degrés, négatif vers le haut, et durée du vol en [ticks]. */
    class Shot(val pitch: Float, val ticks: Double)

    /** Lancer qui passe par un point à [distance] blocs et [height] blocs plus haut, ou null s'il est hors de portée. */
    fun aimAt(distance: Double, height: Double): Shot? {
        var angle = atan2(height, distance)
        var ticks = 0.0
        repeat(ITERATIONS) {
            val travelled = distance / (speed * cos(angle))
            val speedLeft = 1 - travelled * (1 - drag)
            if (speedLeft <= 0) return null
            ticks = ln(speedLeft) / ln(drag)
            val fall = gravity * (ticks - travelled) / (1 - drag)
            angle = atan2(height + fall, distance)
        }
        return Shot(-Math.toDegrees(angle).toFloat(), ticks)
    }

    companion object {
        /** L'angle converge vite : au-delà, l'erreur est de l'ordre du centième de degré. */
        private const val ITERATIONS = 4

        val FISHING_HOOK = Projectile(speed = 1.5, drag = 0.92, gravity = 0.0368)
        val ENDER_PEARL = Projectile(speed = 1.5, drag = 0.99, gravity = 0.03)

        /** Flèche tirée après avoir bandé l'arc pendant [drawMs] : la pleine charge demande une seconde. */
        fun arrow(drawMs: Int): Projectile {
            val charge = min(1.0, drawMs / 1000.0)
            val speed = 3.0 * (charge * charge + charge * 2) / 3
            return Projectile(speed, ArrowFlight.DRAG, ArrowFlight.GRAVITY, isArrow = true)
        }
    }
}
