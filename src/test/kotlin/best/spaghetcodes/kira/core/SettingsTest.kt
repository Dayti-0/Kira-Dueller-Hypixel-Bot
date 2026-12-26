package best.spaghetcodes.kira.core

import best.spaghetcodes.kira.bot.BotMode
import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsTest {

    private val settings = DefaultSettings()

    @Test
    fun `an unknown saved mode falls back to Classic`() {
        settings.currentBot = 42
        assertEquals(BotMode.CLASSIC, settings.mode)
        settings.mode = BotMode.SUMO
        assertEquals(BotMode.SUMO, settings.mode)
    }

    @Test
    fun `the rotation keeps its order and drops what does not exist`() {
        settings.rotationModes = "Sumo, op,SkyWars,Sumo,,Classic"
        assertEquals(listOf(BotMode.SUMO, BotMode.OP, BotMode.CLASSIC), settings.rotation)

        settings.rotation = listOf(BotMode.BOW, BotMode.BOW, BotMode.BLITZ)
        assertEquals("Bow,Blitz", settings.rotationModes)
    }

    @Test
    fun `minimum and maximum can be swapped without any harm`() {
        settings.minCPS = 14
        settings.maxCPS = 10
        assertEquals(10..14, settings.clicksPerSecond)
        settings.minCPS = 0
        settings.maxCPS = 0
        assertEquals(1..1, settings.clicksPerSecond)
    }

    @Test
    fun `an unknown requeue mode means the command`() {
        assertEquals(RequeueMode.PAPER, RequeueMode.fromConfig("paper"))
        assertEquals(RequeueMode.FAST, RequeueMode.fromConfig("autre chose"))
        assertEquals(RequeueMode.FAST, RequeueMode.fromConfig(null))
    }
}
