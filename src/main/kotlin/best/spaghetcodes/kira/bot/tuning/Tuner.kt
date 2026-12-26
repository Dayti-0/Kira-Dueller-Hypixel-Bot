package best.spaghetcodes.kira.bot.tuning

import best.spaghetcodes.kira.utils.Background
import best.spaghetcodes.kira.utils.SafeFiles
import java.io.File
import java.util.Random

/**
 * L'apprentissage d'un mode : choisit les réglages de chaque partie et retient ce qu'ils ont donné.
 *
 * Tout se passe sur le thread du jeu, sauf l'écriture du fichier.
 */
class Tuner(private val space: ParamSpace, private val file: File, private val random: Random = Random()) {

    /** Les réglages d'une partie. [finish] est à appeler une fois le résultat connu. */
    inner class Trial internal constructor(private val picks: Map<ParamLearner, ParamLearner.Option>) {

        val values = space.defaults() + picks.entries.associate { (learner, option) -> learner.spec.key to option.value }

        /** [reward] est la note de la partie, entre 0 et 1. */
        fun finish(won: Boolean, reward: Double) {
            games++
            if (won) wins++
            totalReward += reward
            for (option in picks.values) {
                option.games += 1.0
                option.reward += reward
            }
            save()
        }
    }

    /**
     * Un réglage que l'apprentissage préfère à sa valeur d'origine.
     *
     * @property certainty probabilité, entre 0 et 1, que la nouvelle valeur soit vraiment meilleure
     */
    class Change(val key: String, val from: Double, val to: Double, val certainty: Double)

    private var learners = freshLearners()

    var games = 0
        private set
    var wins = 0
        private set
    private var totalReward = 0.0

    /** Part de victoires, ou null sans partie. */
    val winRate: Float?
        get() = if (games == 0) null else wins.toFloat() / games

    /** Note moyenne des parties jouées, proche de 0,5 tant qu'il y en a peu. */
    private val average: Double
        get() = (1.0 + totalReward) / (2.0 + games)

    init {
        load()
    }

    fun newTrial(): Trial = Trial(learners.associateWith { it.pick(average, random) })

    /** Les réglages que l'apprentissage changerait aujourd'hui, du plus sûr au moins sûr. */
    fun changes(): List<Change> = learners.mapNotNull { learner ->
        val best = learner.best(average)
        val original = learner.closestTo(learner.spec.default)
        if (best === original) {
            null
        } else {
            Change(learner.spec.key, original.value, best.value, learner.certainty(best, original, average))
        }
    }.sortedByDescending { it.certainty }

    /** Oublie tout. L'ancien fichier est gardé à côté. */
    fun reset() {
        SafeFiles.keepCopy(file)
        learners = freshLearners()
        games = 0
        wins = 0
        totalReward = 0.0
        save()
    }

    private fun freshLearners() = space.specs.filterNot { it.isFixed }.map(::ParamLearner)

    private fun load() {
        val saved = TunerFile.read(file) ?: return
        games = saved.games
        wins = saved.wins
        totalReward = saved.reward
        for (learner in learners) {
            for (result in saved.results[learner.spec.key].orEmpty()) {
                val option = learner.closestTo(result.value)
                option.games += result.games
                option.reward += result.reward
            }
        }
    }

    private fun save() {
        val results = learners.associate { learner ->
            learner.spec.key to learner.options.filter { it.games > 0 }.map { SavedResult(it.value, it.games, it.reward) }
        }
        val json = TunerFile.toJson(SavedTuner(games, wins, totalReward, results))
        Background.run { SafeFiles.write(file, json) }
    }
}
