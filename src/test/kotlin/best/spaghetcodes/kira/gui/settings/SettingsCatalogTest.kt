package best.spaghetcodes.kira.gui.settings

import best.spaghetcodes.kira.core.DefaultSettings
import best.spaghetcodes.kira.core.RequeueMode
import best.spaghetcodes.kira.core.Settings
import best.spaghetcodes.kira.gui.TestTexts
import best.spaghetcodes.kira.utils.tr
import java.lang.reflect.Method
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SettingsCatalogTest {

    @BeforeTest
    @AfterTest
    fun useFrench() = TestTexts.use("fr_FR")

    /** Les valeurs enregistrées dans kira.toml. `mode`, `rotation`, `playedModes`, `playedKits`, `randomKits`, `startMessages`, `ggMessages` et `requeue` n'en sont qu'une autre lecture. */
    private val stored: List<String> = Settings::class.java.methods.map { it.name }
        .filter { it.startsWith("set") }.map { it.removePrefix("set").replaceFirstChar(Char::lowercase) }
        .filter { it !in setOf("mode", "rotation", "playedModes", "playedKits", "randomKits", "startMessages", "ggMessages", "requeue") }

    private fun method(prefix: String, property: String): Method =
        Settings::class.java.methods.first { it.name == prefix + property.replaceFirstChar(Char::uppercase) }

    private fun change(settings: Settings, property: String) {
        val setter = method("set", property)
        val current = (Settings::class.java.methods.first { it.name == "get" + setter.name.removePrefix("set") || it.name == "is" + setter.name.removePrefix("set") }).invoke(settings)
        val changed: Any = when {
            property == "requeueMode" -> RequeueMode.PAPER.name
            current is Boolean -> !current
            current is Int -> current + 1
            current is Float -> current + 0.1f
            else -> "$current !"
        }
        setter.invoke(settings, changed)
    }

    @Test
    fun `every stored setting is in the menu, once, and can be reset`() {
        // Les modes et les kits se choisissent sur la page d'accueil. Le dernier est un ancien réglage, encore lu dans kira.toml
        for (property in stored - setOf("currentBot", "enableModeRotation", "rotationModes", "blitzKits", "randomBlitzKit", "smartBlitzKit", "excludedBlitzKits", "disableChatMessages")) {
            val settings = DefaultSettings()
            assertTrue(SettingsCatalog.all.all { it.isDefault(settings) })

            change(settings, property)
            val changed = SettingsCatalog.all.filterNot { it.isDefault(settings) }
            assertEquals(1, changed.size, "$property : ${changed.map { it.id }}")

            changed.single().reset(settings)
            assertTrue(changed.single().isDefault(settings), property)
        }
    }

    @Test
    fun `every setting has a name, an explanation and a title in both languages`() {
        for (language in TestTexts.LANGUAGES) {
            TestTexts.use(language)
            for (section in SettingsCatalog.sections) tr("kira.section.${section.id}")
            for (setting in SettingsCatalog.all) {
                tr("kira.setting.${setting.id}")
                tr("kira.setting.${setting.id}.info")
                if (setting is Setting.Choice) setting.options.forEach { tr("kira.setting.${setting.id}.$it") }
            }
        }
    }

    @Test
    fun `the original values are within reach of their slider`() {
        val settings = DefaultSettings()
        for (setting in SettingsCatalog.all) {
            val (scale, values) = when (setting) {
                is Setting.Slider -> setting.scale to listOf(setting.value(settings))
                is Setting.Range -> setting.scale to listOf(setting.low.get(settings).toFloat(), setting.high.get(settings).toFloat())
                else -> continue
            }
            for (value in values) {
                assertEquals(value, scale.value(scale.position(value)), 0.001f, "${setting.id} n'a pas de cran pour $value")
            }
        }
    }

    @Test
    fun `a value out of its limits comes back to the nearest one`() {
        val settings = DefaultSettings()
        SettingsCatalog.fit(settings)
        assertTrue(SettingsCatalog.all.all { it.isDefault(settings) })

        settings.rqNoGame = 0
        settings.maxCPS = 400
        settings.hudScale = -1f
        settings.maxDistanceLook = 63
        SettingsCatalog.fit(settings)
        assertEquals(15, settings.rqNoGame)
        assertEquals(25, settings.maxCPS)
        assertEquals(0.5f, settings.hudScale)
        assertEquals(63, settings.maxDistanceLook)
    }

    @Test
    fun `identifiers are unique`() {
        val ids = SettingsCatalog.all.map { it.id }
        assertEquals(ids.distinct(), ids)
        val sections = SettingsCatalog.sections.map { it.id }
        assertEquals(sections.distinct(), sections)
    }

    @Test
    fun `a scale keeps typed values between two stops and never leaves its limits`() {
        val scale = ValueScale.of(0, 10, 100)
        assertEquals(0.25f, scale.position(5f))
        assertEquals(0.75f, scale.position(55f))
        assertEquals(0f, scale.position(-3f))
        assertEquals(1f, scale.position(400f))
        assertEquals(10f, scale.value(0.4f))
        assertEquals(100f, scale.value(2f))
        assertEquals(1.15f, ValueScale.steps(0f, 2f, 0.05f).value(23f / 40), 0.0001f)
    }

    @Test
    fun `a value is written with its unit`() {
        fun texts(language: String): List<String> {
            TestTexts.use(language)
            return listOf(
                ValueUnit.GAMES.format(1f), ValueUnit.GAMES.format(12f), ValueUnit.GAMES_OR_NEVER.format(0f),
                ValueUnit.MILLISECONDS.format(1250f), ValueUnit.SCALE.format(1.1f), ValueUnit.BLOCKS.format(4f),
                ValueUnit.CLICKS.format(15f, 19f), ValueUnit.HITS.format(2f, 2f)
            ).map { it.replace('\u00A0', ' ') }
        }
        assertEquals(
            listOf("1 partie", "12 parties", "Jamais", "1,25 s", "110 %", "4 blocs", "15 – 19", "2 coups"), texts("fr_FR")
        )
        assertEquals(
            listOf("1 game", "12 games", "Never", "1.25 s", "110%", "4 blocks", "15 – 19", "2 hits"), texts("en_US")
        )
    }

    @Test
    fun `settings without effect are hidden`() {
        val settings = DefaultSettings()
        val chance = SettingsCatalog.all.first { it.id == "hitBlockChance" }
        val hits = SettingsCatalog.all.first { it.id == "hitsBeforeBlock" }
        assertFalse(chance.isVisible(settings))
        settings.hitBlock = true
        assertTrue(chance.isVisible(settings) && !hits.isVisible(settings))
        settings.hitBlockMode = 1
        assertTrue(!chance.isVisible(settings) && hits.isVisible(settings))
        settings.hitBlockMode = 2
        assertTrue(!chance.isVisible(settings) && !hits.isVisible(settings))
    }
}
