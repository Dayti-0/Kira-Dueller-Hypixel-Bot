package simulateur

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.bot.Bot
import best.spaghetcodes.kira.core.DefaultSettings
import best.spaghetcodes.kira.monitor.DuelRecorder
import best.spaghetcodes.kira.stats.Stats
import best.spaghetcodes.kira.utils.Background
import best.spaghetcodes.kira.utils.Clock
import net.minecraft.client.multiplayer.WorldClient
import net.minecraft.init.Blocks
import net.minecraft.util.BlockPos
import net.minecraft.world.World
import net.minecraft.world.border.WorldBorder
import java.io.File
import java.util.Locale
import java.util.function.LongSupplier
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.hypot

private const val TICK = 50.0
internal const val FLOOR = 72
private const val PLATFORM = 7

/** Hauteur des murs autour d'un vrai terrain. */
private const val WALL = 8

/** La moitié de la largeur du terrain. */
internal val HALF = System.getProperty("half")?.toInt() ?: 40
private val MAX_MINUTES = System.getProperty("minutes")?.toDouble() ?: 8.0

/** Ce qu'il reste d'un duel : seulement des nombres, sinon des centaines de terrains rempliraient la mémoire. */
private class Outcome(val won: Boolean?, val seconds: Double, val kira: Side, val rival: Side)
private class Side(player: ServerPlayer) { val tally = player.tally; val health = player.health }

/** Le terrain d'un vrai duel, un terrain plat entouré de murs, ou la plateforme du Sumo. */
private fun arena(world: World, real: Ground?) {
    if (real != null) {
        for (x in -real.half..real.half) for (z in -real.half..real.half) {
            val top = if (maxOf(abs(x), abs(z)) == real.half) WALL else real.heightAt(x, z)
            // Jusque sous la case voisine la plus basse : aucun trou dans une falaise
            val foot = minOf(top, real.heightAt(x - 1, z), real.heightAt(x + 1, z), minOf(real.heightAt(x, z - 1), real.heightAt(x, z + 1)))
            for (y in foot - 1 until top) world.setBlock(x, FLOOR + y, z, Blocks.stone)
        }
        return
    }
    if (Kit.isPlatform) {
        for (x in -PLATFORM..PLATFORM) for (z in -PLATFORM..PLATFORM) if (hypot(x.toDouble(), z.toDouble()) <= PLATFORM + 0.3) world.setBlock(x, FLOOR - 1, z, Blocks.stone)
        return
    }
    for (x in -HALF..HALF) for (z in -HALF..HALF) {
        world.setBlock(x, FLOOR - 1, z, Blocks.stone)
        if (x == -HALF || x == HALF || z == -HALF || z == HALF) for (y in FLOOR..FLOOR + 6) world.setBlock(x, y, z, Blocks.stone)
    }
}

/** Une tour de planches au milieu, large de un ou trois blocs. */
private fun tower(world: World, height: Int, reach: Int) {
    for (x in -reach..reach) for (z in -reach..reach) for (y in FLOOR until FLOOR + height) world.setBlock(x, y, z, Blocks.planks)
}

/** Place de celui qui campe, à cinq blocs et demi de son eau. */
private const val CAMP = -4.5

/** Il verse ses autres sources à moins de tant de blocs du milieu. */
private const val POOLS = 12

/** « début,fin,départ,durée » : largeurs de la bordure en blocs, puis secondes. */
private val border = System.getProperty("border")?.split(",")?.map { it.toDouble() }

/** « -Dterrain=vrai » ou « plat » : un terrain des duels enregistrés, ou un sol sans relief. */
private val isHilly = System.getProperty("terrain")?.let { it == "vrai" }

/** L'heure ne recule jamais d'un duel à l'autre : le bot garde des dates. */
private var startsAt = 10_000.0

/** « -Dhole=2 » : Kira commence au fond d'un trou de tant de blocs, d'une case de large. */
private val holeDepth = System.getProperty("hole")?.toInt() ?: 0

private fun hole(world: World, kira: ServerPlayer) {
    val x = floor(kira.x).toInt()
    val z = floor(kira.z).toInt()
    for (dx in -1..1) for (dz in -1..1) for (y in 0 until holeDepth) {
        if (dx != 0 || dz != 0) world.setBlockState(BlockPos(x + dx, floor(kira.y).toInt() + y, z + dz), Blocks.stone.defaultState)
    }
}

private fun play(seed: Long, style: Style, kiraDelay: Double): Outcome {
    Chance.setSeed(seed)
    val start = if (Kit.isPlatform) 4.5 else System.getProperty("start")?.toDouble() ?: minOf(if (Kit.isUhc) 36.5 else 32.0, HALF - 1.5)
    val ghost = if (style.isGhost) if (style.ghost >= 0) Ghost.all[style.ghost] else Ghost.of(seed) else null
    // Un fantôme joue là où il a joué en vrai, ou sur un terrain du mode simulé. Les autres adversaires, sur un terrain plat, sauf demande contraire.
    val real = if (isHilly ?: (ghost != null)) (ghost?.takeIf { it.isLocal } ?: Ghost.locals.ifEmpty { Ghost.all }.let { it[(seed % it.size).toInt()] }).ground else null
    val startX = real?.startX ?: 0.5
    val startZ = real?.startZ ?: start
    fun topAt(x: Double, z: Double) = FLOOR.toDouble() + (real?.heightAt(floor(x).toInt(), floor(z).toInt()) ?: 0)
    val kira = ServerPlayer("Kira", startX, topAt(startX, startZ), startZ, kiraDelay)
    val rivalX = 1 - startX
    val rivalZ = if (style.tower > 0) 0.5 else if (style.camps) CAMP else if (real != null) 1 - startZ else -start
    val rival = ServerPlayer("Rival", rivalX, topAt(rivalX, rivalZ) + style.tower, rivalZ, ghost?.delayMs ?: style.delayMs)
    rival.strength = style.strength * (ghost?.strength ?: 1.0)
    kira.strength = 1 / (style.toughness * (ghost?.toughness ?: 1.0))
    kira.other = rival
    rival.other = kira
    kira.yaw = (Math.toDegrees(atan2(rivalZ - startZ, rivalX - startX)) - 90).toFloat()
    val world = WorldClient().also { arena(it, real) }
    val otherWorld = WorldClient().also { arena(it, real) }
    val ground = World().also { arena(it, real) }
    val worlds = listOf(world, otherWorld, ground)
    worlds.forEach { tower(it, style.tower, style.towerReach) }
    worlds.forEach { hole(it, kira) }
    val server = Server(ground, kira, rival)
    if (style.camps) for (x in listOf(-3, 3)) server.pours(BlockPos(x, FLOOR, 0))
    repeat(style.pools) { server.pours(BlockPos(Chance.nextInt(2 * POOLS + 1) - POOLS, FLOOR, Chance.nextInt(2 * POOLS + 1) - POOLS)) }
    val eyes = KiraClient(server, kira, world)
    eyes.me.rotationYaw = kira.yaw
    val human = if (ghost != null) GhostRival(server, rival, otherWorld, style, ghost) else Rival(server, rival, otherWorld, style)

    Clock.set(startsAt)
    if (!Bot.isRunning) Bot.start()
    eyes.say("                Opponent: Rival")

    val phaseKira = Chance.nextDouble() * TICK
    val phaseRival = Chance.nextDouble() * TICK
    var tick = 0
    val limit = (MAX_MINUTES * 60 * 20).toInt()
    while (!server.isOver && tick < limit) {
        val t = startsAt + tick * TICK
        if (border != null && tick == (border[2] * 20).toInt()) worlds.forEach { it.worldBorder.setTransition(border[0], border[1], (border[3] * 1000).toLong()) }
        // Chacun a sa propre horloge : les ticks des deux écrans tombent entre deux ticks du serveur
        server.tick(t)
        val rivalAt = t + phaseRival
        val kiraAt = t + phaseKira
        fun rivalTurn() { human.receive(rivalAt); human.tick() }
        fun kiraTurn() {
            Clock.set(kiraAt); eyes.receive(kiraAt); eyes.tick()
            for (frame in 1..2) { Clock.set(kiraAt + frame * 16.7); eyes.receive(kiraAt + frame * 16.7); eyes.frame() }
        }
        if (rivalAt < kiraAt) { rivalTurn(); kiraTurn() } else { kiraTurn(); rivalTurn() }
        tick++
    }
    val won = if (!server.isOver) null else !server.hasLost(kira)
    startsAt += tick * TICK + 1000
    Clock.set(startsAt)
    if (won != null) eyes.say(if (won) "     Kira WINNER!  Rival" else "     Rival WINNER!  Kira")
    eyes.leave()
    startsAt += 5000
    return Outcome(won, tick / 20.0, Side(kira), Side(rival))
}

/** Les réglages des duels enregistrés qui changent le combat ; les autres gardent leur valeur d'origine. */
private fun settings() = DefaultSettings().apply {
    mode = Kit.mode
    enableTuner = false
    minCPS = 14; maxCPS = 19; clickStartCPS = 1; wTapChance = 85
    hitBlock = true; hitBlockMode = 2
    bowSpin = false; jumpSpin = false; greeting = false; airPunch = false; tauntSneak = false; winSpin = false
    sendAutoGG = false
    antiDetection = false
    recordDuels = System.getProperty("record") != null
    Changes.applyTo(this)
}

/** Un duel d'un essai au hasard : gagné ou non, vies restantes, et le rang de chaque réglage tiré. */
private fun report(outcome: Outcome) {
    if (Changes.isPlanned) println("tirage ${if (outcome.won == true) 1 else 0} %.1f %.1f ".format(Locale.ROOT, outcome.kira.health, outcome.rival.health) + Changes.picks.joinToString(""))
}

fun main(args: Array<String>) {
    val games = args.getOrNull(0)?.toInt() ?: 20
    val names = args.getOrNull(1)?.split(",") ?: listOf("canne")
    val firstSeed = args.getOrNull(2)?.toLong() ?: 1L
    val delay = System.getProperty("delay")?.toDouble() ?: 85.0
    WorldBorder.clock = LongSupplier { Clock.now() }
    Kira.settings = settings()
    Kira.tunerDir.mkdirs()
    Stats.load(Kira.folder)
    System.getProperty("record")?.let { DuelRecorder.folder = File(it).apply { mkdirs() } }
    for (name in names) {
        val style = Styles.all.first { it.name == name }.with(System.getProperty("style").orEmpty())
        val outcomes = (0 until games).map { Changes.draw(firstSeed + it); play(firstSeed + it, style, delay).also(::report) }
        Changes.check()
        fun mean(value: (Outcome) -> Double) = outcomes.map(value).average()
        val minutes = mean { it.seconds } / 60
        if (System.getProperty("list") == "true") println("coups d'épée de Kira, duel par duel : " + outcomes.map { it.kira.tally.swordHits }.sorted())
        println(String.format(Locale.ROOT,
            "%-8s %3d duels, gagnés %5.1f %% (nuls %d), %4.0f s | par minute : cannes lui %4.1f (touchent %3.0f %%) moi %4.1f (%3.0f %%) ; épée lui %4.1f moi %4.1f ; flèches lui %.1f moi %.1f (%3.0f %%) | repas moi %.1f+%.1f lui %.1f+%.1f, soin perdu %.1f | vie restante %+.1f | bordure %.1f",
            name, games, 100.0 * outcomes.count { it.won == true } / games, outcomes.count { it.won == null }, minutes * 60,
            mean { it.rival.tally.casts.toDouble() } / minutes, 100 * mean { it.rival.tally.hooked.toDouble() } / maxOf(0.01, mean { it.rival.tally.casts.toDouble() }),
            mean { it.kira.tally.casts.toDouble() } / minutes, 100 * mean { it.kira.tally.hooked.toDouble() } / maxOf(0.01, mean { it.kira.tally.casts.toDouble() }),
            mean { it.rival.tally.swordHits.toDouble() } / minutes, mean { it.kira.tally.swordHits.toDouble() } / minutes,
            mean { it.rival.tally.arrows.toDouble() } / minutes, mean { it.kira.tally.arrows.toDouble() } / minutes, 100 * mean { it.kira.tally.arrowHits.toDouble() } / maxOf(0.01, mean { it.kira.tally.arrows.toDouble() }),
            mean { it.kira.tally.heads.toDouble() }, mean { it.kira.tally.apples.toDouble() }, mean { it.rival.tally.heads.toDouble() }, mean { it.rival.tally.apples.toDouble() },
            mean { it.kira.tally.regenLost.toDouble() },
            mean { it.kira.health - it.rival.health },
            mean { it.kira.tally.borderDamage }
        ))
        if (style.planks > 0) println(String.format(Locale.ROOT, "         planches par duel : lui %.0f, moi %.0f", mean { it.rival.tally.planks.toDouble() }, mean { it.kira.tally.planks.toDouble() }))
        if (Kit.isUhc) println(String.format(Locale.ROOT, "         laves par duel : lui %.2f (reprises %.2f), moi %.2f (reprises %.2f) ; brûlures : lui %.1f points de vie, moi %.1f",
            mean { it.rival.tally.lavas.toDouble() }, mean { it.rival.tally.lavasTaken.toDouble() }, mean { it.kira.tally.lavas.toDouble() }, mean { it.kira.tally.lavasTaken.toDouble() },
            mean { it.rival.tally.burnt }, mean { it.kira.tally.burnt }))
        if (Kit.isOp) println(String.format(Locale.ROOT, "         feux par duel : lui %.1f, moi %.1f ; brûlures : lui %.1f points de vie, moi %.1f",
            mean { it.rival.tally.fires.toDouble() }, mean { it.kira.tally.fires.toDouble() }, mean { it.rival.tally.burnt }, mean { it.kira.tally.burnt }))
        if (Kit.isBlitz && outcomes.any { it.kira.tally.rides > 0 }) println(String.format(Locale.ROOT, "         en selle %.0f %% du temps, monté dans %.0f %% des duels, coups reçus par la bête %.1f",
            100 * mean { it.kira.tally.ticksRiding / 20.0 } / (minutes * 60), 100.0 * outcomes.count { it.kira.tally.rides > 0 } / games, mean { it.rival.tally.mountHits.toDouble() }))
        if (Kit.isBlitz) println(String.format(Locale.ROOT, "         potions jetées %.1f (sur moi %.1f, sur lui %.1f, soin reçu %.1f), bues ou mangées %.1f, feux %.1f (dégâts %.1f), boules %.1f ; flèches reçues %.1f",
            mean { it.kira.tally.flasks.toDouble() }, mean { it.kira.tally.onMe }, mean { it.kira.tally.onHim }, mean { it.kira.tally.flaskHealing }, mean { it.kira.tally.drunk.toDouble() },
            mean { it.kira.tally.fires.toDouble() }, mean { it.kira.tally.fireDamage }, mean { it.kira.tally.balls.toDouble() }, mean { it.rival.tally.arrowHits.toDouble() }))
    }
    Background.flush()
}
