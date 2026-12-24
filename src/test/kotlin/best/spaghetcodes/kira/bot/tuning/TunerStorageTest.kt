package best.spaghetcodes.kira.bot.tuning

import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TunerStorageTest {

    @get:Rule
    val folder = TemporaryFolder()

    private data class Sample(var version: Int = 3, var values: MutableList<Double> = mutableListOf())

    private fun read(json: String): Sample? = TunerStorage.parse<Sample>(json)

    @Test
    fun `a saved state is read back`() {
        val file = File(folder.root, "a.json")
        TunerStorage.save(file, Sample(3, mutableListOf(1.5, 2.0)))

        assertEquals(Sample(3, mutableListOf(1.5, 2.0)), TunerStorage.load(file, ::read))
    }

    @Test
    fun `a missing or empty file gives nothing and creates no backup`() {
        val empty = folder.newFile("vide.json")

        assertNull(TunerStorage.load(File(folder.root, "absent.json"), ::read))
        assertNull(TunerStorage.load(empty, ::read))
        assertEquals(listOf("vide.json"), folder.root.list()!!.toList())
    }

    @Test
    fun `the next reader is tried when the first one fails`() {
        val file = folder.newFile("ancien.json")
        file.writeText("[1.0,2.0]")

        val loaded = TunerStorage.load(file, ::read, { json ->
            TunerStorage.parse<List<Double>>(json)?.let { Sample(3, it.toMutableList()) }
        })

        assertEquals(mutableListOf(1.0, 2.0), loaded?.values)
        assertTrue(file.exists())
    }

    @Test
    fun `an unreadable file is kept aside instead of being lost`() {
        val file = folder.newFile("op_tuner.json")
        file.writeText("{\"version\":3,\"params\":{\"coupé")

        assertNull(TunerStorage.load(file, ::read))

        val backup = folder.root.listFiles()!!.single()
        assertTrue(backup.name.startsWith("op_tuner_corrupt_"))
        assertEquals("{\"version\":3,\"params\":{\"coupé", backup.readText())
    }

    @Test
    fun `a state that cannot be written leaves the previous file untouched`() {
        val file = File(folder.root, "a.json")
        TunerStorage.save(file, Sample(3, mutableListOf(1.5)))

        // Gson refuse NaN : l'ancienne écriture directe vidait le fichier avant d'échouer
        TunerStorage.save(file, Sample(3, mutableListOf(Double.NaN)))

        assertEquals(mutableListOf(1.5), TunerStorage.load(file, ::read)?.values)
    }
}
