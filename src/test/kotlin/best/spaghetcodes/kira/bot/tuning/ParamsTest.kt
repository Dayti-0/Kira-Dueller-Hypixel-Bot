package best.spaghetcodes.kira.bot.tuning

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ParamsTest {

    private val space = paramSpace("exemple.json") {
        param("distance", 2, 4, 0.05, 3)
        param("pauseMin", 100, 300, 10, 150)
        param("pauseMax", 200, 400, 10, 250)
        fixed("tirs", 2)
    }

    private class Example(v: ParamValues) {
        val distance by v.float
        val tirs by v.int
        val pause = v.ints("pauseMin", "pauseMax")
    }

    @Test
    fun `a value is brought back to its step and its bounds`() {
        val spec = ParamSpec("x", min = 0.0, max = 100.0, step = 5.0, default = 50.0)

        assertEquals(listOf(50.0, 55.0, 0.0, 100.0), listOf(52.0, 53.0, -10.0, 150.0).map(spec::fit))
    }

    @Test
    fun `a property reads the value that has its name`() {
        val example = Example(space.defaults())

        assertEquals(3f, example.distance)
        assertEquals(2, example.tirs)
        assertEquals(150..250, example.pause)
    }

    @Test
    fun `a minimum and a maximum learnt separately never cross`() {
        val example = Example(space.defaults() + mapOf("pauseMin" to 300.0, "pauseMax" to 200.0))

        assertEquals(200..300, example.pause)
    }

    @Test
    fun `a misspelt name is reported at once`() {
        assertFailsWith<IllegalArgumentException> { space.defaults()["distence"] }
    }

    @Test
    fun `the same name cannot be declared twice`() {
        assertFailsWith<IllegalArgumentException> {
            paramSpace("exemple.json") {
                fixed("tirs", 1)
                fixed("tirs", 2)
            }
        }
    }
}
