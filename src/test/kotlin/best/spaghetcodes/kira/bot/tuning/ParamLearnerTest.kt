package best.spaghetcodes.kira.bot.tuning

import java.util.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ParamLearnerTest {

    private val spec = ParamSpec("distance", min = 2.0, max = 4.0, step = 0.1, default = 3.4)

    /** Joue [games] parties où seule la valeur choisie change les chances de gagner. Renvoie les valeurs jouées. */
    private fun play(seed: Long, games: Int, chanceToWin: (Double) -> Double): List<Double> {
        val random = Random(seed)
        val learner = ParamLearner(spec)
        var total = 0.0
        return (0 until games).map { game ->
            val option = learner.pick((1.0 + total) / (2.0 + game), random)
            val reward = if (random.nextDouble() < chanceToWin(option.value)) 1.0 else 0.0
            option.games += 1.0
            option.reward += reward
            total += reward
            option.value
        }
    }

    @Test
    fun `the original value is always one of the choices`() {
        val values = ParamLearner(spec).options.map { it.value }

        assertTrue(3.4 in values, "$values")
        assertTrue(values.all { it in 2.0..4.0 } && values == values.distinct().sorted(), "$values")
    }

    @Test
    fun `without any result, the original value is the most promising one`() {
        assertEquals(3.4, ParamLearner(spec).best(average = 0.5).value)
    }

    @Test
    fun `it moves to the values that win the most`() {
        val lastGames = (1L..20L).flatMap { seed ->
            play(seed, games = 1000) { value -> if (value < 2.9) 0.7 else 0.4 }.takeLast(200)
        }

        val share = lastGames.count { it < 2.9 } / lastGames.size.toDouble()
        assertTrue(share > 0.8, "seulement $share des parties avec une bonne valeur")
    }

    @Test
    fun `when nothing makes a difference, it stays around the original value`() {
        val values = (1L..20L).flatMap { seed -> play(seed, games = 200) { 0.5 } }

        val share = values.count { it in 2.9..3.9 } / values.size.toDouble()
        assertTrue(share > 0.8, "seulement $share des parties près de la valeur d'origine")
    }

    @Test
    fun `a fixed value keeps a single choice`() {
        val fixed = ParamSpec("tirs", min = 2.0, max = 2.0, step = 0.0, default = 2.0)

        assertTrue(fixed.isFixed)
        assertEquals(listOf(2.0), listOf(fixed.fit(7.0)))
    }
}
