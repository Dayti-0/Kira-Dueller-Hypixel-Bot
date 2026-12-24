package best.spaghetcodes.kira.utils

import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SafeFilesTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `write creates missing folders and leaves no temporary file`() {
        val file = File(folder.root, "Kira/Tuner/op.json")

        SafeFiles.write(file, "élan")

        assertEquals("élan", file.readText())
        assertEquals(listOf("op.json"), file.parentFile.list()!!.toList())
    }

    @Test
    fun `write replaces the previous content`() {
        val file = folder.newFile("stats.json")
        file.writeText("un ancien contenu plus long")

        SafeFiles.write(file, "neuf")

        assertEquals("neuf", file.readText())
    }

    @Test
    fun `setAside keeps the unreadable content under another name`() {
        val file = folder.newFile("stats.json")
        file.writeText("{cassé")

        val backup = assertNotNull(SafeFiles.setAside(file))

        assertFalse(file.exists())
        assertEquals("{cassé", backup.readText())
        assertTrue(backup.name.startsWith("stats_corrupt_") && backup.name.endsWith(".bak.json"))
    }

    @Test
    fun `setAside on a missing file does not fail`() {
        assertNull(SafeFiles.setAside(File(folder.root, "absent.json")))
    }
}
