package best.spaghetcodes.kira.gui.menu

import best.spaghetcodes.kira.bot.BlitzKit
import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.bot.control.KitTrials
import best.spaghetcodes.kira.gui.TestTexts
import best.spaghetcodes.kira.stats.GameRecord
import best.spaghetcodes.kira.stats.Stats
import best.spaghetcodes.kira.utils.Format
import best.spaghetcodes.kira.utils.tr
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.lwjgl.input.Keyboard
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class MenuTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val host by lazy { FakeHost(folder.root) }
    private val menu by lazy { MenuRobot(host) }
    private val settings get() = host.settings

    @BeforeTest
    fun prepare() {
        TestTexts.use("fr_FR")
        Stats.load(folder.root)
    }

    @Test
    fun `the bot starts and stops from the menu`() {
        menu.click("Démarrer")
        assertTrue(host.isRunning)
        menu.click("Arrêter")
        assertFalse(host.isRunning)
    }

    @Test
    fun `the home page says why the bot stopped by itself`() {
        assertTrue(tr("kira.phase.lobby") in menu.screen)
        host.stopReason = tr("kira.stop.losses")
        menu.frame()
        assertTrue(tr("kira.stop.losses") in menu.screen)
        assertFalse(tr("kira.phase.lobby") in menu.screen)
    }

    @Test
    fun `a click on a tile adds its mode, another one removes it`() {
        menu.click("Sumo")
        assertEquals(listOf(BotMode.CLASSIC, BotMode.SUMO), settings.playedModes)
        assertEquals(BotMode.CLASSIC, settings.mode)
        assertEquals(1, settings.saves)

        menu.click("OP")
        menu.click("Sumo")
        assertEquals(listOf(BotMode.CLASSIC, BotMode.OP), settings.playedModes)
    }

    @Test
    fun `the bot leaves a mode that is removed, and keeps at least one`() {
        menu.click("Sumo")
        menu.click("Classic")
        assertEquals(BotMode.SUMO, settings.mode)
        assertEquals(listOf(BotMode.SUMO), settings.playedModes)
        assertFalse(tr("kira.home.lastMode") in menu.screen)

        menu.click("Sumo")
        assertEquals(listOf(BotMode.SUMO), settings.playedModes)
        assertTrue(tr("kira.home.lastMode") in menu.screen)
    }

    @Test
    fun `several Blitz kits can be chosen, once Blitz is played`() {
        assertFalse(tr("kira.home.kits") in menu.screen)
        menu.click("Blitz")
        menu.find(tr("kira.home.kits.none"))

        menu.click("Chevalier")
        menu.click("Rogue")
        assertEquals(setOf(BlitzKit.ROGUE, BlitzKit.KNIGHT), settings.playedKits.toSet())
        menu.find(tr("kira.home.kits.some"))
        menu.click("Rogue")
        menu.click("Chevalier")
        assertEquals(emptyList(), settings.playedKits)
        assertEquals(5, settings.saves)
    }

    @Test
    fun `random kits and chosen kits each keep their own list`() {
        settings.choose(BotMode.BLITZ)
        menu.click("Chevalier")
        menu.click("Aléatoire")
        assertTrue(settings.randomBlitzKit)
        menu.find(tr("kira.home.kits.exclude"))
        menu.click("Rogue")
        menu.click("Requin")
        menu.find(tr("kira.home.kits.random.count", 40, 42))
        val excluded = setOf(BlitzKit.ROGUE, BlitzKit.SHARK)
        assertEquals(excluded, BlitzKit.values().toSet() - settings.randomKits)

        menu.click("Aléatoire")
        assertFalse(settings.randomBlitzKit)
        assertEquals(listOf(BlitzKit.KNIGHT), settings.playedKits)
        menu.click("Rogue")
        assertEquals(setOf(BlitzKit.ROGUE, BlitzKit.KNIGHT), settings.playedKits.toSet())

        menu.click("Aléatoire")
        assertEquals(excluded, BlitzKit.values().toSet() - settings.randomKits)
        assertEquals(setOf(BlitzKit.ROGUE, BlitzKit.KNIGHT), settings.playedKits.toSet())
        menu.click("Rogue")
        assertEquals(setOf(BlitzKit.SHARK), BlitzKit.values().toSet() - settings.randomKits)
        assertEquals(8, settings.saves)
    }

    @Test
    fun `smart random is another choice, with the same disabled kits, and shows what it dropped`() {
        // Assez pour effacer ce que les autres tests ont joué avec ce kit
        repeat(20) { Stats.record(GameRecord(System.currentTimeMillis(), "Blitz", false, kit = "Phoenix")) }
        settings.choose(BotMode.BLITZ)
        menu.click("Aléatoire")
        menu.click("Rogue")
        assertFalse(tr("kira.home.kits.dropped") in menu.screen)
        menu.click("Aléatoire intelligent")
        assertTrue(settings.randomBlitzKit && settings.smartBlitzKit)
        val trials = KitTrials(Stats.kitGames())
        val kits = BlitzKit.values().toList() - BlitzKit.ROGUE
        val tried = kits.count(trials::isTried)
        menu.find(if (tried < 41) tr("kira.home.kits.smart.tried", tried, 41) else tr("kira.home.kits.smart.dropped", kits.count(trials::isDropped)))
        menu.find(tr("kira.home.kits.dropped"))
        assertEquals(setOf(BlitzKit.ROGUE), BlitzKit.values().toSet() - settings.randomKits)

        menu.click("Aléatoire")
        assertTrue(settings.randomBlitzKit && !settings.smartBlitzKit)
        menu.click("Aléatoire intelligent")
        menu.click("Aléatoire intelligent")
        assertFalse(settings.randomBlitzKit)
    }

    @Test
    fun `the last random kit cannot be turned off`() {
        settings.choose(BotMode.BLITZ)
        settings.randomBlitzKit = true
        settings.randomKits = listOf(BlitzKit.ROGUE)
        menu.click("Rogue")
        assertEquals(listOf(BlitzKit.ROGUE), settings.randomKits)
        assertTrue(tr("kira.home.kits.last") in menu.screen)
    }

    @Test
    fun `clicks received during a freeze all count, each at its place`() {
        for (mode in listOf("OP", "Classic")) {
            val tile = menu.find(mode)
            for (isDown in listOf(true, false)) menu.ui.input.onButton(tile.centerX, tile.centerY, isDown)
        }
        menu.frame(2)
        assertEquals(listOf(BotMode.OP), settings.playedModes)
    }

    @Test
    fun `the home page tells how to play several modes, then leads to the rotation`() {
        assertTrue(tr("kira.home.severalModes") in menu.screen)
        menu.click("OP")
        assertFalse(tr("kira.home.severalModes") in menu.screen)
        settings.smartRotation = false
        menu.frame()
        menu.click(tr("kira.home.fixedRotation"))
        assertEquals("automation", menu.window.page.id)
    }

    @Test
    fun `the sidebar opens every page`() {
        for (page in menu.window.pages) {
            menu.click(page.title)
            assertEquals(page, menu.window.page)
        }
    }

    @Test
    fun `a click anywhere on its row flips a switch and saves it`() {
        menu.open("combat")
        val before = settings.kiraHit
        menu.click(tr("kira.setting.kiraHit"))
        assertNotEquals(before, settings.kiraHit)
        assertEquals(1, settings.saves)
    }

    @Test
    fun `a slider follows the mouse and saves once released`() {
        menu.open("combat")
        val row = menu.find(tr("kira.setting.lookSpeedHorizontal"))
        val y = row.y + 25f
        val left = menu.canvas.width - 24f - 24f - 30f - 270f

        menu.moveTo(left + 90f, y)
        menu.press()
        assertNotEquals(14, settings.lookSpeedHorizontal)
        menu.moveTo(left + 2000f, y)
        assertEquals(50, settings.lookSpeedHorizontal)
        menu.moveTo(-50f, y)
        assertEquals(1, settings.lookSpeedHorizontal)
        assertEquals(0, settings.saves)

        menu.release()
        assertEquals(1, settings.saves)
    }

    @Test
    fun `a value can be typed, but stays within its limits`() {
        menu.open("combat")

        fun type(shown: String, typed: String, end: Int = Keyboard.KEY_RETURN) {
            menu.click(shown)
            menu.type(typed)
            menu.key(end)
        }
        type("14°", "23")
        assertEquals(23, settings.lookSpeedHorizontal)
        type("23°", "900")
        assertEquals(50, settings.lookSpeedHorizontal)
        type("50°", "abc")
        assertEquals(50, settings.lookSpeedHorizontal)
        type("50°", "NaN")
        assertEquals(50, settings.lookSpeedHorizontal)
        type("50°", "8", end = Keyboard.KEY_ESCAPE)
        assertEquals(50, settings.lookSpeedHorizontal)
        type("0,3°", "0,75")
        assertEquals(0.75f, settings.lookRand)
    }

    @Test
    fun `a typed value is kept when the menu closes`() {
        menu.open("combat")
        menu.click("14°")
        menu.type("31")
        menu.window.onClose()
        assertEquals(31, settings.lookSpeedHorizontal)
        assertEquals(1, settings.saves)
    }

    @Test
    fun `a setting can go back to its original value`() {
        settings.sendAutoGG = false
        menu.open("automation")
        menu.find(tr("kira.setting.sendAutoGG.info"))
        val row = menu.find(tr("kira.setting.sendAutoGG"))
        val right = menu.canvas.width - 30f - 24f - 18f
        menu.click(right - 36f - 19f, row.centerY + 9f)
        assertTrue(settings.sendAutoGG)
    }

    @Test
    fun `settings without effect are hidden`() {
        settings.hitBlock = false
        menu.open("combat")
        val hidden = tr("kira.setting.hitBlockChance")
        assertFalse(menu.canvas.texts.any { it.text == hidden })

        menu.click(tr("kira.setting.hitBlock"))
        assertTrue(menu.canvas.texts.any { it.text == hidden })
    }

    @Test
    fun `a message is typed, copied and pasted`() {
        settings.sendAutoGG = true
        menu.open("automation")
        menu.click("gg")
        menu.key(Keyboard.KEY_A, isCtrlDown = true)
        menu.type("bien joué")
        menu.key(Keyboard.KEY_RETURN)
        assertEquals("bien joué", settings.ggMessage)

        menu.click("bien joué")
        menu.key(Keyboard.KEY_A, isCtrlDown = true)
        menu.key(Keyboard.KEY_X, isCtrlDown = true)
        assertEquals("", settings.ggMessage)
        repeat(2) { menu.key(Keyboard.KEY_V, isCtrlDown = true) }
        assertEquals("bien jouébien joué", settings.ggMessage)
    }

    @Test
    fun `several messages can be added, then removed`() {
        settings.sendAutoGG = true
        menu.open("automation")
        val add = tr("kira.messages.add")
        menu.click(add)
        menu.type("bien joué")
        assertEquals(listOf("gg", "bien joué"), settings.ggMessages)
        assertEquals("gg", settings.ggMessage)

        // Tant qu'une ligne est vide, le bouton y ramène
        repeat(2) { menu.click(add) }
        assertEquals(listOf("gg", "bien joué", ""), settings.ggMessages)
        menu.type("gf")
        assertEquals(listOf("gg", "bien joué", "gf"), settings.ggMessages)

        fun remove(message: String) = menu.find(message).let { menu.click(menu.canvas.width - 24f - 24f - 30f - 13f, it.centerY) }
        remove("gg")
        assertEquals(listOf("bien joué", "gf"), settings.ggMessages)
        remove("gf")
        assertEquals(listOf("bien joué"), settings.ggMessages)
        remove("bien joué")
        assertEquals(listOf("bien joué"), settings.ggMessages)
    }

    @Test
    fun `a list closes on a click beside it, which does nothing else`() {
        menu.open("stats")
        menu.click("Tous les modes")
        assertTrue(menu.ui.hasPopup)
        menu.click("Combat")
        assertFalse(menu.ui.hasPopup)
        assertEquals("stats", menu.window.page.id)
    }

    @Test
    fun `the statistics follow their filters`() {
        repeat(3) { Stats.record(GameRecord(System.currentTimeMillis(), "OP", true, 60_000, "Alpha", true)) }
        Stats.record(GameRecord(System.currentTimeMillis(), "Sumo", false, 30_000, "Bravo", true))
        Stats.record(GameRecord(System.currentTimeMillis(), "OP", true, 60_000, "Moi", false))
        menu.open("stats")
        assertEquals(Format.percent(0.75f), menu.valueOf("Taux de victoire"))

        menu.click("Tous les modes")
        menu.click("Sumo")
        assertEquals(Format.percent(0f), menu.valueOf("Taux de victoire"))
        menu.find(tr("kira.stats.against", "Bravo"))
        assertFalse(menu.canvas.texts.any { "Alpha" in it.text })

        menu.open("stats")
        val filter = menu.canvas.texts.first { it.text == "Sumo" }.area
        menu.click(filter.centerX, filter.centerY)
        menu.click("Mes parties")
        assertTrue(menu.canvas.texts.any { tr("kira.stats.against", "Moi") in it.text })
        assertFalse(menu.canvas.texts.any { "Bravo" in it.text })
    }

    @Test
    fun `the search finds pages and settings without accents`() {
        menu.key(Keyboard.KEY_F, isCtrlDown = true)
        menu.type("DELAI")
        assertTrue(menu.screen.any { "Délai" in it }, "${menu.screen}")
        assertFalse(menu.screen.contains(tr("kira.setting.lookSpeedHorizontal")))

        repeat(5) { menu.key(Keyboard.KEY_BACK) }
        menu.type("diagn")
        val found = menu.canvas.texts.last { it.text == "Diagnostic" }.area
        menu.click(found.centerX, found.centerY)
        assertEquals("diagnostic", menu.window.page.id)
        assertTrue(tr("kira.diagnostic.copy") in menu.screen)
    }

    @Test
    fun `Escape undoes one thing at a time`() {
        menu.open("stats")
        menu.click("Tous les modes")
        menu.key(Keyboard.KEY_ESCAPE)
        assertFalse(menu.ui.hasPopup)

        menu.key(Keyboard.KEY_F, isCtrlDown = true)
        menu.type("zzz")
        menu.key(Keyboard.KEY_ESCAPE)
        assertEquals(null, menu.ui.editor)
        assertTrue("zzz" in menu.screen)
        menu.key(Keyboard.KEY_ESCAPE)
        assertFalse("zzz" in menu.screen)

        assertFalse(host.isClosed)
        menu.key(Keyboard.KEY_ESCAPE)
        assertTrue(host.isClosed)
    }

    @Test
    fun `what was learned is only erased after a second click`() {
        host.train(BotMode.CLASSIC, 30)
        menu.open("learning")
        menu.click(tr("kira.learning.reset"))
        assertEquals(30, host.tuner(BotMode.CLASSIC).games)
        menu.click(tr("kira.learning.reset.confirm"))
        assertEquals(0, host.tuner(BotMode.CLASSIC).games)
        assertTrue(tr("kira.learning.reset.done") in menu.screen)
    }

    @Test
    fun `the bow aim shows its corrections and forgets them after a second click`() {
        menu.open("learning")
        assertEquals("–", menu.valueOf(tr("kira.learning.bow.at", 20)))
        assertFalse(tr("kira.learning.bow.reset") in menu.screen)

        host.shootArrows(80)
        menu.frame()
        assertEquals("80", menu.valueOf(tr("kira.learning.bow.arrows")))
        assertTrue(menu.valueOf(tr("kira.learning.bow.at", 20)).matches(Regex("\\+(1\\d|2\\d) cm")))

        menu.click(tr("kira.learning.bow.reset"))
        assertEquals(80, host.bowAim.arrows)
        menu.click(tr("kira.learning.reset.confirm"))
        assertEquals(0, host.bowAim.arrows)
        assertTrue(tr("kira.learning.reset.done") in menu.screen)
    }

    @Test
    fun `a forgotten confirmation expires`() {
        host.train(BotMode.CLASSIC, 30)
        menu.open("learning")
        menu.click(tr("kira.learning.reset"))
        menu.frame(5, ms = 1_000)
        assertFalse(tr("kira.learning.reset.confirm") in menu.screen)
        assertEquals(30, host.tuner(BotMode.CLASSIC).games)
    }

    @Test
    fun `the diagnostic copies its report and opens the folder`() {
        menu.open("diagnostic")
        menu.click(tr("kira.diagnostic.copy"))
        assertTrue(tr("kira.diagnostic.copied") in menu.screen)
        menu.click(tr("kira.diagnostic.folder"))
        assertEquals(listOf("report", "folder"), host.calls)
    }

    /** Le chiffre écrit sous [label] dans un encadré. */
    private fun MenuRobot.valueOf(label: String): String {
        val title = find(label)
        return canvas.texts.first { it.area.x == title.x && it.area.y > title.y }.text
    }
}
