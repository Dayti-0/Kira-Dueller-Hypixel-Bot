package best.spaghetcodes.kira.bot.control

import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.bot.Phase
import best.spaghetcodes.kira.core.DefaultSettings
import best.spaghetcodes.kira.core.RequeueMode
import best.spaghetcodes.kira.utils.TaskQueue
import kotlin.test.Test
import kotlin.test.assertEquals

class QueueControllerTest {

    private var now = 0L
    private val tasks = TaskQueue({ now }) { throw it }
    private val sent = ArrayList<String>()

    private val game = object : QueueController.Game {
        override var phase = Phase.LOBBY
        override var isRoomFull = false
        override var mode = BotMode.OP
        override val settings = DefaultSettings()
        var hasPaper = false

        override fun sendCommand(command: String) {
            sent += command
        }

        override fun usePaper(): Boolean {
            if (hasPaper) sent += "papier"
            return hasPaper
        }
    }

    private val queue = QueueController(tasks, { now }, game)

    private fun letPass(ms: Long) {
        val end = now + ms
        while (now < end) {
            now += 10
            tasks.runDue()
        }
    }

    @Test
    fun `several requests end in a single command`() {
        queue.request()
        queue.request()
        queue.request(100)

        letPass(2_000)
        assertEquals(listOf("/play duels_op_duel"), sent)
    }

    @Test
    fun `nothing is sent once the room is full or the duel started`() {
        queue.request()
        game.isRoomFull = true
        letPass(2_000)
        assertEquals(emptyList(), sent)

        game.isRoomFull = false
        queue.request()
        queue.onMatchStarted()
        letPass(2_000)
        assertEquals(emptyList(), sent)
    }

    @Test
    fun `the paper is used after a duel, or the command when it never comes`() {
        game.phase = Phase.WAITING
        game.settings.requeue = RequeueMode.PAPER
        game.hasPaper = true
        queue.request()
        letPass(3_000)
        assertEquals(listOf("papier"), sent)

        sent.clear()
        game.hasPaper = false
        queue.request()
        letPass(900)
        assertEquals(emptyList(), sent)
        letPass(3_000)
        assertEquals(listOf("/play duels_op_duel"), sent)
    }

    @Test
    fun `a new mode is always asked by command, since the paper would replay the old one`() {
        game.phase = Phase.WAITING
        game.settings.requeue = RequeueMode.PAPER
        game.hasPaper = true
        game.mode = BotMode.SUMO

        queue.requestNewMode(400)
        letPass(2_000)
        assertEquals(listOf("/play duels_sumo_duel"), sent)
    }

    @Test
    fun `a refusal is retried later, through the lobby after a change of mode`() {
        queue.onRefused()
        letPass(5_900)
        assertEquals(emptyList(), sent)
        letPass(3_000)
        assertEquals(listOf("/play duels_op_duel"), sent)

        sent.clear()
        queue.requestNewMode(0)
        letPass(1_000)
        queue.onRefused()
        assertEquals("/hub", sent.last())
        letPass(10_500)
        assertEquals(listOf("/play duels_op_duel", "/hub", "/play duels_op_duel"), sent)
    }

    @Test
    fun `the search starts again when nothing happens for the chosen time`() {
        game.settings.rqNoGame = 30
        queue.onWaiting()
        now += 30_000
        queue.onWaiting()
        letPass(1_000)
        assertEquals(emptyList(), sent)

        now += 1
        queue.onWaiting()
        letPass(1_000)
        assertEquals(listOf("/play duels_op_duel"), sent)
    }
}
