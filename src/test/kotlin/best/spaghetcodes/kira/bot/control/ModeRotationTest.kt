package best.spaghetcodes.kira.bot.control

import best.spaghetcodes.kira.bot.BotMode.*
import best.spaghetcodes.kira.bot.control.ModeRotation.Reason
import best.spaghetcodes.kira.bot.control.ModeRotation.Switch
import best.spaghetcodes.kira.core.DefaultSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ModeRotationTest {

    private var now = 0L
    private val rotation = ModeRotation { now }
    private val settings = DefaultSettings().apply {
        enableModeRotation = true
        modeRotationGames = 2
        this.rotation = listOf(SUMO, OP, BOXING)
        mode = OP
    }

    @Test
    fun `the mode changes after the chosen number of games, in a loop`() {
        assertNull(rotation.onMatchEnded(settings))
        assertEquals(Switch(BOXING, Reason.GAMES_PLAYED), rotation.onMatchEnded(settings))

        settings.mode = BOXING
        assertNull(rotation.onMatchEnded(settings))
        assertEquals(Switch(SUMO, Reason.GAMES_PLAYED), rotation.onMatchEnded(settings))
    }

    @Test
    fun `starting the bot outside of the sequence goes to its beginning`() {
        assertNull(rotation.onBotStarted(settings))
        settings.mode = BOW
        assertEquals(SUMO, rotation.onBotStarted(settings))
    }

    @Test
    fun `two minutes without opponent move on to the next mode`() {
        assertNull(rotation.onWaiting(settings))
        now += 119_999
        assertNull(rotation.onWaiting(settings))
        now += 1
        assertEquals(Switch(BOXING, Reason.NO_OPPONENT), rotation.onWaiting(settings))

        // Le compte à rebours repart pour le mode suivant, et après chaque duel
        now += 100_000
        assertNull(rotation.onWaiting(settings))
        rotation.onMatchStarted()
        now += 100_000
        assertNull(rotation.onWaiting(settings))
    }

    @Test
    fun `nothing changes when the rotation is off, empty or has a single mode`() {
        settings.modeRotationGames = 1
        settings.rotation = listOf(OP)
        assertNull(rotation.onMatchEnded(settings))
        settings.rotation = emptyList()
        assertNull(rotation.onMatchEnded(settings))
        settings.rotation = listOf(OP, SUMO)
        settings.enableModeRotation = false
        assertNull(rotation.onMatchEnded(settings))
        assertNull(rotation.onBotStarted(settings))
    }
}
