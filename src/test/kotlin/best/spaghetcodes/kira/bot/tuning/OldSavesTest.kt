package best.spaghetcodes.kira.bot.tuning

import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Ce qui a été appris avec la version 1 est repris, avec un poids limité. */
class OldSavesTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun read(json: String): Map<String, List<SavedResult>> {
        val file = File(folder.root, "op_tuner.json")
        file.writeText(json)
        return assertNotNull(TunerFile.read(file)).results
    }

    private fun assertResult(expected: Triple<Double, Double, Double>, actual: SavedResult) {
        assertEquals(expected.first, actual.value, 1e-9)
        assertEquals(expected.second, actual.games, 1e-9)
        assertEquals(expected.third, actual.reward, 1e-9)
    }

    @Test
    fun `a file with separate values and results`() {
        val results = read(
            """{"version":3,"params":{"rodBanMeleeDist":{"values":[4.0,4.1],"lastValue":4.1,"lastArm":1,
               "bandit":{"totalPlays":12,"plays":[2,10],"rewards":[1.5,8.0],"minReward":0.0,"maxReward":1.0}}}}"""
        ).getValue("rodBanMeleeDist")

        assertResult(Triple(4.0, 2.0, 1.5), results[0])
        assertResult(Triple(4.1, 10.0, 8.0), results[1])
    }

    @Test
    fun `a file with one entry per value`() {
        val results = read(
            """{"version":2,"params":{"strafeSwitchMs":{"values":{"a":{"value":300.0,"plays":8,"totalReward":5.0}},
               "lastValue":300.0,"totalPlays":8}}}"""
        ).getValue("strafeSwitchMs")

        assertResult(Triple(300.0, 8.0, 5.0), results.single())
    }

    @Test
    fun `a file with a list of entries`() {
        val results = read(
            """{"version":4,"params":{"jumpCooldownMs":{"values":[{"value":900.0,"plays":4,"totalReward":3.0},
               {"value":950.0,"plays":0,"totalReward":0.0}]}}}"""
        ).getValue("jumpCooldownMs")

        assertResult(Triple(900.0, 4.0, 3.0), results.single())
    }

    @Test
    fun `hundreds of old games weigh at most thirty`() {
        val results = read(
            """{"version":2,"params":{"x":{"values":{"a":{"value":1.0,"plays":150,"totalReward":90.0},
               "b":{"value":2.0,"plays":150,"totalReward":400.0}}}}}"""
        ).getValue("x")

        assertResult(Triple(1.0, 15.0, 9.0), results[0])
        // Une note impossible est ramenée à une victoire par partie
        assertResult(Triple(2.0, 15.0, 15.0), results[1])
    }

    @Test
    fun `the original file is copied before being replaced`() {
        val json = """{"version":2,"params":{}}"""
        read(json)

        val copy = folder.root.listFiles()!!.single { it.name.endsWith(".bak.json") }
        assertEquals(json, copy.readText())
        assertTrue(File(folder.root, "op_tuner.json").exists())
    }
}
