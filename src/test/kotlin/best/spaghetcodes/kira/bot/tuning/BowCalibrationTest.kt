package best.spaghetcodes.kira.bot.tuning

import best.spaghetcodes.kira.bot.player.ArrowFlight
import best.spaghetcodes.kira.utils.Background
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Random
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BowCalibrationTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "bow_aim.json") }
    private val random = Random(4)

    /**
     * Tire une flèche vers les Z croissants sur un adversaire qui se décale à [speed] blocs par tick. Elle
     * passe [drop] blocs plus bas que prévu et [late] ticks trop tard, plus un écart au hasard.
     */
    private fun BowCalibration.shoot(distance: Double, drop: Double = 0.0, late: Double = 0.0, speed: Double = 0.2, noise: Double = 0.3) {
        val shot = ArrowShot(distance, at(distance), speed, 0.0)
        val height = ArrowFlight.BODY_CENTER + shot.correction.height - drop + random.nextGaussian() * noise
        val side = (shot.correction.lead - late) * speed + random.nextGaussian() * noise
        val flight = ArrowFlight(0.0, 1.5, 0.0, 0.0, 0.1, 3.0)
        record(shot, flight, ArrowFlight.Pass(distance / 3, side, height, 0.0), abs(side) < 0.6)
    }

    @Test
    fun `without any arrow the computed aim is kept`() {
        val bow = BowCalibration(file)
        assertEquals(0.0, bow.at(20.0).height)
        assertEquals(0.0, bow.at(20.0).lead)
        assertNull(bow.hitRate)
    }

    @Test
    fun `arrows that pass too low raise the aim, and it stays there`() {
        val bow = BowCalibration(file)
        repeat(25) { bow.shoot(20.0, drop = 0.5) }
        assertEquals(0.5, bow.at(20.0).height, 0.15)
        repeat(200) { bow.shoot(20.0, drop = 0.5) }
        assertEquals(0.5, bow.at(20.0).height, 0.15)
        assertEquals(225, bow.arrows)
    }

    @Test
    fun `each distance has its own correction`() {
        val bow = BowCalibration(file)
        repeat(60) { i -> if (i % 2 == 0) bow.shoot(10.0) else bow.shoot(32.0, drop = 0.8) }
        assertEquals(0.0, bow.at(10.0).height, 0.2)
        assertEquals(0.8, bow.at(32.0).height, 0.2)
        assertTrue(bow.at(21.0).height in 0.15..0.7, "entre les deux : ${bow.at(21.0).height}")
    }

    @Test
    fun `one strange arrow barely changes anything`() {
        val bow = BowCalibration(file)
        bow.shoot(20.0, drop = 30.0)
        assertTrue(bow.at(20.0).height < 0.4, "${bow.at(20.0).height}")
        repeat(20) { bow.shoot(20.0) }
        assertEquals(0.0, bow.at(20.0).height, 0.15)
    }

    @Test
    fun `arrows that pass behind a moving opponent make it aim further ahead`() {
        val bow = BowCalibration(file)
        repeat(50) { i -> bow.shoot(20.0, late = 3.0, speed = if (i % 2 == 0) 0.2 else -0.2) }
        assertEquals(3.0, bow.at(20.0).lead, 0.7)

        // Un adversaire immobile n'apprend rien sur l'avance à prendre
        val still = BowCalibration(File(folder.root, "still.json"))
        repeat(50) { still.shoot(20.0, late = 3.0, speed = 0.0) }
        assertEquals(0.0, still.at(20.0).lead)
    }

    @Test
    fun `a change of server is followed`() {
        val bow = BowCalibration(file)
        repeat(80) { bow.shoot(20.0, drop = 0.6) }
        repeat(80) { bow.shoot(20.0, drop = -0.3) }
        assertEquals(-0.3, bow.at(20.0).height, 0.2)
    }

    @Test
    fun `corrections are read back after a restart`() {
        val bow = BowCalibration(file)
        repeat(90) { bow.shoot(12.0 + it % 20, drop = 0.4, late = 1.0) }
        bow.save()
        assertTrue(Background.flush())

        val restarted = BowCalibration(file)
        assertEquals(90, restarted.arrows)
        assertEquals(bow.hitRate, restarted.hitRate)
        for (distance in listOf(10.0, 20.0, 30.0)) {
            assertEquals(bow.at(distance).height, restarted.at(distance).height, 1e-9)
            assertEquals(bow.at(distance).lead, restarted.at(distance).lead, 1e-9)
        }
    }

    @Test
    fun `forgetting keeps a copy of the old corrections`() {
        val bow = BowCalibration(file)
        repeat(10) { bow.shoot(20.0, drop = 0.5) }
        bow.save()
        assertTrue(Background.flush())
        bow.reset()
        assertTrue(Background.flush())

        assertEquals(0, bow.arrows)
        assertEquals(0.0, bow.at(20.0).height)
        assertEquals(0, BowCalibration(file).arrows)
        assertEquals(1, folder.root.list().orEmpty().count { it.endsWith(".bak.json") })
    }

    @Test
    fun `measures of the first version are not reused`() {
        file.writeText("""{"arrows":12,"shots":[[20.0,-0.5,0.0,0.04,true]]}""")
        val bow = BowCalibration(file)
        assertEquals(0, bow.arrows)
        assertEquals(0.0, bow.at(20.0).height)
        assertTrue(file.exists())
    }

    @Test
    fun `a damaged file is put aside`() {
        file.writeText("""{"arrows":12,"flights":[[1.0,2.0]]}""")
        val bow = BowCalibration(file)
        assertEquals(0, bow.arrows)
        assertEquals(0.0, bow.at(20.0).height)
        assertFalse(file.exists())
        assertEquals(1, folder.root.list().orEmpty().count { "corrupt" in it })
    }
}
