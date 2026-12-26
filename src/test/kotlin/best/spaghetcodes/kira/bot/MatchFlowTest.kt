package best.spaghetcodes.kira.bot

import best.spaghetcodes.kira.bot.MatchFlow.Change
import best.spaghetcodes.kira.bot.chat.ChatEvent
import best.spaghetcodes.kira.bot.chat.ChatParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MatchFlowTest {

    private var now = 0L
    private val flow = MatchFlow { now }

    private fun chat(line: String): Change? = ChatParser.parse(line)?.let(flow::onChat)

    private fun startDuel() {
        chat("Nixou has joined (1/2)!")
        chat("Rival has joined (2/2)!")
        chat("Opponent: Rival")
    }

    @Test
    fun `a duel goes from the waiting room to the summary`() {
        assertEquals(Phase.LOBBY, flow.phase)
        chat("Nixou has joined (1/2)!")
        assertEquals(Phase.WAITING, flow.phase)
        assertFalse(flow.isRoomFull)
        chat("Rival has joined (2/2)!")
        assertTrue(flow.isRoomFull)

        assertEquals(Change.Started("Rival"), chat("Opponent: Rival"))
        assertEquals(Phase.PLAYING, flow.phase)

        assertNull(chat("Classic Duel - 01:23"))
        assertEquals(Change.Ended(83_000), chat("Melee Accuracy - 45%"))
        assertEquals(Phase.WAITING, flow.phase)
        assertEquals("Classic Duel", flow.summaryTitle)
        assertFalse(flow.isRoomFull)
    }

    @Test
    fun `the French instruction starts the duel, then the name follows`() {
        chat("Rival a rejoint (2/2) !")

        assertEquals(Change.Started(null), chat("Éliminez vos adversaires !"))
        assertEquals(Change.OpponentNamed("Rival"), chat("Adversaire : Rival"))
        assertEquals(Phase.PLAYING, flow.phase)
    }

    @Test
    fun `the French instruction means nothing in a lobby`() {
        assertNull(chat("Éliminez vos adversaires !"))
        assertEquals(Phase.LOBBY, flow.phase)
    }

    @Test
    fun `a mode without melee line still ends`() {
        startDuel()
        chat("Bow Duel - 00:40")

        now += 1_999
        assertNull(flow.onTick())
        now += 1
        assertEquals(Change.Ended(40_000), flow.onTick())
        assertNull(flow.onTick())
    }

    @Test
    fun `a known winner ends the game even without any summary`() {
        startDuel()
        flow.onResult()

        now += 8_000
        assertEquals(Change.Ended(null), flow.onTick())
        assertEquals(Phase.WAITING, flow.phase)
    }

    @Test
    fun `melee written outside of a summary does not end the game`() {
        startDuel()

        assertNull(flow.onChat(ChatEvent.SummaryStats))
        assertEquals(Phase.PLAYING, flow.phase)
    }

    @Test
    fun `leaving the world aborts the duel`() {
        startDuel()

        assertEquals(Change.Aborted, flow.onWorldChange())
        assertEquals(Phase.LOBBY, flow.phase)
        assertNull(flow.onWorldChange())
    }

    @Test
    fun `an opponent who leaves before the start frees the room`() {
        chat("Rival has joined (2/2)!")
        chat("Rival has quit!")

        assertFalse(flow.isRoomFull)
        assertEquals(Phase.WAITING, flow.phase)
    }
}
