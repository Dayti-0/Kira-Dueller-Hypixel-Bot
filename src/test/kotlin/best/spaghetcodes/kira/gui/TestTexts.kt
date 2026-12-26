package best.spaghetcodes.kira.gui

import best.spaghetcodes.kira.utils.Texts
import java.io.File

/** Les textes du mod, lus dans les fichiers de langue. Un texte absent ou mal formé fait échouer le test. */
object TestTexts {

    val LANGUAGES = listOf("fr_FR", "en_US")

    fun use(language: String) {
        val texts = read(language)
        Texts.source = { key, args -> String.format(texts[key] ?: throw AssertionError("$key manque dans $language"), *args) }
    }

    fun read(language: String): Map<String, String> =
        File("src/main/resources/assets/kira/lang/$language.lang").readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .associate { it.substringBefore('=') to it.substringAfter('=') }
}
