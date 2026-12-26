package best.spaghetcodes.kira.gametest

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.bot.Bot
import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.bot.features.ArrowWatch
import best.spaghetcodes.kira.bot.player.ArrowFlight
import best.spaghetcodes.kira.bot.tuning.ArrowShot
import best.spaghetcodes.kira.bot.tuning.Learning
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.gui.menu.GameMenuHost
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot

/** Joue [scene] dans le prochain duel, jusqu'à ce que [isOver] soit vrai ou que [seconds] secondes soient passées. */
private suspend fun Steps.scene(mode: BotMode, scene: Scene, seconds: Int, isOver: (Duel) -> Boolean): Duel? {
    val previous = FakeHypixel.duel
    FakeHypixel.nextScene = scene
    if (!Bot.isRunning) startBot(mode) else if (Kira.settings.mode != mode) GameMenuHost.chooseMode(mode)
    val hasStarted = expect("${mode.displayName}, $scene : le combat commence", 45) {
        FakeHypixel.duel.let { it != null && it !== previous && it.state == Duel.State.FIGHTING }
    }
    if (!hasStarted) return null
    val duel = checkNotNull(FakeHypixel.duel)
    val trace = Trace("situation-${scene.name.lowercase()}-${mode.name.lowercase()}")
    while (duel.fightTicks < seconds * 20 && !isOver(duel)) {
        trace.add(duel)
        yield(Unit)
    }
    trace.save()
    duel.stop()
    expect("$scene : le combat se termine", 15) { duel.state == Duel.State.FINISHED }
    noErrors("pendant $scene")
    return duel
}

/** Sans adversaire en vue, le bot doit déjà franchir les marches. */
suspend fun Steps.steps() {
    for (mode in listOf(BotMode.CLASSIC, BotMode.CLASSIC_V2, BotMode.COMBO)) {
        var isAcross = false
        val duel = scene(mode, Scene.STEP, seconds = 12) {
            isAcross = mc.thePlayer.posZ > it.rules.stepEdge + 2
            isAcross
        } ?: continue
        val seconds = duel.fightTicks / 20f
        Report.check("${mode.displayName} : il saute la marche sans attendre l'adversaire", isAcross, "%.1f s".format(seconds))
    }
}

/** De loin, il doit éviter la plupart des flèches. */
suspend fun Steps.arrowsToDodge() {
    val duel = scene(BotMode.CLASSIC, Scene.ARCHER, seconds = 70) { it.arrowsFaced.count { arrow -> arrow.isOver } >= 24 } ?: return
    val arrows = duel.arrowsFaced.filter { it.isOver }
    for ((label, range) in listOf("moins de 14" to 0.0..14.0, "14 à 20" to 14.0..20.0, "20 à 28" to 20.0..28.0, "plus de 28" to 28.0..99.0)) {
        val shot = arrows.filter { it.distance in range }
        Report.note("Flèches reçues, tirées de $label blocs : ${shot.count { it.isHit }} sur ${shot.size}")
    }
    val far = arrows.filter { it.distance >= 18 }
    val hits = far.count { it.isHit }
    Report.check("Il esquive les flèches tirées de loin", far.size >= 8 && hits * 3 <= far.size, "touché $hits fois sur ${far.size}")
}

/** À l'arc, il se déplace sans cesse, même quand l'adversaire est loin. */
suspend fun Steps.bowFromAfar() {
    val duel = scene(BotMode.BOW, Scene.ARCHER, seconds = 60) { it.arrowsFaced.count { arrow -> arrow.isOver } >= 20 } ?: return
    val far = duel.arrowsFaced.filter { it.isOver && it.distance >= 18 }
    Report.note("Bow : flèches reçues, tirées de plus de 18 blocs : ${far.count { it.isHit }} sur ${far.size}")
    Report.check("Bow : il touche de loin", duel.arrowHits >= 5, "${duel.arrowHits} sur ${duel.arrows} en ${duel.seconds} s")
    Report.check("Bow : il garde sa perle", duel.pearls == 0, duel.pearls)
    keepsMoving(duel)
}

/** Un mur cache l'adversaire : il va là d'où il peut tirer, sans gâcher ses flèches. */
suspend fun Steps.bowAroundWall() {
    val duel = scene(BotMode.BOW, Scene.WALL, seconds = 40) { it.arrowHits >= 4 } ?: return
    Report.check("Bow : il contourne un mur pour tirer", duel.arrowHits >= 4, "${duel.arrowHits} sur ${duel.arrows} en ${duel.seconds} s")
    Report.check("Bow : il ne tire pas dans le mur", duel.blindArrows <= 1, duel.blindArrows)
    keepsMoving(duel)
}

private fun keepsMoving(duel: Duel) {
    val detail = "%.1f s au plus sans bouger d'un bloc, %.1f blocs par seconde".format(duel.longestStop / 20f, duel.walked * 20 / duel.fightTicks)
    Report.check("Bow : il ne reste jamais sur place", duel.longestStop <= 30, detail)
}

/** Le feu posé au briquet ne doit pas l'arrêter. */
suspend fun Steps.fire() {
    val duel = scene(BotMode.OP, Scene.FIRE, seconds = 45) { it.firesLit >= 12 } ?: return
    val detail = "${duel.burningTicks} ticks pour ${duel.firesLit} feux, ${duel.longestBurn} de suite au plus"
    Report.check("OP : il évite le feu au sol", duel.firesLit >= 8 && duel.burningTicks <= duel.firesLit * 5, detail)
    Report.check("OP : il ne prend presque jamais feu", duel.ignitions.size <= 1, "après ${duel.ignitions} ticks d'affilée dans les flammes")
}

/** Un adversaire qui fuit pour manger est nargué, mais pas à chaque fois. */
suspend fun Steps.taunts() {
    val duel = scene(BotMode.CLASSIC, Scene.RUNNER, seconds = 110) { it.taunts.isNotEmpty() && it.retreats >= it.taunts.size + 4 } ?: return
    val taunts = duel.taunts
    val detail = "${taunts.size} fois pour ${duel.retreats} fuites, accroupissements : $taunts"
    Report.check("Il nargue un adversaire qui fuit, mais pas à chaque fois", taunts.isNotEmpty() && taunts.size < duel.retreats, detail)
    Report.check("Un ou deux accroupissements à chaque fois", taunts.all { it in 1..2 }, taunts)
}

/** Ce que le bot mesure de ses flèches doit correspondre à ce qui se passe sur le serveur. */
suspend fun Steps.arrowMeasures() {
    class Seen(val time: Long, val shot: ArrowShot, val pass: ArrowFlight.Pass)

    Report.check("Le joueur n'est pas l'entité numéro 0", mc.thePlayer.entityId != 0)
    val seen = ArrayList<Seen>()
    val watch = ArrowWatch { shot, _, pass, _ -> seen += Seen(System.currentTimeMillis(), shot, pass) }
    val before = Learning.bow.arrows
    val duel = scene(BotMode.BOW, Scene.TARGET, seconds = 90) {
        Bot.match?.opponent?.let { opponent -> watch.tick(mc.thePlayer, opponent) }
        seen.size >= 45
    } ?: return

    val matched = seen.mapNotNull { mine ->
        duel.passes.minByOrNull { abs(it.time - mine.time) }?.takeIf { abs(it.time - mine.time) < 700 }?.let { mine to it }
    }
    // Une ligne par flèche : distance, vitesse de départ, pieds de l'adversaire, hauteur corrigée de, vraie, mesurée
    File(Report.folder, "deroule-fleches.txt").writeText(matched.joinToString("\n", postfix = "\n") { (mine, real) ->
        "%4.1f %.2f %5.2f %5.2f %5.2f %5.2f".format(
            Locale.ROOT, mine.shot.distance, real.speed, real.feet, mine.shot.correction.height, real.pass.height, mine.pass.height
        )
    })
    val pairs = matched.map { (mine, real) -> mine to real.pass }
    Report.check("Il suit ses flèches jusqu'à l'adversaire", pairs.size >= 10 && pairs.size * 10 >= duel.passes.size * 6, "${pairs.size} sur ${duel.passes.size}")
    Report.check("Son apprentissage les retient", Learning.bow.arrows - before >= pairs.size, "${Learning.bow.arrows - before} de plus")
    if (pairs.isEmpty()) return

    val height = pairs.map { (mine, real) -> mine.pass.height - real.height }.average()
    Report.check("Il mesure la bonne hauteur", abs(height) < 0.2, "%.2f bloc d'écart en moyenne".format(height))
    // Une erreur d'un tick sur l'instant du passage se voit dans le sens où marche l'adversaire
    val ahead = pairs.filter { (mine, _) -> hypot(mine.shot.velocityX, mine.shot.velocityZ) > 0.08 }.map { (mine, real) ->
        val speed = hypot(mine.shot.velocityX, mine.shot.velocityZ)
        ((mine.pass.dx - real.dx) * mine.shot.velocityX + (mine.pass.dz - real.dz) * mine.shot.velocityZ) / speed
    }.average()
    Report.check("Il la mesure au bon instant", ahead.isNaN() || abs(ahead) < 0.25, "%.2f bloc d'écart en moyenne".format(ahead))

    val real = pairs.map { it.second }
    Report.note("Hauteur réelle des flèches au-dessus des pieds : %.2f en moyenne, écart de côté : %.2f".format(real.map { it.height }.average(), real.map { it.side }.average()))
    val corrections = listOf(15.0, 25.0, 35.0).map { distance ->
        Learning.bow.at(distance).let { "à %.0f blocs, %.2f bloc et %.1f tick".format(distance, it.height, it.lead) }
    }
    Report.note("Corrections : ${corrections.joinToString(" ; ")}")
    Report.check("Sa correction reste raisonnable", listOf(15.0, 25.0, 35.0).all { abs(Learning.bow.at(it).height) < 0.7 })
}
