package best.spaghetcodes.kira.bot.player

import best.spaghetcodes.kira.core.DefaultSettings
import java.util.Random
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ClickCadenceTest {

    private val settings = CadenceSettings(minCps = 17, maxCps = 17, startCps = 5, accelMs = 250, decelMs = 600)

    /** Fait avancer une horloge simulée : aucun test n'attend réellement. */
    private inner class Sim(
        val config: CadenceSettings = settings,
        val cadence: ClickCadence = ClickCadence({ min, _ -> if (min < 0) 0 else min }, { _, _ -> 0.0 })
    ) {
        var nowMs = 1000.0
        val clicks = mutableListOf<Double>()

        fun tick(engaged: Boolean, afterMs: Double = 50.0): Boolean {
            nowMs += afterMs
            val clicked = cadence.update((nowMs * 1_000_000).toLong(), engaged, config)
            if (clicked) clicks += nowMs
            return clicked
        }

        fun run(ticks: Int, engaged: Boolean) = repeat(ticks) { tick(engaged) }
        fun gaps() = clicks.zipWithNext { a, b -> b - a }
    }

    private fun seeded(seed: Long): ClickCadence {
        val random = Random(seed)
        return ClickCadence(
            { min, max -> min + random.nextInt(max - min + 1) },
            { min, max -> min + (max - min) * random.nextDouble() }
        )
    }

    // --- Courbe ---

    @Test
    fun `the curve follows the requested example`() {
        val expected = listOf(5.0, 8.0, 11.0, 14.0, 16.0, 17.0)

        expected.forEachIndexed { i, cps ->
            val actual = CadenceCurve.cpsAt(i * 50 / 250.0, 5.0, 17.0)
            assertTrue(abs(actual - cps) <= 0.5, "à ${i * 50} ms : $actual au lieu de $cps")
        }
    }

    @Test
    fun `the curve always rises and slows down near the target`() {
        val points = (0..100).map { CadenceCurve.cpsAt(it / 100.0, 5.0, 17.0) }
        val steps = points.zipWithNext { a, b -> b - a }

        assertTrue(steps.all { it > 0 })
        assertTrue(steps.zipWithNext().all { (a, b) -> b < a })
        assertEquals(5.0, points.first())
        assertEquals(17.0, points.last())
    }

    @Test
    fun `a start above the target never exceeds the target`() {
        assertEquals(4.0, CadenceCurve.cpsAt(0.0, 10.0, 4.0))
    }

    @Test
    fun `the preview shows the rise, the plateau and the pause`() {
        fun at(ms: Double) = CadenceCurve.previewCps(ms, 350, 17, settings)

        assertEquals(5.0, at(0.0))
        assertEquals(17.0, at(250.0))
        assertEquals(17.0, at(350.0))
        assertTrue(at(650.0) in 5.1..16.9)
        assertEquals(5.0, at(950.0))
    }

    @Test
    fun `settings that contradict each other are brought back within limits`() {
        val settings = DefaultSettings().apply {
            minCPS = 30
            maxCPS = 3
            clickStartCPS = 12
            clickAccelMs = 0
            clickDecelMs = 99_999
        }

        assertEquals(CadenceSettings(3, 20, 3, 50, 3000), CadenceSettings.of(settings))
    }

    // --- Montée ---

    @Test
    fun `the first attack is immediate and starts at the start cadence`() {
        val sim = Sim()

        assertTrue(sim.tick(true))
        assertEquals(ClickCadence.Phase.FIRST_ATTACK, sim.cadence.phase)
        assertEquals(5.0, sim.cadence.currentCps)
    }

    @Test
    fun `the cadence rises without a jump up to the target`() {
        val sim = Sim()
        val seen = (0..5).map { sim.tick(true); sim.cadence.currentCps }

        assertTrue(seen.zipWithNext().all { (a, b) -> b > a && b - a < 4.0 }, "$seen")
        assertEquals(17.0, seen.last())
        assertTrue(sim.gaps().first() > 100.0, "le deuxième clic part trop tôt : ${sim.gaps()}")
    }

    @Test
    fun `the held cadence matches the target despite the tick rounding`() {
        for (target in listOf(12, 15, 17, 19, 20)) {
            val sim = Sim(settings.copy(minCps = target, maxCps = target))
            sim.run(20, true)
            sim.clicks.clear()
            sim.run(200, true)
            assertTrue(abs(sim.clicks.size / 10.0 - target) <= 0.2, "$target CPS : ${sim.clicks.size / 10.0}")
        }
    }

    @Test
    fun `random variations keep the average inside the configured range`() {
        val sim = Sim(settings.copy(minCps = 15, maxCps = 19), seeded(7))
        sim.run(20, true)
        sim.clicks.clear()
        sim.run(20 * 120, true)

        assertTrue(sim.clicks.size / 120.0 in 15.0..19.0, "${sim.clicks.size / 120.0}")
        assertTrue(sim.gaps().toSet().size > 1)
    }

    // --- Interruptions ---

    @Test
    fun `a short interruption keeps most of the cadence`() {
        val sim = Sim()
        sim.run(20, true)
        sim.run(2, false)
        sim.tick(true)

        assertEquals(ClickCadence.Phase.RESUMED, sim.cadence.phase)
        assertTrue(sim.cadence.currentCps in 14.0..16.99, "${sim.cadence.currentCps}")
    }

    @Test
    fun `the longer the interruption, the lower the cadence`() {
        val resumed = (0..14).map { idleTicks ->
            val sim = Sim()
            sim.run(20, true)
            sim.run(idleTicks, false)
            sim.tick(true)
            sim.cadence.currentCps
        }

        assertTrue(resumed.zipWithNext().all { (a, b) -> b <= a }, "$resumed")
        assertEquals(17.0, resumed.first())
        assertEquals(5.0, resumed.last())
    }

    @Test
    fun `a long interruption makes the next click a first attack`() {
        val sim = Sim()
        sim.run(20, true)
        sim.run(20, false)

        assertTrue(sim.tick(true))
        assertEquals(ClickCadence.Phase.FIRST_ATTACK, sim.cadence.phase)
        assertEquals(5.0, sim.cadence.currentCps)
    }

    @Test
    fun `losing the target during one tick does not cause a double click`() {
        val sim = Sim(settings.copy(minCps = 12, maxCps = 12))
        sim.run(20, true)
        while (!sim.tick(true)) Unit
        val last = sim.nowMs

        sim.tick(false, 10.0)
        assertFalse(sim.tick(true, 20.0), "clic ${sim.nowMs - last} ms après le précédent")
    }

    @Test
    fun `a target flickering every tick keeps the momentum`() {
        val sim = Sim()
        sim.run(20, true)
        repeat(40) { sim.tick(it % 2 == 0) }
        sim.tick(true)

        assertTrue(sim.cadence.currentCps > 14.0, "${sim.cadence.currentCps}")
    }

    @Test
    fun `nothing is clicked while idle`() {
        val sim = Sim()
        sim.run(100, false)

        assertTrue(sim.clicks.isEmpty())
        assertEquals(0.0, sim.cadence.currentCps)
    }

    // --- Moteur du jeu ---

    @Test
    fun `a freeze is not caught up with a burst`() {
        val sim = Sim()
        sim.run(20, true)
        sim.clicks.clear()

        // 500 ms de gel, puis Minecraft enchaîne 10 ticks presque en même temps
        sim.tick(true, 500.0)
        repeat(9) { sim.tick(true, 0.5) }

        assertEquals(1, sim.clicks.size)
    }

    @Test
    fun `clicks are never closer than the engine allows, whatever the settings`() {
        val random = Random(3)
        repeat(200) { run ->
            val config = CadenceSettings(
                1 + random.nextInt(30), 1 + random.nextInt(40), random.nextInt(40),
                random.nextInt(1200), random.nextInt(3500)
            )
            val sim = Sim(config, seeded(run.toLong()))
            val start = sim.nowMs
            repeat(400) { sim.tick(random.nextInt(5) != 0, 1.0 + random.nextInt(120)) }
            assertTrue(sim.gaps().all { it >= 25.0 }, "$config : ${sim.gaps().minOrNull()}")
            val seconds = (sim.nowMs - start) / 1000
            assertTrue(sim.clicks.size <= seconds * 24 + 1, "$config")
        }
    }

    @Test
    fun `more than 20 CPS is limited to one click per tick`() {
        val sim = Sim(settings.copy(minCps = 25, maxCps = 25))
        sim.run(100, true)

        assertEquals(20.0, sim.cadence.currentCps)
        assertTrue(sim.gaps().all { it >= 50.0 })
    }

    @Test
    fun `a clock going backwards is ignored`() {
        val sim = Sim()
        sim.run(10, true)
        val before = sim.cadence.momentum

        assertFalse(sim.tick(true, -200.0))
        assertEquals(before, sim.cadence.momentum)
    }

    @Test
    fun `changing the settings during a fight applies without a restart`() {
        val cadence = seeded(1)
        var now = 0L
        repeat(20) { now += 50_000_000; cadence.update(now, true, settings) }
        now += 50_000_000
        cadence.update(now, true, settings.copy(minCps = 12, maxCps = 12))

        assertEquals(12.0, cadence.currentCps)
        assertEquals(1.0, cadence.momentum)
    }

    @Test
    fun `reset forgets everything`() {
        val sim = Sim()
        sim.run(20, true)
        sim.cadence.reset()

        assertEquals(0.0, sim.cadence.momentum)
        assertEquals(ClickCadence.Phase.IDLE, sim.cadence.phase)
        assertTrue(sim.tick(true, 1.0))
        assertEquals(5.0, sim.cadence.currentCps)
    }
}
