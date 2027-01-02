package best.spaghetcodes.kira.gui

import best.spaghetcodes.kira.bot.BlitzKit
import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.gui.hud.HudContent
import best.spaghetcodes.kira.gui.hud.HudEditor
import best.spaghetcodes.kira.gui.hud.HudPanel
import best.spaghetcodes.kira.gui.hud.Life
import best.spaghetcodes.kira.gui.hud.LifeBar
import best.spaghetcodes.kira.gui.hud.LifeMotion
import best.spaghetcodes.kira.gui.menu.FakeHost
import best.spaghetcodes.kira.gui.menu.MenuRobot
import best.spaghetcodes.kira.gui.render.Atlas
import best.spaghetcodes.kira.gui.render.Canvas
import best.spaghetcodes.kira.gui.render.DrawList
import best.spaghetcodes.kira.gui.render.SoftwareRenderer
import best.spaghetcodes.kira.gui.render.mix
import best.spaghetcodes.kira.gui.ui.Ui
import best.spaghetcodes.kira.stats.GameRecord
import best.spaghetcodes.kira.stats.Stats
import best.spaghetcodes.kira.stats.WinLoss
import best.spaghetcodes.kira.utils.tr
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.awt.image.BufferedImage
import java.io.File
import java.util.Random
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Dessine chaque page du menu dans build/previews, en double définition : de quoi juger l'interface
 * sans lancer le jeu, et illustrer le README.
 */
class PreviewTest {

    private companion object {
        const val SCALE = 2f
        const val WIDTH = 1960
        const val HEIGHT = 1240
        val OUTPUT = File("build/previews")
        val NAMES = listOf("Nova", "Pixel_42", "Orion", "Lynx", "Echo_", "Zephyr", "Kestrel")
    }

    @get:Rule
    val folder = TemporaryFolder()

    private val atlas = Atlas()

    private fun save(name: String, vararg lists: DrawList) {
        val image = BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB)
        fun background(y: Int) = mix(0xFF39465F.toInt(), 0xFF1B2130.toInt(), y.toFloat() / HEIGHT)
        for (y in 0 until HEIGHT) for (x in 0 until WIDTH) image.setRGB(x, y, background(y))
        for (list in lists) SoftwareRenderer(atlas).draw(list, image)
        OUTPUT.mkdirs()
        ImageIO.write(image, "png", File(OUTPUT, "$name.png"))
        val drawn = (0 until HEIGHT step 5).sumOf { y -> (0 until WIDTH step 5).count { x -> image.getRGB(x, y) != background(y) } }
        assertTrue(drawn > 1000, "$name est vide")
    }

    /** Une progression crédible sur 180 parties. */
    private fun playSomeGames() {
        val random = Random(12)
        val now = System.currentTimeMillis()
        for (i in 180 downTo 1) {
            val mode = BotMode.values()[if (random.nextInt(3) == 0) random.nextInt(7) else random.nextInt(3)]
            val won = random.nextInt(100) < 45 + (180 - i) / 9
            val opponent = NAMES[random.nextInt(NAMES.size)]
            Stats.record(GameRecord(now - i * 7 * 60_000L, mode.displayName, won, 25_000L + random.nextInt(140_000), opponent, byBot = i % 23 != 0))
        }
    }

    @Test
    fun `every page can be drawn`() {
        TestTexts.use("fr_FR")
        Stats.load(folder.newFolder())
        playSomeGames()
        val host = FakeHost(folder.root).apply {
            runningMs = 21_840_000
            settings.hitBlock = true
            settings.enableModeRotation = true
            settings.rotation = listOf(BotMode.CLASSIC, BotMode.OP, BotMode.BLITZ)
            settings.playedKits = listOf(BlitzKit.WARLOCK, BlitzKit.ROGUE, BlitzKit.KNIGHT)
            train(BotMode.CLASSIC, 420)
            shootArrows(128)
        }
        val menu = MenuRobot(host, WIDTH, HEIGHT, SCALE, atlas)
        for (page in menu.window.pages) {
            menu.open(page.id)
            menu.frame()
            save(page.id, menu.canvas.list)
        }
        host.settings.startMessages = listOf("go full tryhard don't hold back", "bonne chance", "que le meilleur gagne")
        host.settings.sendStartMessage = true
        menu.open("automation")
        menu.find(tr("kira.setting.ggDelay"))
        save("automation-messages", menu.canvas.list)
        menu.open("home")
        menu.find("Dompteur de creepers")
        save("home-kits", menu.canvas.list)
        host.settings.randomBlitzKit = true
        host.settings.randomKits = BlitzKit.values().toList() - BlitzKit.SHARK - BlitzKit.TROLL - BlitzKit.SCOUT
        menu.frame()
        save("home-kits-random", menu.canvas.list)
        host.settings.smartBlitzKit = true
        for ((i, kit) in BlitzKit.values().withIndex()) for (game in 0..3) {
            Stats.record(GameRecord(System.currentTimeMillis(), "Blitz", i % 9 != 4 && (i + game) % 3 != 0, kit = kit.displayName))
        }
        menu.frame()
        save("home-kits-smart", menu.canvas.list)
    }

    @Test
    fun `the panel in the game can be drawn, alone and in its editor`() {
        TestTexts.use("fr_FR")
        val settings = FakeHost(folder.root).settings.apply { hudScale = 1.5f }
        val scale = HudPanel.scale(WIDTH, HEIGHT, settings)
        val panel = Canvas(atlas)
        fun drawPanel() {
            panel.begin(WIDTH, HEIGHT, scale)
            val content = HudContent.of(true, BotMode.CLASSIC, WinLoss(12, 8), 3_912_000, 16, hasDetails = true, pingMs = 160)
            HudPanel.draw(panel, HudPanel.place(WIDTH / scale, HEIGHT / scale, settings), content)
        }
        drawPanel()
        save("hud", panel.list)

        val stopped = Canvas(atlas)
        stopped.begin(WIDTH, HEIGHT, scale)
        val content = HudContent.of(false, BotMode.CLASSIC, WinLoss(12, 23), 3_912_000, 0, hasDetails = true, stopReason = tr("kira.stop.losses"))
        HudPanel.draw(stopped, HudPanel.place(WIDTH / scale, HEIGHT / scale, settings, content.extraLines), content)
        save("hud-stopped", stopped.list)

        val blitz = Canvas(atlas)
        blitz.begin(WIDTH, HEIGHT, scale)
        val withKit = HudContent.of(true, BotMode.BLITZ, WinLoss(4, 0), 120_000, 0, hasDetails = true, pingMs = 193, kit = BlitzKit.FISHERMAN)
        HudPanel.draw(blitz, HudPanel.place(WIDTH / scale, HEIGHT / scale, settings, withKit.extraLines), withKit)
        save("hud-blitz", blitz.list)

        val ui = Ui(Canvas(atlas), MenuRobot.MemoryClipboard).apply { isAnimated = false }
        ui.begin(WIDTH, HEIGHT, SCALE, now = 1L)
        HudEditor(ui, settings) {}.draw(WIDTH, HEIGHT)
        ui.end()
        save("hud-editor", panel.list, ui.canvas.list)
    }

    /** Du haut vers le bas : pleine vie, un coup reçu, pomme en or, presque mort, poison, Wither, régénération. */
    @Test
    fun `the hearts of the cinematic camera can be drawn`() {
        fun after(seconds: Double, vararg lives: Life) = LifeMotion().apply {
            lives.dropLast(1).forEach { life -> repeat(60) { advance(life, 0.05) } }
            repeat((seconds / 0.01).toInt()) { advance(lives.last(), 0.01) }
        }
        val states = listOf(
            after(1.0, Life(20.0)),
            after(0.15, Life(17.0), Life(11.5)),
            after(1.0, Life(13.0), Life(16.0, gold = 4.0)),
            after(1.1, Life(9.0), Life(3.0)),
            after(1.0, Life(15.0, isPoisoned = true)),
            after(1.0, Life(12.0, isWithered = true)),
            after(0.12, Life(9.0, isRegenerating = true), Life(12.0, isRegenerating = true))
        )
        val rows = states.mapIndexed { i, motion ->
            // Chaque rangée croit être en bas d'un écran un peu plus haut que la précédente
            Canvas(atlas).also {
                it.begin(WIDTH, HEIGHT - (states.size - 1 - i) * 170, 3f)
                LifeBar.draw(it, motion)
            }.list
        }
        save("hearts", *rows.toTypedArray())
    }
}
