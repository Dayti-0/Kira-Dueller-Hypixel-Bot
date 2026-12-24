package best.spaghetcodes.kira.bot.tuning

import org.junit.AfterClass
import org.junit.BeforeClass
import org.junit.ClassRule
import org.junit.rules.TemporaryFolder
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Les sauvegardes faites par une version précédente du mod doivent garder ce qui a été appris.
 */
class OldSavesTest {

    companion object {
        @ClassRule
        @JvmField
        val home = TemporaryFolder()

        private var realHome: String? = null

        @BeforeClass
        @JvmStatic
        fun useTemporaryHome() {
            realHome = System.getProperty("user.home")
            System.setProperty("user.home", home.root.absolutePath)
        }

        @AfterClass
        @JvmStatic
        fun restoreHome() {
            realHome?.let { System.setProperty("user.home", it) }
        }
    }

    private fun write(fileName: String, json: String) {
        val file = TunerStorage.file(fileName)
        file.parentFile.mkdirs()
        file.writeText(json)
    }

    private fun assertKeeps(fileName: String, expected: String) {
        val saved = TunerStorage.file(fileName).readText()
        assertTrue(expected in saved, "$expected perdu dans $fileName")
    }

    private fun version2(key: String, value: Double) =
        """{"version":2,"params":{"$key":{"values":{"a":{"value":$value,"plays":77,"totalReward":55.5}},"lastValue":$value,"totalPlays":77}}}"""

    @Test
    fun `OP keeps a save without explorationFactor`() {
        write(
            "op_tuner.json",
            """{"version":3,"params":{"rodBanMeleeDist":{"values":[4.0,4.1],"lastValue":4.1,"lastArm":1,
               "bandit":{"totalPlays":120,"plays":[20,100],"rewards":[5.25,80.5],"minReward":0.0,"maxReward":1.0}}}}"""
        )

        OPTuner.pickParams()

        assertKeeps("op_tuner.json", "80.5")
        assertKeeps("op_tuner.json", "\"totalPlays\":120")
    }

    @Test
    fun `Classic keeps a version 2 save`() {
        write("classic_tuner.json", version2("strafeSwitchMs", 300.0))

        ClassicTuner.pickParams()

        assertKeeps("classic_tuner.json", "55.5")
    }

    @Test
    fun `Combo keeps a version 2 save`() {
        write("combo_tuner.json", version2("strafeSwitchMs", 300.0))

        ComboTuner.pickParams()

        assertKeeps("combo_tuner.json", "55.5")
    }

    @Test
    fun `Sumo keeps a version 2 save`() {
        write("sumo_tuner.json", version2("attackStartDist", 3.0))

        SumoTuner.pickParams()

        assertKeeps("sumo_tuner.json", "55.5")
    }
}
