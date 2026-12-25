package best.spaghetcodes.kira.bot.control

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.bot.Match
import best.spaghetcodes.kira.bot.player.Movement
import best.spaghetcodes.kira.utils.Chat
import best.spaghetcodes.kira.utils.Clock
import best.spaghetcodes.kira.utils.RandomUtils
import best.spaghetcodes.kira.utils.Tasks

/**
 * Option « Anti-détection », désactivée par défaut et inchangée depuis la version 1.
 *
 * Réagit quand l'adversaire reste loin sans se battre, et répond quand il accuse le joueur.
 * Un objet par partie.
 */
class AntiDetection(private val match: Match) {

    private var stage = 0
    private var lastReplyAt = 0L

    fun onTick(distance: Float) {
        if (!Kira.settings.antiDetection) {
            stage = 0
            return
        }
        if (distance <= 7f || match.hasContact || match.bowSeen) return

        val idleMs = Clock.now() - match.startedAt
        when {
            stage == 0 && idleMs >= 15_000 -> {
                sneakABit()
                say("??")
                stage = 1
            }
            stage == 1 && idleMs >= 25_000 -> {
                say("what are you doing?")
                stage = 2
            }
            stage == 2 && idleMs >= 35_000 -> {
                say("You're wasting your time.")
                stage = 3
            }
        }
    }

    fun onPlayerMessage(author: String, text: String) {
        if (!Kira.settings.antiDetection || Kira.settings.disableChatMessages) return
        if (!author.equals(match.opponentName, ignoreCase = true)) return
        if (ACCUSATIONS.none { text.contains(it, ignoreCase = true) }) return
        if (lastReplyAt != 0L && Clock.now() - lastReplyAt < 6000) return
        lastReplyAt = Clock.now()
        say(REPLIES[RandomUtils.randomIntInRange(0, REPLIES.lastIndex)])
    }

    private fun say(message: String) = Chat.send("/ac $message")

    private fun sneakABit() {
        var delay = 0
        repeat(RandomUtils.randomIntInRange(2, 3)) {
            Tasks.match.after(delay, Movement::startSneaking)
            delay += RandomUtils.randomIntInRange(120, 240)
            Tasks.match.after(delay, Movement::stopSneaking)
            delay += RandomUtils.randomIntInRange(120, 260)
        }
    }

    private companion object {
        val ACCUSATIONS = listOf(
            "bot", "accuracy", "cheat", "hacker", "hack", "macro", "autoclick", "auto click", "aimbot", "reach"
        )
        val REPLIES = listOf(
            "wdym?", "bro relax", "lol I'm just clicking", "??", "what are you on about",
            "stop coping", "just play the game", "nah I'm legit", "lmao no", "dude chill"
        )
    }
}
