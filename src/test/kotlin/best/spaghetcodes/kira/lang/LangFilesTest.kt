package best.spaghetcodes.kira.lang

import best.spaghetcodes.kira.gui.TestTexts
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class LangFilesTest {

    private val languages = TestTexts.LANGUAGES.associateWith(TestTexts::read)

    /** Les clés écrites dans le code. Un morceau calculé, comme « ${'$'}{page.id} », peut valoir n'importe quoi. */
    private val usedKeys: List<Regex> = File("src/main/kotlin").walk().filter { it.extension == "kt" }
        .flatMap { file -> Regex("\"((?:kira|duck|category)\\.[^\"]+)\"").findAll(file.readText()).map { it.groupValues[1] } }
        .distinct()
        .filterNot { it.endsWith(".toml") }
        .map { key -> Regex(key.split(Regex("\\$\\{[^}]*}|\\$\\w+")).joinToString("[\\w.]+") { Regex.escape(it) }) }
        .toList()

    @Test
    fun `every language has the same texts`() {
        val (french, english) = languages.values.toList()

        assertEquals(emptySet(), english.keys - french.keys, "manquent en français")
        assertEquals(emptySet(), french.keys - english.keys, "manquent en anglais")
    }

    @Test
    fun `every text can be formatted by the game`() {
        // Minecraft passe chaque texte par String.format : un « % » seul affiche « Format error »
        val broken = languages.flatMap { (language, texts) ->
            texts.filterValues { runCatching { String.format(it, 1, 2, 3) }.isFailure }.keys.map { "$language:$it" }
        }

        assertEquals(emptyList(), broken)
    }

    @Test
    fun `both languages expect the same values`() {
        val (french, english) = languages.values.toList()
        fun values(text: String) = Regex("%(\\d\\$)?s").findAll(text).count()

        assertEquals(emptyList(), french.keys.filter { values(french.getValue(it)) != values(english.getValue(it)) })
    }

    @Test
    fun `every text of the code exists, and every text is used`() {
        val texts = languages.getValue("fr_FR").keys

        assertEquals(emptyList(), usedKeys.filter { used -> texts.none(used::matches) }.map { it.pattern }, "absents des fichiers")
        assertEquals(emptyList(), texts.filter { text -> usedKeys.none { it.matches(text) } }, "jamais utilisés")
    }

    @Test
    fun `messages for the chat avoid characters its font does not have`() {
        val inChat = languages.flatMap { (language, texts) -> texts.filterKeys { !it.startsWith("kira.") || it.startsWith("kira.msg.") }.map { "$language:${it.key}" to it.value } }

        assertEquals(emptyList(), inChat.filter { (_, text) -> '\u00A0' in text || '\u202F' in text }.map { it.first })
    }
}
