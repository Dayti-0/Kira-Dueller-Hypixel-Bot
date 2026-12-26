package best.spaghetcodes.kira.bot.player

import best.spaghetcodes.kira.bot.player.Walk.Input
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/** Les vitesses et les hauteurs connues de Minecraft 1.8. */
class WalkTest {

    private val run = Input(forward = 1, left = 0, jumps = false)
    private val hop = Input(forward = 1, left = 0, jumps = true)

    @Test
    fun `a sprinting player covers 5,6 blocks a second`() {
        assertEquals(5.61, blocksPerSecond(run), 0.02)
    }

    @Test
    fun `sprinting backwards does not exist`() {
        assertEquals(4.32, blocksPerSecond(Input(forward = -1, left = 0, jumps = false)), 0.02)
    }

    @Test
    fun `jumping while sprinting is faster than sprinting`() {
        assertTrue(blocksPerSecond(hop) > 6.5)
    }

    @Test
    fun `drawing a bow slows the player down five times`() {
        assertEquals(blocksPerSecond(Input(0, 1, false)) / 5, blocksPerSecond(Input(0, 1, false), isUsingItem = true), 0.01)
    }

    @Test
    fun `a jump rises by a block and a quarter and lasts twelve ticks`() {
        val walk = Walk(0.0, 64.0, 0.0, ground = 64.0)
        val heights = (1..14).map {
            walk.step(Input(0, 0, jumps = it == 1))
            walk.y - 64
        }
        assertEquals(1.25, heights.maxOf { it }, 0.01)
        assertEquals(12, heights.indexOfFirst { it == 0.0 } + 1)
    }

    @Test
    fun `keys follow the look`() {
        // Regard vers les x décroissants : la gauche est du côté des z croissants
        val walk = Walk(0.0, 64.0, 0.0, ground = 64.0, yaw = 90f)
        repeat(10) { walk.step(run) }
        assertTrue(walk.x < -1)
        assertEquals(0.0, walk.z, 1e-6)
        repeat(10) { walk.step(Input(0, 1, false)) }
        assertTrue(walk.z > 1)
    }

    @Test
    fun `the momentum of a jump is kept while drawing a bow`() {
        val walk = Walk(0.0, 64.0, 0.0, ground = 64.0)
        repeat(3) { walk.step(run) }
        val start = walk.z
        walk.step(hop)
        // Le joueur bande son arc : ses touches ne poussent presque plus, mais l'élan reste
        repeat(11) { walk.step(Input(0, 0, false)) }
        assertTrue(walk.z - start > 2)
    }

    private fun blocksPerSecond(input: Input, isUsingItem: Boolean = false): Double {
        val walk = Walk(0.0, 64.0, 0.0, ground = 64.0, isUsingItem = isUsingItem)
        repeat(60) { walk.step(input) }
        val (x, z) = walk.x to walk.z
        repeat(120) { walk.step(input) }
        return hypot(walk.x - x, walk.z - z) / 6
    }
}
