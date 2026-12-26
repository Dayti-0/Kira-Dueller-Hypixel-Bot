package best.spaghetcodes.kira.bot.control

import best.spaghetcodes.kira.bot.control.AutoStop.Reason
import best.spaghetcodes.kira.core.DefaultSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AutoStopTest {

    private var now = 5_000_000L
    private val settings = DefaultSettings()
    private val autoStop = AutoStop { now }.apply { onBotStarted() }

    @Test
    fun `nothing stops the bot by default`() {
        repeat(100) { assertNull(autoStop.onMatchEnded(false, settings)) }
        now += 1_000_000_000
        assertNull(autoStop.onWaiting(settings))
    }

    @Test
    fun `it stops after the chosen number of games, counted from the start of the bot`() {
        settings.disconnectAfterGames = 3
        autoStop.onMatchEnded(true, settings)
        autoStop.onBotStarted()

        assertNull(autoStop.onMatchEnded(true, settings))
        assertNull(autoStop.onMatchEnded(null, settings))
        assertEquals(Reason.GAMES, autoStop.onMatchEnded(false, settings))
    }

    @Test
    fun `it stops between two games once the time is over`() {
        settings.disconnectAfterMinutes = 30

        now += 30 * 60_000 - 1
        assertNull(autoStop.onWaiting(settings))
        now += 1
        assertEquals(Reason.MINUTES, autoStop.onWaiting(settings))
        assertEquals(Reason.MINUTES, autoStop.onMatchEnded(true, settings))
    }

    @Test
    fun `fifteen losses in a row mean that something is wrong`() {
        settings.antiBug = true
        repeat(14) { assertNull(autoStop.onMatchEnded(false, settings)) }
        assertNull(autoStop.onMatchEnded(true, settings))
        repeat(14) { assertNull(autoStop.onMatchEnded(false, settings)) }

        // Un résultat inconnu ne compte ni comme une défaite, ni comme une victoire
        assertNull(autoStop.onMatchEnded(null, settings))
        assertEquals(Reason.LOSING_STREAK, autoStop.onMatchEnded(false, settings))
    }
}
