package best.spaghetcodes.kira.core

/**
 * Contenu d'un fichier de réglages au format TOML, limité à ce que Kira y range : des sections et des
 * valeurs simples (texte, nombre, vrai ou faux).
 *
 * Ce que Kira ne connaît pas (commentaires, réglages d'une autre version) garde sa place et son texte.
 */
class TomlFile private constructor(private val lines: MutableList<Line>, val isDamaged: Boolean) {

    private class Line(
        val text: String,
        val section: String,
        val key: String? = null,
        val value: Any? = null,
        val comment: String = ""
    )

    /** Un texte, un Long, un Double ou un booléen. Null si la clé n'existe pas. */
    operator fun get(section: String, key: String): Any? = lines.getOrNull(indexOf(section, key))?.value

    operator fun set(section: String, key: String, value: Any) {
        val index = indexOf(section, key)
        val comment = lines.getOrNull(index)?.comment.orEmpty()
        val line = Line("\t${keyText(key)} = ${valueText(value)}$comment", section, key, value, comment)
        if (index >= 0) {
            lines[index] = line
            return
        }
        val endOfSection = lines.indexOfLast { it.section == section && it.text.isNotBlank() }
        if (endOfSection >= 0) {
            lines.add(endOfSection + 1, line)
        } else {
            lines += listOf(Line("", section), Line("[$section]", section), line)
        }
    }

    override fun toString(): String = lines.joinToString("\n") { it.text }.trim('\n') + "\n"

    private fun indexOf(section: String, key: String): Int = lines.indexOfFirst { it.key == key && it.section == section }

    companion object {
        private val HEADER = Regex("""\s*\[([^\[\]]+)(]?)\s*(?:#.*)?""")
        private val ENTRY = Regex("""\s*("(?:[^"\\]|\\.)*"|[\w-]+)\s*=\s*("(?:[^"\\]|\\.)*"|'[^']*'|[^\s"'#]+)(\s*(?:#.*)?)""")
        private val BARE_KEY = Regex("[A-Za-z0-9_-]+")
        private val ESCAPE = Regex("""\\(u[0-9a-fA-F]{4}|U[0-9a-fA-F]{8}|.)""")

        /** Ajouté au début du fichier par certains éditeurs de texte. */
        private const val BYTE_ORDER_MARK = "\uFEFF"

        /** Lit tout ce qui est lisible. Une ligne qui ne l'est pas est oubliée et signalée par [isDamaged]. */
        fun parse(text: String): TomlFile {
            val lines = mutableListOf<Line>()
            var section = ""
            var isDamaged = false
            for (line in text.removePrefix(BYTE_ORDER_MARK).lines()) {
                val header = HEADER.matchEntire(line)?.groupValues
                val entry = ENTRY.matchEntire(line)?.groupValues
                val value = entry?.let { parseValue(it[2]) }
                when {
                    header != null -> {
                        section = header[1].trim()
                        val isClosed = header[2].isNotEmpty()
                        lines += Line(if (isClosed) line else "[$section]", section)
                        if (!isClosed) isDamaged = true
                    }
                    value != null -> lines += Line(line, section, parseKey(entry[1]), value, entry[3].trimEnd())
                    line.isBlank() || line.trimStart().startsWith("#") -> lines += Line(line, section)
                    else -> isDamaged = true
                }
            }
            return TomlFile(lines, isDamaged)
        }

        private fun parseKey(text: String): String = if (text.startsWith('"')) unescape(text) else text

        private fun parseValue(text: String): Any? = when {
            text == "true" -> true
            text == "false" -> false
            text.startsWith('"') -> unescape(text)
            text.startsWith('\'') -> text.drop(1).dropLast(1)
            else -> text.replace("_", "").let { it.toLongOrNull() ?: it.toDoubleOrNull()?.takeIf(Double::isFinite) }
        }

        private fun keyText(key: String): String = if (BARE_KEY.matches(key)) key else escape(key)

        private fun valueText(value: Any): String = if (value is String) escape(value) else value.toString()

        private fun escape(text: String): String = text.map { char ->
            when {
                char == '"' || char == '\\' -> "\\$char"
                char == '\n' -> "\\n"
                char == '\t' -> "\\t"
                char.isISOControl() -> "\\u%04X".format(char.code)
                else -> char.toString()
            }
        }.joinToString("", "\"", "\"")

        private fun unescape(quoted: String): String = ESCAPE.replace(quoted.drop(1).dropLast(1)) { match ->
            val code = match.groupValues[1]
            when {
                code.length > 1 -> String(Character.toChars(code.drop(1).toInt(16)))
                code == "n" -> "\n"
                code == "t" -> "\t"
                code == "r" -> "\r"
                code == "b" -> "\b"
                code == "f" -> "\u000C"
                else -> code
            }
        }
    }
}
