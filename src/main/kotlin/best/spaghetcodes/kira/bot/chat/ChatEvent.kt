package best.spaghetcodes.kira.bot.chat

/** Ce qu'une ligne du chat apprend au bot. */
sealed class ChatEvent {

    /** « Rival a rejoint (2/2)! » */
    data class Joined(val name: String, val count: Int, val capacity: Int) : ChatEvent() {
        val isFull: Boolean get() = count >= capacity
    }

    /** « Rival a quitté ! » */
    object Left : ChatEvent()

    /** « Vous avez sélectionné le kit Blaze! » : le serveur a bien pris ce choix, en Blitz. */
    data class KitSelected(val name: String) : ChatEvent()

    /** Annonce de l'adversaire : le duel commence. */
    data class MatchStarted(val opponent: String?) : ChatEvent()

    /** Ligne de titre du récapitulatif : « Classic Duel - 01:23 ». */
    data class SummaryOpened(val title: String, val durationMs: Long) : ChatEvent()

    /** Ligne des précisions du récapitulatif : le duel est terminé. */
    object SummaryStats : ChatEvent()

    /** Le vainqueur est connu, par la ligne de mort ou par le récapitulatif. */
    data class Outcome(val winner: String, val loser: String) : ChatEvent()

    /** Hypixel n'a pas pu lancer la partie, ou trouve les commandes trop rapprochées. */
    object QueueRefused : ChatEvent()

    /** « Vous ne pouvez pas envoyer le même message deux fois! » */
    object MessageRefused : ChatEvent()

    /** « Are you sure? Type /lobby again… » */
    object LobbyNeedsConfirmation : ChatEvent()

    /** « A disconnect occurred in your connection, so you were put… » */
    object SentToLobby : ChatEvent()

    /** Le serveur redémarre et demande de se reconnecter à [address]. */
    data class ProxyRestart(val address: String) : ChatEvent()

    /** Message écrit par un joueur. */
    data class PlayerMessage(val author: String, val text: String) : ChatEvent()
}
