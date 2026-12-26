package best.spaghetcodes.kira.bot.player

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Compare le calcul direct de la visée à un vol simulé tick par tick, comme le fait Minecraft. */
class ProjectileTest {

    private class Flight(val height: Double, val ticks: Double)

    /** Hauteur et durée du vol quand le projectile passe à [distance] blocs. */
    private fun fly(speed: Double, drag: Double, gravity: Double, pitch: Float, distance: Double): Flight {
        val angle = Math.toRadians(-pitch.toDouble())
        var x = 0.0
        var y = 0.0
        var vx = speed * cos(angle)
        var vy = speed * sin(angle)
        for (tick in 0 until 400) {
            if (x + vx >= distance) {
                val part = (distance - x) / vx
                return Flight(y + vy * part, tick + part)
            }
            x += vx
            y += vy
            vx *= drag
            vy = vy * drag - gravity
        }
        error("n'arrive jamais")
    }

    private fun assertHits(projectile: Projectile, speed: Double, drag: Double, gravity: Double, distances: List<Double>) {
        for (distance in distances) for (height in listOf(-6.0, -1.0, 0.0, 3.0)) {
            val shot = assertNotNull(projectile.aimAt(distance, height), "$distance blocs, $height plus haut")
            val flight = fly(speed, drag, gravity, shot.pitch, distance)
            // Un joueur fait 1,8 bloc de haut
            assertTrue(abs(flight.height - height) < 0.35, "à $distance blocs : ${flight.height} au lieu de $height")
            assertEquals(flight.ticks, shot.ticks, 1.0, "durée du vol à $distance blocs")
        }
    }

    @Test
    fun `a full draw arrow hits where it is aimed`() =
        assertHits(Projectile.arrow(1000), 3.0, 0.99, 0.05, listOf(5.0, 15.0, 30.0, 45.0))

    @Test
    fun `a half drawn arrow flies slower but still hits`() =
        assertHits(Projectile.arrow(500), 3.0 * (0.25 + 1.0) / 3, 0.99, 0.05, listOf(5.0, 12.0))

    @Test
    fun `an ender pearl lands where it is thrown`() =
        assertHits(Projectile.ENDER_PEARL, 1.5, 0.99, 0.03, listOf(8.0, 20.0, 28.0))

    @Test
    fun `a fishing hook reaches the usual rod range`() =
        assertHits(Projectile.FISHING_HOOK, 1.5, 0.92, 0.0368, listOf(3.0, 5.0, 7.0))

    @Test
    fun `a target out of reach gives no aim at all`() {
        assertNull(Projectile.FISHING_HOOK.aimAt(25.0, 0.0))
        assertNotNull(Projectile.arrow(1000).aimAt(25.0, 0.0))
    }
}
