package best.spaghetcodes.kira.bot.control

import best.spaghetcodes.kira.bot.BlitzKit
import best.spaghetcodes.kira.bot.BlitzKit.*
import best.spaghetcodes.kira.stats.GameRecord
import java.util.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KitTrialsTest {

    private val games = ArrayList<GameRecord>()
    private val random = Random(5)

    private fun play(kit: BlitzKit, results: String) =
        results.forEach { games += GameRecord(games.size.toLong(), "Blitz", won = it == 'V', kit = kit.displayName) }

    private fun trials() = KitTrials(games, random)

    /** Combien de fois chaque kit est demandé en premier, sur [draws] tirages. */
    private fun firsts(kits: List<BlitzKit>, draws: Int = 2000) = (1..draws).groupingBy { trials().order(kits).first() }.eachCount()

    @Test
    fun `every kit is tried once before any comes back`() {
        val kits = BlitzKit.values().toList()
        val played = List(kits.size) { trials().order(kits).first().also { play(it, "V") } }
        assertEquals(kits.toSet(), played.toSet())
    }

    @Test
    fun `a kit is dropped after three losses, never after one or if it ever won`() {
        play(ROGUE, "D")
        play(ARCHER, "DDD")
        play(KNIGHT, "VDDDDD")
        assertFalse(trials().isDropped(ROGUE))
        assertTrue(trials().isDropped(ARCHER))
        assertFalse(trials().isDropped(KNIGHT))
        assertFalse(trials().isDropped(TROLL))
    }

    @Test
    fun `the best kits are played most, the others still get a chance`() {
        val kits = listOf(ROGUE, ARCHER, KNIGHT, TROLL, SCOUT, BAKER)
        for (kit in listOf(ROGUE, ARCHER, KNIGHT)) play(kit, "VVVVD")
        play(TROLL, "VDDDD")
        play(SCOUT, "DDD")
        play(BAKER, "D")
        val firsts = firsts(kits)
        val best = listOf(ROGUE, ARCHER, KNIGHT).map { firsts[it] ?: 0 }
        assertTrue(best.all { it > 350 }, "$firsts")
        // Celui qui n'a perdu qu'une fois a bien plus de nouveaux essais que celui qui est écarté
        assertTrue((firsts[BAKER] ?: 0) in 400..600, "$firsts")
        assertTrue((firsts[SCOUT] ?: 0) in 10..80, "$firsts")
    }

    @Test
    fun `a dropped kit comes back with a win`() {
        play(SCOUT, "DDDD")
        assertTrue(trials().isDropped(SCOUT))
        play(SCOUT, "V")
        assertFalse(trials().isDropped(SCOUT))
    }

    @Test
    fun `only the allowed kits are asked for, all of them, even if all are dropped`() {
        play(TROLL, "VVVV")
        play(SCOUT, "DDD")
        play(BAKER, "DDD")
        repeat(50) { assertEquals(setOf(SCOUT, BAKER), trials().order(listOf(SCOUT, BAKER)).toSet()) }
        assertEquals(emptyList(), trials().order(emptyList()))
    }

    @Test
    fun `it wins far more than chance alone`() {
        val kits = BlitzKit.values().toList()
        val strength = kits.associateWith { if (it.ordinal % 5 == 0) 0.0 else 0.1 + 0.6 * random.nextDouble() }
        repeat(600) {
            val kit = trials().order(kits).first()
            play(kit, if (random.nextDouble() < strength.getValue(kit)) "V" else "D")
        }
        val rate = games.takeLast(300).count { it.won } / 300.0
        assertTrue(rate > strength.values.average() + 0.15, "$rate contre ${strength.values.average()}")
    }
}
