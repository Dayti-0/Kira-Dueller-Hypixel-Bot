package best.spaghetcodes.kira.core

import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.utils.Background
import gg.essential.vigilance.Vigilance
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Lit et écrit un vrai kira.toml, avec la même bibliothèque que dans le jeu. */
class ConfigTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "kira.toml") }

    /** Hors du jeu, Vigilance échoue en préparant ses propres menus, dont le mod ne se sert pas. */
    @BeforeTest
    fun prepareLibrary() {
        runCatching { Vigilance.initialize() }
    }

    private fun waitForFile() {
        for (i in 0 until 50) {
            if (file.length() > 200) break
            Thread.sleep(50)
        }
        Thread.sleep(200)
        println("=== kira.toml\n" + file.readText().replace("\t", "<TAB>") + "\n=== fin")
    }

    @Test
    fun `the settings of version 1 are kept`() {
        file.writeText(
            """
            [general]
            current_bot = 2
            tuner = false
            mode_rotation = true
            rotation_mode_1 = 4
            rotation_mode_2 = 0
            rotation_mode_3 = 7
            show_stats_overlay = false
            api_key = "ancienne clé"

            [combat]
            min_cps = 9
            max_cps = 12
            look_randomization = 0.65
            "hit_&_block" = true
            "hit_&_block_mode" = 2
            "h&b_block_duration_(ticks)" = 5

            [autogg]
            autogg_message = "bien joué"

            [auto_requeue]
            requeue_mode = "PAPER"
            """.trimIndent()
        )
        val config = Config(file)

        assertEquals(BotMode.OP, config.mode)
        assertFalse(config.enableTuner)
        assertTrue(config.enableModeRotation)
        assertEquals(listOf(BotMode.SUMO, BotMode.CLASSIC, BotMode.BLITZ), config.rotation)
        assertFalse(config.showStatsOverlay)
        assertEquals(9..12, config.clicksPerSecond)
        assertEquals(0.65f, config.lookRand)
        assertTrue(config.hitBlock)
        assertEquals(HitBlockMode.PREDICTION, config.blockMode)
        assertEquals(5, config.hitBlockDurationTicks)
        assertEquals("bien joué", config.ggMessage)
        assertEquals(RequeueMode.PAPER, config.requeue)
        // Les réglages qui n'existaient pas ont leur valeur d'origine
        assertEquals(1f, config.hudScale)
    }

    @Test
    fun `a first launch writes the original settings`() {
        val config = Config(file)
        assertEquals(DefaultSettings().rotation, config.rotation)
        config.save()
        assertTrue(Background.flush())
        waitForFile()
        assertTrue(file.length() > 0)
    }

    @Test
    fun `changes survive a restart`() {
        Config(file).apply {
            mode = BotMode.BOXING
            hudX = 0.25f
            ggMessage = "« bien joué » à \"tous\""
            rotation = listOf(BotMode.BOW, BotMode.SUMO)
            interfaceScale = -1
            save()
        }
        assertTrue(Background.flush())
        waitForFile()

        val config = Config(file)
        assertEquals(BotMode.BOXING, config.mode)
        assertEquals(0.25f, config.hudX)
        assertEquals("« bien joué » à \"tous\"", config.ggMessage)
        assertEquals(listOf(BotMode.BOW, BotMode.SUMO), config.rotation)
        assertEquals(-1, config.interfaceScale)
    }

    @Test
    fun `a damaged file does not stop the game`() {
        file.writeText("[general\ncurrent_bot = ???")
        assertEquals(DefaultSettings().minCPS, Config(file).minCPS)
    }
}
