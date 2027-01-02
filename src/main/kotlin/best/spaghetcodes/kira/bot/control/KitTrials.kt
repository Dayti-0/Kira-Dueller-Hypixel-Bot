package best.spaghetcodes.kira.bot.control

import best.spaghetcodes.kira.bot.BlitzKit
import best.spaghetcodes.kira.stats.GameRecord
import java.util.Random

/**
 * L'« aléatoire intelligent » du Blitz : essaie chaque kit une fois, puis tire au sort parmi ceux qui réussissent le mieux.
 *
 * Une défaite ne suffit pas à juger un kit : celui qui n'a fait que perdre a droit à [TRIALS] essais, glissés entre les
 * autres duels. S'il les perd tous, il est écarté. Rien n'est définitif, car les stratégies changent : de temps en temps,
 * un kit délaissé ou écarté est rejoué, et une victoire suffit à le ramener.
 *
 * Ces nombres viennent de sessions simulées, avec 42 kits aux chances de gagner très différentes.
 *
 * @param games les parties jouées avec un kit, de la plus ancienne à la plus récente, sessions passées comprises
 */
class KitTrials(games: List<GameRecord>, private val random: Random = Random()) {

    private val games = games.filter { it.byBot && it.kit != null }
    private val results = this.games.groupBy { it.kit }.mapValues { (_, games) -> games.takeLast(MEMORY).map { it.won } }
    private val lastPlayed = HashMap<String?, Int>().also { last -> this.games.forEachIndexed { i, game -> last[game.kit] = i } }

    /** Part de victoires tous kits confondus : l'avis de départ sur chacun. */
    private val average = (1.0 + this.games.count { it.won }) / (2 + this.games.size)

    fun isTried(kit: BlitzKit): Boolean = kit.displayName in results

    /** Vrai si le bot ne fait que perdre avec ce kit, depuis assez longtemps pour ne plus y croire. */
    fun isDropped(kit: BlitzKit): Boolean = resultsOf(kit).let { it.size >= TRIALS && it.none { won -> won } }

    /** [kits] dans l'ordre où les demander : si le premier manque dans le menu du serveur, le suivant fera l'affaire. */
    fun order(kits: List<BlitzKit>): List<BlitzKit> {
        val mixed = kits.shuffled(random)
        val (dropped, kept) = mixed.partition(::isDropped)
        val (tried, untried) = kept.partition(::isTried)
        val ranking = untried + tried.sortedByDescending(::chances) + dropped
        val first = untried.firstOrNull() ?: secondChance(tried) ?: comeback(mixed, dropped) ?: ranking.take(BEST).randomOrNull() ?: return ranking
        return listOf(first) + (ranking - first)
    }

    /** Un kit qui n'a fait que perdre, mais pas encore assez pour être écarté : celui qui en est le plus près, pour en finir. */
    private fun secondChance(tried: List<BlitzKit>): BlitzKit? {
        if (random.nextInt(SECOND_CHANCE_EVERY) != 0) return null
        return tried.filter { kit -> resultsOf(kit).none { it } }.minWithOrNull(compareByDescending<BlitzKit> { resultsOf(it).size }.thenBy(::lastPlayed))
    }

    /** Le kit délaissé depuis le plus longtemps, une fois sur deux parmi ceux qui sont écartés. */
    private fun comeback(kits: List<BlitzKit>, dropped: List<BlitzKit>): BlitzKit? {
        if (random.nextInt(COMEBACK_EVERY) != 0) return null
        return (if (dropped.isNotEmpty() && random.nextBoolean()) dropped else kits).minByOrNull(::lastPlayed)
    }

    private fun List<BlitzKit>.randomOrNull(): BlitzKit? = if (isEmpty()) null else get(random.nextInt(size))

    private fun chances(kit: BlitzKit): Double = resultsOf(kit).let { (average * OPINION_GAMES + it.count { won -> won }) / (OPINION_GAMES + it.size) }

    private fun resultsOf(kit: BlitzKit): List<Boolean> = results[kit.displayName].orEmpty()

    private fun lastPlayed(kit: BlitzKit): Int = lastPlayed[kit.displayName] ?: -1

    companion object {
        /** Défaites de suite, sans une seule victoire, pour écarter un kit. */
        const val TRIALS = 3

        /** Parmi combien des meilleurs kits le bot tire au sort. */
        private const val BEST = 3
        private const val SECOND_CHANCE_EVERY = 4
        private const val COMEBACK_EVERY = 20

        /** Parties qui comptent encore pour chaque kit : les plus vieilles ne disent plus rien de ses chances. */
        private const val MEMORY = 20

        /** Poids de l'avis de départ, en nombre de parties. */
        private const val OPINION_GAMES = 3.0
    }
}
