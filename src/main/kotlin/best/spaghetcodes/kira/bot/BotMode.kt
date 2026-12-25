package best.spaghetcodes.kira.bot

/**
 * Les modes de duel que le bot sait jouer.
 *
 * L'ordre compte : la position de chaque mode est ce qui est enregistré dans kira.toml.
 *
 * @property displayName nom affiché, et catégorie dans les statistiques
 * @property queueCommand commande qui lance une recherche de partie
 * @property lobbyWalk façon de patienter dans la salle d'attente
 * @property hasSwordBlock vrai si le « Hit & Block » a un sens dans ce mode
 */
enum class BotMode(
    val displayName: String,
    val queueCommand: String,
    val lobbyWalk: LobbyWalk = LobbyWalk.FAST_FORWARD,
    val hasSwordBlock: Boolean = false
) {
    CLASSIC("Classic", "/play duels_classic_duel", hasSwordBlock = true),
    CLASSIC_V2("ClassicV2", "/play duels_classic_duel", hasSwordBlock = true),
    OP("OP", "/play duels_op_duel", hasSwordBlock = true),
    COMBO("Combo", "/play duels_combo_duel", hasSwordBlock = true),
    SUMO("Sumo", "/play duels_sumo_duel", lobbyWalk = LobbyWalk.SUMO),
    BOXING("Boxing", "/play duels_boxing_duel"),
    BOW("Bow", "/play duels_bow_duel"),
    BLITZ("Blitz", "/play duels_blitz_duel", hasSwordBlock = true);

    companion object {
        private val all = values()

        fun byIndex(index: Int): BotMode? = all.getOrNull(index)

        /** Retrouve un mode par son nom, sans tenir compte de la casse ni des tirets : « classic-v2 », « op »… */
        fun byName(name: String): BotMode? {
            val wanted = simplify(name)
            return all.firstOrNull { simplify(it.displayName) == wanted }
        }

        private fun simplify(name: String) = name.lowercase().filter(Char::isLetterOrDigit)
    }
}

enum class LobbyWalk { FAST_FORWARD, SUMO }
