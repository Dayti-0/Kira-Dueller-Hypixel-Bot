package best.spaghetcodes.kira.bot.bots

import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.bot.Match
import best.spaghetcodes.kira.bot.tuning.ParamValues
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PlaybookTest {

    private val modes = BotMode.values().toList()

    /** Note quels réglages ont été lus. */
    private class ReadLog(private val source: Map<String, Double>) : Map<String, Double> by source {
        val keysRead = HashSet<String>()

        override fun get(key: String): Double? {
            keysRead += key
            return source[key]
        }
    }

    @Test
    fun `every parameter starts within its bounds`() {
        val wrong = modes.flatMap { mode ->
            mode.playbook.params.specs
                .filterNot { it.default in it.min..it.max }
                .map { "${mode.displayName}.${it.key} : ${it.default}" }
        }

        assertEquals(emptyList(), wrong)
    }

    @Test
    fun `every strategy reads all the parameters it can learn`() {
        for (mode in modes) {
            val specs = mode.playbook.params.specs
            val log = ReadLog(specs.associate { it.key to it.default })

            mode.playbook.create(Match(mode, 0L), ParamValues(log))

            assertEquals(emptySet(), specs.map { it.key }.toSet() - log.keysRead, "sans effet en ${mode.displayName}")
        }
    }

    @Test
    fun `every strategy accepts the extreme values`() {
        for (mode in modes) {
            val specs = mode.playbook.params.specs
            for (extreme in listOf(specs.associate { it.key to it.min }, specs.associate { it.key to it.max })) {
                mode.playbook.create(Match(mode, 0L), ParamValues(extreme))
            }
        }
    }

    @Test
    fun `each mode has its own learning file`() {
        val files = modes.map { it.playbook.params.fileName }

        assertEquals(files.distinct(), files)
        assertTrue(files.all { it.endsWith("_tuner.json") }, "$files")
    }
}
