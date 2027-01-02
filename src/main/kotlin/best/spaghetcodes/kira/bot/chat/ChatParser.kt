package best.spaghetcodes.kira.bot.chat

import best.spaghetcodes.kira.bot.chat.ChatEvent.*

/**
 * Lit les messages d'Hypixel, en anglais et en français, sans dépendre de Minecraft.
 *
 * Les messages des joueurs sont reconnus d'abord : avant, il suffisait qu'un adversaire écrive
 * « WINNER! » ou « please reconnect to mc.hypixel.net » pour que le bot le croie.
 */
object ChatParser {

    private const val NAME = "[A-Za-z0-9_]{1,16}"
    private const val TAGS = "(?:\\[[^\\]]{1,40}\\]\\s*)*"

    // « [MVP+] Nom: texte », « Party > [VIP] Nom: texte », « From Nom: texte »…
    private val playerMessage = Regex(
        "^(?:[\\p{L}-]{1,12} > |(?:From|To|De|À) )?$TAGS($NAME)(?: ?\\[[^\\]]{1,20}\\])? ?: (.*)$"
    )
    private val opponentLine = Regex("^(?:Opponents?|Adversaires?) ?: ?$TAGS(.*)$", RegexOption.IGNORE_CASE)

    private val joined = Regex("^$TAGS($NAME) (?:has joined|a rejoint) \\((\\d{1,2})/(\\d{1,2})\\) ?!$")
    private val left = Regex("^$TAGS$NAME (?:has quit|a quitté) ?!$")

    // Seul le message français a été relevé sur le serveur
    private val kitSelected = Regex("^(?:Vous avez sélectionné le kit (.+?)|You (?:have )?selected the (.+?) kit) ?!$", RegexOption.IGNORE_CASE)

    private val summaryTitle = Regex("^(.*\\bduel\\b.*?) ?- (\\d{1,2}):(\\d{2})$", RegexOption.IGNORE_CASE)
    private val winnerFirst = Regex("^($NAME) (?:WINNER|GAGNANT) ?!? ($NAME)$")
    private val winnerLast = Regex("^($NAME) ($NAME) (?:WINNER|GAGNANT) ?!?$")
    private val killed = Regex("^($NAME) (?:was killed by|a été tué par) ($NAME)\\b.*$")

    private val titleWinner = Regex("^$TAGS($NAME) (?:won the duel|a (?:gagné|remporté) le duel) ?!$", RegexOption.IGNORE_CASE)

    private val tag = Regex("\\[[^\\]]{1,40}\\]\\s*")
    private val spaces = Regex("\\s+")

    private val queueRefused = listOf(
        "something went wrong trying",
        "please don't spam the command",
        "une erreur s'est produite en essayant de vous envoyer sur ce serveur",
        "veuillez ne pas spammer la commande"
    )

    private val messageRefused = listOf("the same message twice", "le même message deux fois")

    fun parse(raw: String): ChatEvent? {
        val visible = removeFormatting(raw)
        val line = visible.trim().replace(spaces, " ")
        if (line.isEmpty()) return null

        opponentLine.matchEntire(line)?.let { return MatchStarted(nameIn(it.groupValues[1])) }
        playerMessage.matchEntire(line)?.let { return PlayerMessage(it.groupValues[1], it.groupValues[2]) }

        return parseRoom(line) ?: parseMatch(line) ?: parseServer(line)
    }

    /** Vainqueur annoncé au milieu de l'écran : « Nixou won the duel! ». */
    fun winnerInTitle(raw: String): String? =
        titleWinner.matchEntire(removeFormatting(raw).trim().replace(spaces, " "))?.groupValues?.get(1)

    fun removeFormatting(text: String): String {
        if (text.indexOf(FORMAT_MARK) < 0) return text
        val plain = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            if (text[i] == FORMAT_MARK) i++ else plain.append(text[i])
            i++
        }
        return plain.toString()
    }

    private fun parseRoom(line: String): ChatEvent? {
        joined.matchEntire(line)?.let { match ->
            val (name, count, capacity) = match.destructured
            return Joined(name, count.toInt(), capacity.toInt())
        }
        kitSelected.matchEntire(line)?.let { match -> return KitSelected(match.groupValues.drop(1).first(String::isNotEmpty)) }
        return if (left.matches(line)) Left else null
    }

    private fun parseMatch(line: String): ChatEvent? {
        // En français, la consigne « Éliminez vos adversaires ! » arrive juste avant l'annonce du nom
        if (line.contains("adversaires")) return MatchStarted(null)
        if (line.contains("Melee")) return SummaryStats

        summaryTitle.matchEntire(line)?.let { match ->
            val (title, minutes, seconds) = match.destructured
            return SummaryOpened(title.trim(), (minutes.toLong() * 60 + seconds.toLong()) * 1000)
        }

        val names = line.replace(tag, "").trim()
        winnerFirst.matchEntire(names)?.let { return Outcome(it.groupValues[1], it.groupValues[2]) }
        winnerLast.matchEntire(names)?.let { return Outcome(it.groupValues[2], it.groupValues[1]) }
        killed.matchEntire(names)?.let { return Outcome(it.groupValues[2], it.groupValues[1]) }
        return null
    }

    private fun parseServer(line: String): ChatEvent? {
        val lower = line.lowercase()
        return when {
            queueRefused.any(lower::contains) -> QueueRefused
            messageRefused.any(lower::contains) -> MessageRefused
            lower.contains("are you sure? type /lobby again") -> LobbyNeedsConfirmation
            lower.contains("a disconnect occurred in your connection, so you were put") -> SentToLobby
            lower.contains("this proxy is restarting soon") ||
                lower.contains("please reconnect to mc.hypixel.net") -> ProxyRestart("mc.hypixel.net")
            lower.contains("ce proxy redémarre bientôt") ||
                lower.contains("veuillez vous reconnecter à mc.hypixel.net") -> ProxyRestart("eu.hypixel.net")
            else -> null
        }
    }

    private fun nameIn(text: String): String? =
        text.replace(tag, "").trim().takeWhile { it.isLetterOrDigit() || it == '_' }.takeIf { it.isNotEmpty() }

    private const val FORMAT_MARK = '§'
}
