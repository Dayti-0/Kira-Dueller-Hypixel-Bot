package best.spaghetcodes.kira.bot.player

import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ArrowFlightTest {

    /** Une flèche qui part de l'origine vers les Z croissants, comme si elle venait d'être tirée. */
    private fun shoot(pitch: Double, speed: Double = 3.0): ArrowFlight {
        val angle = Math.toRadians(-pitch)
        return ArrowFlight(0.0, 0.0, 0.0, 0.0, speed * sin(angle), speed * cos(angle))
    }

    @Test
    fun `an arrow passes where the aim sends it`() {
        val arrow = Projectile.arrow(1000)
        for (distance in listOf(8.0, 20.0, 35.0)) for (height in listOf(-3.0, 0.0, 2.0)) {
            val shot = assertNotNull(arrow.aimAt(distance, height))
            val pass = assertNotNull(shoot(shot.pitch.toDouble()).passAt(0.0, 0.0, distance, 40))
            assertEquals(height, pass.height, 0.05, "hauteur à $distance blocs")
            assertEquals(shot.ticks, pass.ticks, 0.1, "durée du vol à $distance blocs")
            assertEquals(0.0, pass.side, 1e-9)
        }
    }

    @Test
    fun `the gap with a player on the side is measured across the shot`() {
        val pass = assertNotNull(shoot(0.0).passAt(1.5, -1.0, 12.0, 20))
        assertEquals(1.5, pass.side, 1e-9)
        assertEquals(-1.5, pass.dx, 1e-9)
        assertEquals(0.0, pass.dz, 1e-9)
        assertTrue(pass.height in 0.4..1.0, "${pass.height}")
    }

    @Test
    fun `a player who walks meets the arrow where they are when it arrives`() {
        val flight = shoot(0.0)
        var feet = 0.0
        var pass: ArrowFlight.Pass? = null
        while (pass == null) {
            feet += 0.2
            pass = flight.step(feet, 0.0, 15.0)
        }
        assertEquals(-feet, pass.dx, 1e-9)
        assertTrue(pass.ticks in 5.0..6.0, "${pass.ticks}")
    }

    /**
     * Ce que montre le jeu [ticks] ticks après l'apparition de cette flèche. [isMoved] : comme d'habitude, il a
     * reçu avec elle sa place un tick plus tard, et l'y a mise en lui laissant sa vitesse de départ.
     */
    private fun shown(ticks: Int, isMoved: Boolean, shooterX: Double?): ArrowFlight {
        var (y, z) = 1.5 to 0.0
        var (motionY, motionZ) = 0.4 to 2.9
        if (isMoved) {
            y += motionY
            z += motionZ
        }
        repeat(ticks) {
            y += motionY
            z += motionZ
            motionY = motionY * ArrowFlight.DRAG - ArrowFlight.GRAVITY
            motionZ *= ArrowFlight.DRAG
        }
        return ArrowFlight.of(0.0, y, z, 0.0, motionY, motionZ, ticks, shooterX, shooterX?.let { 0.3 })
    }

    @Test
    fun `the flight on the server is found back from what the game shows`() {
        val real = assertNotNull(ArrowFlight(0.0, 1.5, 0.0, 0.0, 0.4, 2.9).passAt(0.0, 0.0, 28.0, 40))
        for (ticks in listOf(1, 2, 6)) {
            for ((isMoved, shooterX) in listOf(true to 0.4, true to null, false to 0.4)) {
                val pass = assertNotNull(shown(ticks, isMoved, shooterX).passAt(0.0, 0.0, 28.0, 40))
                assertEquals(real.height, pass.height, 1e-9, "hauteur après $ticks ticks")
                val age = if (isMoved) ticks + 1 else ticks
                assertEquals(real.ticks - age, pass.ticks, 1e-9, "temps restant après $ticks ticks")
            }
        }
    }

    @Test
    fun `an arrow that is too far or going away never passes`() {
        assertNull(shoot(0.0).passAt(0.0, 0.0, 30.0, 5))
        val away = shoot(0.0)
        away.step(0.0, 0.0, 50.0)
        val pass = assertNotNull(away.passAt(0.0, 0.0, -10.0, 1), "déjà passée")
        assertEquals(0.0, pass.ticks)
    }
}
