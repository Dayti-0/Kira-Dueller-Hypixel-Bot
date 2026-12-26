package best.spaghetcodes.kira.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TomlFileTest {

    @Test
    fun `reads every kind of value`() {
        val file = TomlFile.parse(
            """
            [general]
            text = "un \"mot\", un \\ et un \u00e9"
            literal = 'C:\jeux'
            number = -1_500
            decimal = 0.35
            exponent = 1.0E-4
            yes = true
            no = false
            """.trimIndent()
        )
        assertFalse(file.isDamaged)
        assertEquals("un \"mot\", un \\ et un é", file["general", "text"])
        assertEquals("C:\\jeux", file["general", "literal"])
        assertEquals(-1500L, file["general", "number"])
        assertEquals(0.35, file["general", "decimal"])
        assertEquals(0.0001, file["general", "exponent"])
        assertEquals(true, file["general", "yes"])
        assertEquals(false, file["general", "no"])
        assertNull(file["general", "missing"])
        assertNull(file["combat", "number"])
    }

    @Test
    fun `writes back what it does not know`() {
        val text = """
            # Mes réglages
            [general]
            	current_bot = 0 # Classic
            	api_key = "abc"

            [webhook]
            	discord_webhook_url = ""

        """.trimIndent()
        val file = TomlFile.parse(text)
        assertEquals(text, file.toString())

        file["general", "current_bot"] = 3
        file["general", "tuner"] = false
        assertEquals(
            """
            # Mes réglages
            [general]
            	current_bot = 3 # Classic
            	api_key = "abc"
            	tuner = false

            [webhook]
            	discord_webhook_url = ""

            """.trimIndent(), file.toString()
        )
    }

    @Test
    fun `creates the missing sections`() {
        val file = TomlFile.parse("")
        file["general", "current_bot"] = 2
        file["combat", "h&b_block_duration_(ticks)"] = 5
        file["combat", "look_randomization"] = 0.3f
        assertEquals(
            """
            [general]
            	current_bot = 2

            [combat]
            	"h&b_block_duration_(ticks)" = 5
            	look_randomization = 0.3

            """.trimIndent(), file.toString()
        )
        assertEquals(5L, TomlFile.parse(file.toString())["combat", "h&b_block_duration_(ticks)"])
    }

    @Test
    fun `any text survives a round trip`() {
        val texts = listOf("", " gg ", "« bien joué » à \"tous\"", "C:\\new\\table", "a\tb\nc", "# = [x]", "😀 §c", "\u0007")
        for (text in texts) {
            val file = TomlFile.parse("")
            file["autogg", "autogg_message"] = text
            val copy = TomlFile.parse(file.toString())
            assertFalse(copy.isDamaged, file.toString())
            assertEquals(text, copy["autogg", "autogg_message"])
        }
    }

    @Test
    fun `reads what is left of a damaged file`() {
        val cut = TomlFile.parse("[general]\n\tcurrent_bot = 4\n\trotation_modes = \"Classic,Cla")
        assertTrue(cut.isDamaged)
        assertEquals(4L, cut["general", "current_bot"])
        assertNull(cut["general", "rotation_modes"])
        assertEquals("[general]\n\tcurrent_bot = 4\n", cut.toString())

        val badHeader = TomlFile.parse("[general\ncurrent_bot = ???\ntuner = false")
        assertTrue(badHeader.isDamaged)
        assertNull(badHeader["general", "current_bot"])
        assertEquals(false, badHeader["general", "tuner"])
        assertFalse(TomlFile.parse(badHeader.toString()).isDamaged)

        assertTrue(TomlFile.parse("\u0000\u0000\u0000").isDamaged)
    }

    @Test
    fun `reads a file saved by a Windows text editor`() {
        val file = TomlFile.parse("\uFEFF[general]\r\ncurrent_bot = 6\r\nstart_message = \"gl\"\r\n")
        assertFalse(file.isDamaged)
        assertEquals(6L, file["general", "current_bot"])
        assertEquals("gl", file["general", "start_message"])
    }
}
