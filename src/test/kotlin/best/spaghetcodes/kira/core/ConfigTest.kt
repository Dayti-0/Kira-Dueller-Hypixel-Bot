package best.spaghetcodes.kira.core

import best.spaghetcodes.kira.bot.BlitzKit
import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.gui.hud.HudPanel
import best.spaghetcodes.kira.gui.settings.SettingsCatalog
import best.spaghetcodes.kira.utils.Background
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ConfigTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "kira.toml") }

    private fun load() = Config(file).also { assertTrue(Background.flush()) }

    /** Écrit comme le faisait la version 1. */
    private val oldFile = """

        [general]
        	throw_after_x_games = 0
        	rotation_mode_2 = 0
        	rotation_mode_1 = 4
        	api_key = "ancienne clé"
        	remote_monitoring = false
        	tuner = false
        	mode_rotation = true
        	rotation_mode_3 = 7
        	show_stats_overlay = false
        	current_bot = 4

        [autogg]
        	autogg_message = "bien joué"

        [auto_requeue]
        	requeue_mode = "PAPER"
        	auto_requeue_delay = 2500

        [combat]
        	"hit_&_block" = true
        	"hit_&_block_mode" = 2
        	"h&b_block_duration_(ticks)" = 5
        	look_randomization = 0.65
        	min_cps = 9
        	max_cps = 12


    """.trimIndent()

    @Test
    fun `the settings of version 1 are kept`() {
        file.writeText(oldFile)
        val config = load()

        assertEquals(BotMode.SUMO, config.mode)
        assertFalse(config.enableTuner)
        assertEquals(listOf(BotMode.CLASSIC, BotMode.SUMO, BotMode.BLITZ), config.playedModes)
        assertFalse(config.showStatsOverlay)
        assertEquals(9..12, config.clicksPerSecond)
        assertEquals(0.65f, config.lookRand)
        assertTrue(config.hitBlock)
        assertEquals(HitBlockMode.PREDICTION, config.blockMode)
        assertEquals("bien joué", config.ggMessage)
        assertEquals(RequeueMode.PAPER, config.requeue)
        // Les réglages qui n'existaient pas ont leur valeur d'origine
        assertEquals(1f, config.hudScale)

        // Revenir à la version 1 reste possible : rien n'a disparu du fichier
        val lines = file.readLines()
        assertTrue(lines.containsAll(oldFile.lines()), file.readText())
        assertEquals(listOf(file), folder.root.listFiles()?.toList())
    }

    @Test
    fun `the current mode is always one of those chosen`() {
        file.writeText("[general]\ncurrent_bot = 2\nmode_rotation = true\nrotation_modes = \"Sumo,Boxing\"\n")
        assertEquals(BotMode.SUMO, load().mode)

        // Rotation arrêtée : seul compte le mode choisi
        file.writeText("[general]\ncurrent_bot = 2\nmode_rotation = false\nrotation_modes = \"Sumo,Boxing\"\n")
        assertEquals(BotMode.OP, load().mode)
    }

    @Test
    fun `a first launch writes the original settings`() {
        assertEquals(DefaultSettings().rotation, load().rotation)
        val toml = TomlFile.parse(file.readText())
        assertFalse(toml.isDamaged)
        assertEquals(DefaultSettings().minCPS.toLong(), toml["combat", "min_cps"])
        assertEquals("Classic,ClassicV2,OP", toml["general", "rotation_modes"])
    }

    @Test
    fun `changes survive a restart`() {
        load().apply {
            mode = BotMode.BOXING
            hudX = 0.25f
            hudScale = 1.3f
            ggMessage = "« bien joué » à \"tous\""
            startMessages = listOf("go", "", "à \"toi\"")
            rotation = listOf(BotMode.BOW, BotMode.SUMO)
            playedKits = listOf(BlitzKit.SHADOW_KNIGHT, BlitzKit.ROGUE)
            randomBlitzKit = true
            smartBlitzKit = true
            randomKits = BlitzKit.values().toList() - BlitzKit.SCOUT - BlitzKit.RED_DRAGON
            interfaceScale = -1
            save()
        }
        assertTrue(Background.flush())

        val config = load()
        assertEquals(BotMode.BOXING, config.mode)
        assertEquals(0.25f, config.hudX)
        assertEquals(1.3f, config.hudScale, 0.001f)
        assertEquals("« bien joué » à \"tous\"", config.ggMessage)
        assertEquals(listOf("« bien joué » à \"tous\""), config.ggMessages)
        assertEquals("go", config.startMessage)
        assertEquals(listOf("go", "", "à \"toi\""), config.startMessages)
        assertEquals(listOf(BotMode.SUMO, BotMode.BOW), config.rotation)
        assertEquals(listOf(BlitzKit.ROGUE, BlitzKit.SHADOW_KNIGHT), config.playedKits)
        assertTrue(config.randomBlitzKit && config.smartBlitzKit)
        assertEquals(setOf(BlitzKit.SCOUT, BlitzKit.RED_DRAGON), BlitzKit.values().toSet() - config.randomKits)
        assertEquals(-1, config.interfaceScale)
    }

    @Test
    fun `the display keeps the size it had when 120 percent was not yet called 100`() {
        for ((saved, percent) in listOf(0.6f to 50, 1.1f to 92, 1.2f to 100, 1.5f to 125, 2f to 167)) {
            file.writeText("[display]\n\toverlay_scale = $saved\n")
            // Au premier lancement, puis au suivant
            repeat(2) {
                val config = load().also(SettingsCatalog::fit)
                assertEquals(percent, (config.hudScale * 100).roundToInt())
                assertEquals(saved, HudPanel.scale(854, 480, config), 0.001f)
            }
        }
    }

    @Test
    fun `a display whose size was never chosen takes the new one`() {
        file.writeText("[display]\n\toverlay_scale = 1.0\n")
        repeat(2) { assertEquals(1f, load().hudScale) }
        assertEquals(HudPanel.NORMAL_SCALE, HudPanel.scale(854, 480, load()))
    }

    @Test
    fun `a value of the wrong type is replaced`() {
        file.writeText("[combat]\nmin_cps = \"beaucoup\"\nmax_cps = 12.0\n")
        val config = load()
        assertEquals(DefaultSettings().minCPS, config.minCPS)
        assertEquals(12, config.maxCPS)
    }

    @Test
    fun `a damaged file is kept aside and what is readable is used`() {
        val text = "[general]\ncurrent_bot = 5\ntuner = fal"
        file.writeText(text)
        val config = load()
        assertEquals(BotMode.BOXING.ordinal, config.currentBot)
        assertTrue(config.enableTuner)

        assertFalse(TomlFile.parse(file.readText()).isDamaged)
        val copy = folder.root.listFiles()!!.single { it != file }
        assertTrue(copy.name.startsWith("kira_corrupt_"), copy.name)
        assertEquals(text, copy.readText())
    }
}
