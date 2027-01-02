package best.spaghetcodes.kira.gui.menu

import best.spaghetcodes.kira.bot.BlitzKit
import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.core.KiraLog
import best.spaghetcodes.kira.gui.ReadableCanvas.Shown
import best.spaghetcodes.kira.gui.TestTexts
import best.spaghetcodes.kira.gui.render.Atlas
import best.spaghetcodes.kira.gui.render.ScreenScale
import best.spaghetcodes.kira.stats.GameRecord
import best.spaghetcodes.kira.stats.Stats
import best.spaghetcodes.kira.utils.Background
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** Regarde chaque page, dans les deux langues, sur le plus petit écran accepté et sur un grand. */
class MenuLayoutTest {

    @get:Rule
    val folder = TemporaryFolder()

    private class Screen(val width: Int, val height: Int, val preference: Int = 0) {
        val scale = ScreenScale.of(width, height, preference)
        override fun toString() = "$width×$height ($preference)"
    }

    private val screens = listOf(Screen(854, 480), Screen(1920, 1080))

    @BeforeTest
    fun prepare() {
        // Un autre test a pu laisser des fichiers à écrire, et son dossier n'existe plus : l'erreur doit arriver avant le nettoyage
        Background.flush()
        Stats.load(folder.root)
        // Les messages des autres tests sortent du journal, que la page « Diagnostic » affiche
        repeat(250) { KiraLog.debug("") }
        KiraLog.info("Kira prêt")
    }

    private fun playSomeGames() {
        val now = System.currentTimeMillis()
        for (i in 0 until 120) {
            val mode = BotMode.values()[i % 7]
            val time = now - (120 - i) * 40 * 60_000L
            Stats.record(GameRecord(time, mode.displayName, i % 3 != 0, 45_000L + i * 1000, FakeHost.OPPONENT, byBot = i % 11 != 0))
        }
        for (kit in BlitzKit.values()) {
            Stats.record(GameRecord(now - 60_000L, "Blitz", true, 45_000L, FakeHost.OPPONENT, kit = kit.displayName))
        }
    }

    /** Tous les réglages sont visibles, et aucun n'a sa valeur d'origine : le bouton « remettre » est là. */
    private fun changeEverything(host: FakeHost) = host.settings.run {
        hitBlock = true
        hitBlockMode = 2
        enableModeRotation = true
        rotation = BotMode.values().toList()
        smartRotation = false
        playedKits = BlitzKit.values().toList()
        sendStartMessage = true
        startMessages = listOf("go full tryhard don't hold back", "bonne chance", "")
        ggMessages = List(10) { "gg $it" }
        minCPS = 10
        clickStartCPS = 20
        clickAccelMs = 1000
        clickDecelMs = 100
        hitBlockChance = 100
        maxDistanceLook = 200
        disconnectAfterGames = 10_000
        disconnectAfterMinutes = 500
        modeRotationGames = 1000
        requeueDelayMs = 9_750
        lookRand = 1.95f
        hudScale = 2f
        interfaceScale = 1
    }

    /** Appelle [check] sur chaque écran visible en faisant défiler la page du haut jusqu'en bas. */
    private fun forEveryPage(change: (FakeHost) -> Unit = {}, check: (String, MenuRobot) -> Unit) {
        val atlases = screens.associateWith { Atlas() }
        for (language in TestTexts.LANGUAGES) {
            TestTexts.use(language)
            for (screen in screens) for (isBusy in listOf(false, true)) {
                val host = FakeHost(folder.newFolder())
                if (isBusy) {
                    changeEverything(host)
                    host.isRunning = true
                    host.train(BotMode.CLASSIC, 200)
                    host.shootArrows(1234)
                }
                change(host)
                val menu = MenuRobot(host, screen.width, screen.height, screen.scale, atlases.getValue(screen))
                for (page in menu.window.pages) {
                    menu.open(page.id)
                    check("$language, $screen, ${page.id}, ${if (isBusy) "tout" else "rien"}", menu)
                }
            }
        }
    }

    private fun assertLayout(change: (FakeHost) -> Unit = {}) = forEveryPage(change) { name, menu ->
        val texts = menu.canvas.texts
        val cut = texts.filter { it.isCut && FakeHost.OPPONENT !in it.text }.map { it.text }
        assertEquals(emptyList(), cut, "$name : textes coupés")

        val left = texts.minOf { it.area.x }
        val right = texts.maxOf { it.area.right }
        val margin = 12f
        assertFalse(left < margin || right > menu.canvas.width - margin, "$name : un texte sort de la fenêtre ($left à $right)")

        assertEquals(emptyList(), overlaps(texts), "$name : textes l'un sur l'autre")
    }

    private fun overlaps(texts: List<Shown>): List<String> {
        val shown = texts.filter { it.isVisible }
        return shown.flatMapIndexed { i, a ->
            shown.drop(i + 1).filter { b ->
                a.area.x < b.area.right && b.area.x < a.area.right && a.area.y < b.area.bottom && b.area.y < a.area.bottom
            }.map { b -> "« ${a.text} » et « ${b.text} »" }
        }
    }

    @Test
    fun `an empty menu fits every screen`() = assertLayout()

    @Test
    fun `a full menu fits every screen`() {
        playSomeGames()
        assertLayout()
    }

    @Test
    fun `random kits fit every screen`() = assertLayout {
        it.settings.choose(BotMode.BLITZ)
        it.settings.randomBlitzKit = true
        it.settings.randomKits = listOf(BlitzKit.ROGUE)
    }

    @Test
    fun `dropped kits fit every screen`() {
        val now = System.currentTimeMillis()
        for (kit in BlitzKit.values()) repeat(3) { Stats.record(GameRecord(now, "Blitz", false, 45_000L, FakeHost.OPPONENT, kit = kit.displayName)) }
        assertLayout {
            it.settings.choose(BotMode.BLITZ)
            it.settings.randomBlitzKit = true
            it.settings.smartBlitzKit = true
        }
    }

    @Test
    fun `the texture holds everything, even on a 4K screen`() {
        TestTexts.use("fr_FR")
        playSomeGames()
        for ((screen, size) in listOf(Screen(1920, 1080, 1) to 1024, Screen(3840, 2160, 0) to 2048, Screen(3840, 2160, 1) to 2048)) {
            val atlas = Atlas()
            val host = FakeHost(folder.newFolder())
            changeEverything(host)
            host.train(BotMode.CLASSIC, 200)
            val menu = MenuRobot(host, screen.width, screen.height, screen.scale, atlas)
            repeat(2) {
                for (page in menu.window.pages) {
                    menu.open(page.id)
                    assertFalse(atlas.isFull, "$screen, ${page.id}")
                }
            }
            assertEquals(size, atlas.size, "$screen")
        }
    }
}
