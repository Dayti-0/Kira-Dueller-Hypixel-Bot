package best.spaghetcodes.kira.bot.chat

import best.spaghetcodes.kira.bot.chat.ChatEvent.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class ChatParserTest {

    private fun parse(line: String) = ChatParser.parse(line)

    @Test
    fun `someone joins the room`() {
        assertEquals(Joined("Rival_1", 2, 2), parse("§7Rival_1§r§e has joined (§r§b2§r§e/§r§b2§r§e)!"))
        assertEquals(Joined("Rival", 1, 2), parse("[MVP+] Rival a rejoint (1/2) !"))
        assertEquals(true, (parse("Rival has joined (2/2)!") as Joined).isFull)
    }

    @Test
    fun `someone leaves the room`() {
        assertEquals(Left, parse("Rival has quit!"))
        assertEquals(Left, parse("Rival a quitté !"))
    }

    @Test
    fun `the server tells which kit was taken`() {
        assertEquals(KitSelected("Blaze"), parse("§aVous avez sélectionné le kit §r§6Blaze§r§a!"))
        assertEquals(KitSelected("Maître de la Viande"), parse("Vous avez sélectionné le kit Maître de la Viande!"))
        assertEquals(KitSelected("Blaze"), parse("You have selected the Blaze kit!"))
        assertEquals(PlayerMessage("Rival", "Vous avez sélectionné le kit Blaze!"), parse("Rival: Vous avez sélectionné le kit Blaze!"))
    }

    @Test
    fun `the announcement of the opponent starts the duel`() {
        assertEquals(MatchStarted("Rival"), parse("                      Opponent: [MVP++] Rival"))
        assertEquals(MatchStarted("Rival"), parse("Adversaire : Rival"))
        assertEquals(MatchStarted(null), parse("Éliminez vos adversaires !"))
    }

    @Test
    fun `the summary gives the length of the game, then its end`() {
        assertEquals(SummaryOpened("Classic Duel", 83_000), parse("                 §lClassic Duel §r§7- §r§l01:23"))
        assertEquals(SummaryStats, parse("   Melee Accuracy - 45%"))
    }

    @Test
    fun `the winner is found whatever the order of the names`() {
        val expected = Outcome(winner = "Nixou", loser = "Rival")

        assertEquals(expected, parse("[VIP] Nixou WINNER!  Rival"))
        assertEquals(expected, parse("Rival  [MVP+] Nixou GAGNANT !"))
        assertEquals(expected, parse("Rival was killed by Nixou."))
        assertEquals(expected, parse("Rival a été tué par Nixou."))
        assertEquals("Nixou", ChatParser.winnerInTitle("§aNixou won the duel!"))
        assertNull(ChatParser.winnerInTitle("§aVICTORY!"))
    }

    @Test
    fun `server messages are recognised in both languages`() {
        assertEquals(QueueRefused, parse("Something went wrong trying to send you to that server!"))
        assertEquals(QueueRefused, parse("Veuillez ne pas spammer la commande !"))
        assertEquals(MessageRefused, parse("§cVous ne pouvez pas envoyer le même message deux fois!"))
        assertEquals(MessageRefused, parse("You cannot say the same message twice!"))
        assertEquals(LobbyNeedsConfirmation, parse("Are you sure? Type /lobby again if you really want to quit."))
        assertEquals(SentToLobby, parse("A disconnect occurred in your connection, so you were put into the Duels Lobby!"))
        assertEquals(ProxyRestart("mc.hypixel.net"), parse("[Important] This proxy is restarting soon!"))
        assertEquals(ProxyRestart("eu.hypixel.net"), parse("[Important] Ce proxy redémarre bientôt !"))
    }

    @Test
    fun `a player cannot imitate the server`() {
        val fakes = listOf(
            "[MVP+] Rival: Nixou WINNER! Rival",
            "Rival: Please reconnect to mc.hypixel.net",
            "Rival: Opponent: Someone",
            "Rival: Vous ne pouvez pas envoyer le même message deux fois!",
            "Party > [VIP] Rival: Something went wrong trying to send you",
            "From [MVP+] Rival: this proxy is restarting soon"
        )

        for (fake in fakes) assertIs<PlayerMessage>(parse(fake), fake)
        assertEquals(PlayerMessage("Rival", "are you a bot?"), parse("[MVP+] Rival [DIAMOND]: are you a bot?"))
    }

    @Test
    fun `other lines mean nothing`() {
        for (line in listOf("", "   ", "§e§lSTARTING IN 3", "▬▬▬▬▬▬▬▬▬▬▬▬", "Rival has disconnected")) {
            assertNull(parse(line), line)
        }
    }
}
