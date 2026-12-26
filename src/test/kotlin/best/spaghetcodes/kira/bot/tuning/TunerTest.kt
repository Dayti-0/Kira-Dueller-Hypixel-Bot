package best.spaghetcodes.kira.bot.tuning

import best.spaghetcodes.kira.utils.Background
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TunerTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val space = paramSpace("op_tuner.json") {
        param("distance", 2, 4, 0.1, 3)
        param("cooldown", 300, 420, 20, 320)
        fixed("tirs", 2)
    }

    private val file by lazy { File(folder.root, "Tuner/op_tuner.json") }

    private fun tuner(seed: Long = 1) = Tuner(space, file, Random(seed))

    private fun flush() = assertTrue(Background.flush())

    @Test
    fun `a trial gives every parameter a value within its bounds`() {
        val tuner = tuner()

        repeat(200) {
            val values = tuner.newTrial().values
            assertTrue(values["distance"] in 2.0..4.0)
            assertTrue(values["cooldown"] in 300.0..420.0)
            assertEquals(2.0, values["tirs"])
        }
    }

    @Test
    fun `what was learnt is read back after a restart`() {
        val tuner = tuner()
        repeat(300) {
            val trial = tuner.newTrial()
            val isGood = trial.values["distance"] < 2.7
            trial.finish(isGood, if (isGood) 0.9 else 0.2)
        }
        flush()

        val restarted = tuner(seed = 2)

        assertEquals(300, restarted.games)
        assertEquals(tuner.wins, restarted.wins)
        assertEquals(tuner.changes().map { it.key to it.to }, restarted.changes().map { it.key to it.to })
    }

    @Test
    fun `changes lists only what does better than the original value`() {
        val tuner = tuner()
        assertEquals(emptyList(), tuner.changes().map { it.key })

        repeat(1500) {
            val trial = tuner.newTrial()
            val isGood = trial.values["distance"] < 2.7
            trial.finish(isGood, if (isGood) 0.9 else 0.2)
        }

        val change = tuner.changes().first()
        assertEquals("distance", change.key)
        assertEquals(3.0, change.from)
        assertTrue(change.to < 2.7 && change.certainty > 0.95, "${change.to}, certitude ${change.certainty}")
    }

    @Test
    fun `reset forgets everything but keeps the old file aside`() {
        val tuner = tuner()
        tuner.newTrial().finish(won = true, reward = 1.0)
        flush()

        tuner.reset()
        flush()

        assertEquals(0, tuner.games)
        assertEquals(0, tuner().games)
        assertEquals(1, file.parentFile.listFiles()!!.count { it.name.startsWith("op_tuner_") && it.name.endsWith(".bak.json") })
    }

    @Test
    fun `an unreadable file is kept aside instead of being lost`() {
        file.parentFile.mkdirs()
        file.writeText("{\"version\":5,\"params\":{\"coupé")

        assertEquals(0, tuner().games)

        val backup = file.parentFile.listFiles()!!.single()
        assertTrue(backup.name.startsWith("op_tuner_corrupt_"))
        assertEquals("{\"version\":5,\"params\":{\"coupé", backup.readText())
    }

    @Test
    fun `an empty file is a fresh start`() {
        file.parentFile.mkdirs()
        file.writeText("")

        assertEquals(0, tuner().games)
        assertEquals(listOf("op_tuner.json"), file.parentFile.list()!!.toList())
    }
}
