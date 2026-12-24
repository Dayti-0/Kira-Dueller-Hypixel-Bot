package best.spaghetcodes.kira.stats

import best.spaghetcodes.kira.stats.StatsManager.StatsSnapshot
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StatsStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "stats.json") }

    @Test
    fun `stats are read back after a restart`() {
        val stats = mapOf("Global" to StatsSnapshot(3, 1), "Sumo" to StatsSnapshot(3, 1))
        StatsStore(file).save(stats)

        assertEquals(stats, StatsStore(file).load())
    }

    @Test
    fun `a missing or empty file starts from zero`() {
        assertEquals(emptyMap(), StatsStore(file).load())
        file.writeText("")
        assertEquals(emptyMap(), StatsStore(file).load())
    }

    @Test
    fun `a file from the previous version is still read`() {
        file.writeText("{\n  \"Global\": {\n    \"wins\": 12,\n    \"losses\": 4\n  }\n}")

        assertEquals(mapOf("Global" to StatsSnapshot(12, 4)), StatsStore(file).load())
    }

    @Test
    fun `an empty category is ignored`() {
        file.writeText("{\"Global\":{\"wins\":2,\"losses\":1},\"Sumo\":null}")

        assertEquals(mapOf("Global" to StatsSnapshot(2, 1)), StatsStore(file).load())
    }

    @Test
    fun `an unreadable file is kept before being replaced`() {
        file.writeText("{\"Global\":{\"wins\":120")

        assertEquals(emptyMap(), StatsStore(file).load())
        StatsStore(file).save(mapOf("Global" to StatsSnapshot(1, 0)))

        val backup = folder.root.listFiles()!!.single { it.name.startsWith("stats_corrupt_") }
        assertTrue("120" in backup.readText())
    }
}
