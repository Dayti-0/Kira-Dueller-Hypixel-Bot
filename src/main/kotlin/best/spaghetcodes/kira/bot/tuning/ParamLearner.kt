package best.spaghetcodes.kira.bot.tuning

import java.util.Random
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Cherche la meilleure valeur d'un réglage, partie après partie.
 *
 * Quelques valeurs sont en concurrence : celle d'origine et d'autres réparties entre les bornes.
 * Avant chaque partie, chacune tire une note plausible d'après ce qu'elle a déjà donné, et la mieux
 * notée est jouée (échantillonnage de Thompson). Une valeur jamais essayée part de la note moyenne
 * du mode, moins une pénalité si elle est loin de la valeur d'origine : on ne s'éloigne des réglages
 * faits à la main que quand les résultats le justifient.
 */
internal class ParamLearner(val spec: ParamSpec) {

    class Option(val value: Double) {
        var games = 0.0
        var reward = 0.0
    }

    val options: List<Option> = candidates(spec).map(::Option)

    /** Choisit la valeur à jouer. [average] est la note moyenne des parties de ce mode. */
    fun pick(average: Double, random: Random): Option = options.maxByOrNull { option ->
        val prior = priorScore(option, average) * PRIOR_GAMES
        val good = prior + option.reward
        val bad = PRIOR_GAMES - prior + option.games - option.reward
        random.nextBeta(maxOf(good, MIN_SHAPE), maxOf(bad, MIN_SHAPE))
    }!!

    /** La valeur la plus prometteuse d'après les résultats obtenus jusqu'ici. */
    fun best(average: Double): Option = options.maxByOrNull { score(it, average) }!!

    fun score(option: Option, average: Double): Double =
        (priorScore(option, average) * PRIOR_GAMES + option.reward) / (PRIOR_GAMES + option.games)

    /** Probabilité, entre 0 et 1, que [option] soit vraiment meilleure que [other], et pas seulement chanceuse. */
    fun certainty(option: Option, other: Option, average: Double): Double {
        val gap = score(option, average) - score(other, average)
        val deviations = gap / sqrt(variance(option, average) + variance(other, average))
        // Bonne approximation de la loi normale, à un centième près
        return 1 / (1 + exp(-1.702 * deviations))
    }

    private fun variance(option: Option, average: Double): Double {
        val score = score(option, average)
        return score * (1 - score) / (PRIOR_GAMES + option.games + 1)
    }

    fun closestTo(value: Double): Option = options.minByOrNull { abs(it.value - value) }!!

    private fun priorScore(option: Option, average: Double): Double {
        val distance = abs(option.value - spec.default) / (spec.max - spec.min)
        return (average - DISTANCE_PENALTY * distance).coerceIn(0.05, 0.95)
    }

    private companion object {
        const val STEPS = 7

        /** Poids de l'avis de départ, en nombre de parties, face aux résultats. */
        const val PRIOR_GAMES = 60.0
        const val DISTANCE_PENALTY = 0.3
        const val MIN_SHAPE = 0.05

        fun candidates(spec: ParamSpec): List<Double> {
            val spread = (0 until STEPS).map { spec.fit(spec.min + (spec.max - spec.min) * (it + 0.5) / STEPS) }
            return (spread + spec.default).distinctBy { round6(it) }.sorted()
        }

        fun round6(value: Double) = Math.round(value * 1e6)
    }
}

/** Tirage selon une loi bêta : une note entre 0 et 1, d'autant plus précise que les paramètres sont grands. */
private fun Random.nextBeta(a: Double, b: Double): Double {
    val x = nextGamma(a)
    val y = nextGamma(b)
    return if (x + y > 0) x / (x + y) else 0.5
}

/** Méthode de Marsaglia et Tsang. */
private fun Random.nextGamma(shape: Double): Double {
    if (shape < 1.0) return nextGamma(shape + 1.0) * nextDouble().pow(1.0 / shape)
    val d = shape - 1.0 / 3.0
    val c = 1.0 / sqrt(9.0 * d)
    while (true) {
        val x = nextGaussian()
        val v = (1.0 + c * x).pow(3)
        if (v > 0 && ln(1.0 - nextDouble()) < 0.5 * x * x + d * (1.0 - v + ln(v))) return d * v
    }
}
