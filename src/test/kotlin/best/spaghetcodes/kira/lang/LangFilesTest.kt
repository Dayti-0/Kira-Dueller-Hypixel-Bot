package best.spaghetcodes.kira.lang

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class LangFilesTest {

    private fun read(language: String): Map<String, String> =
        File("src/main/resources/assets/kira/lang/$language.lang").readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .associate { it.substringBefore('=') to it.substringAfter('=') }

    private val languages = listOf("en_US", "fr_FR").associateWith(::read)

    @Test
    fun `every language has the same texts`() {
        val (english, french) = languages.values.toList()

        assertEquals(emptySet(), english.keys - french.keys, "manquent en français")
        assertEquals(emptySet(), french.keys - english.keys, "manquent en anglais")
    }

    @Test
    fun `every text can be formatted by the game`() {
        // Minecraft passe chaque texte par String.format : un « % » seul affiche « Format error »
        val broken = languages.flatMap { (language, texts) ->
            texts.filterValues { runCatching { String.format(it, 1) }.isFailure }.keys.map { "$language:$it" }
        }

        assertEquals(emptyList(), broken)
    }
}
