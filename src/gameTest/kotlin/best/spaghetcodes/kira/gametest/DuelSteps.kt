package best.spaghetcodes.kira.gametest

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.bot.Bot
import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.bot.player.Key
import best.spaghetcodes.kira.bot.player.Mouse
import best.spaghetcodes.kira.core.RequeueMode
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.gui.menu.GameMenuHost
import best.spaghetcodes.kira.stats.Stats
import net.minecraft.client.Minecraft
import kotlin.math.abs

private const val PHOTO_TICK = 120

private var played = 0

suspend fun Steps.duels(vararg modes: BotMode) {
    startBot(modes.first())
    modes.forEach { duelIn(it) }
}

/** Demande un autre mode s'il le faut, puis joue le prochain duel. */
suspend fun Steps.duelIn(mode: BotMode): Duel? {
    if (Kira.settings.mode != mode) GameMenuHost.chooseMode(mode)
    return duel(mode)
}

suspend fun Steps.queue() {
    val settings = Kira.settings
    settings.requeue = RequeueMode.PAPER
    FakeHypixel.isNextRigged = true
    startBot(BotMode.CLASSIC)
    duel(BotMode.CLASSIC, mustLose = true)
    duel(BotMode.CLASSIC)
    Report.check("Le bot relance avec la feuille de papier", "papier" in FakeHypixel.commands)
    settings.requeue = RequeueMode.FAST

    settings.enableModeRotation = true
    settings.modeRotationGames = 1
    settings.rotation = listOf(BotMode.SUMO, BotMode.BOXING)
    restartBot()
    duel(BotMode.SUMO)
    duel(BotMode.BOXING)
    settings.enableModeRotation = false
}

suspend fun Steps.autoStop() {
    val settings = Kira.settings
    settings.disconnectAfterGames = 1
    restartBot()
    duel(settings.mode)
    expect("Le bot s'arrête après une partie", 15) { !Bot.isRunning }
    noKeyHeld()
    expect("Il passe par le lobby", 15) { "/l duels" in FakeHypixel.commands }
    // Avec un serveur interne lent, un départ mal fait fige le jeu presque à chaque fois
    FakeHypixel.isSlow = true
    expect("Puis il quitte le serveur", 30) { mc.theWorld == null }
    settings.disconnectAfterGames = 0
}

/** Attend le prochain duel, le laisse se jouer, et vérifie ce que le bot en a fait et en a retenu. */
suspend fun Steps.duel(mode: BotMode, mustLose: Boolean = false): Duel? {
    val name = mode.displayName
    val previous = FakeHypixel.duel
    val before = Stats.session(name)
    val messages = endMessages()
    val hasStarted = expect("$name : le bot trouve une partie", 45) {
        FakeHypixel.duel.let { it != null && it !== previous && it.state != Duel.State.WAITING }
    }
    if (!hasStarted) return null
    val duel = checkNotNull(FakeHypixel.duel)
    Report.check("$name : c'est le bon mode", duel.rules.queue == mode.queueCommand.removePrefix("/play "), duel.rules)

    val trace = Trace("${++played}-${name.lowercase()}")
    val paces = ArrayList<Int>()
    var landed = 0
    var frames = 0
    var ticks = 0
    while (duel.won == null) {
        Bot.match?.let { landed = it.hitsLanded }
        trace.add(duel)
        if (Bot.match != null) paces += Mouse.clicksPerSecond
        frames += Minecraft.getDebugFPS()
        if (++ticks == PHOTO_TICK) Camera.kept = "duel-${name.lowercase()}"
        yield(Unit)
    }
    trace.save()
    val (health, rivalHealth) = duel.healths
    Report.note(
        "$name : ${if (duel.won == true) "gagné" else "perdu"} en ${duel.seconds} s, " +
            "vie restante %.1f contre %.1f, ".format(health, rivalHealth) +
            "${duel.swordHits} coups d'épée (dont ${duel.silentHits} après la canne) contre ${duel.hitsTaken}, " +
            "canne ${duel.rodHits} sur ${duel.rods}, flèches ${duel.arrowHits} sur ${duel.arrows}, " +
            "${duel.pearls} perles, ${duel.potions} potions jetées, ${duel.consumed} consommées, ${frames / ticks} images par seconde"
    )
    // Le jeu n'est pas averti des coups qui suivent la canne
    val visible = duel.swordHits - duel.silentHits
    Report.check("$name : le bot compte bien ses coups", abs(landed - visible) <= 2, "$landed pour lui, $visible pour le serveur")
    if (mustLose) {
        Report.check("$name : le duel truqué est perdu", duel.won == false)
    } else {
        val hits = duel.swordHits + duel.arrowHits
        Report.check("$name : il se bat vraiment", hits >= if (mode == BotMode.SUMO) 1 else 4, "$hits coups qui blessent")
        tools(mode, duel)
    }
    if (mode == BotMode.BOXING) acceleration(paces)

    expect("$name : le résultat est enregistré", 15) { Stats.session(name).games > before.games }
    val after = Stats.session(name)
    val isRight = if (duel.won == true) after.wins == before.wins + 1 else after.losses == before.losses + 1
    Report.check("$name : c'est le bon résultat", isRight, "$before puis $after")
    expect("$name : il envoie son message de fin", 5) { endMessages() == messages + 1 }
    noErrors("pendant $name")
    return duel
}

private fun endMessages() = FakeHypixel.commands.count { it == "/ac gg" }

/** Chaque mode a ses objets, et le bot doit s'en servir. */
private fun tools(mode: BotMode, duel: Duel) = when (mode) {
    BotMode.CLASSIC, BotMode.CLASSIC_V2 -> Report.check("${mode.displayName} : il lance la canne", duel.rods > 0, duel.rods)
    BotMode.OP -> Report.check("OP : il jette ses potions", duel.potions >= 2, duel.potions)
    BotMode.COMBO -> Report.check("Combo : il boit sa potion et mange une pomme", duel.consumed >= 2, duel.consumed)
    BotMode.BOW -> Report.check("Bow : il tire à l'arc et touche", duel.arrowHits > 0, "${duel.arrowHits} sur ${duel.arrows}")
    BotMode.BLITZ -> Report.check("Blitz : il se sert de son arc", duel.arrows > 0, duel.arrows)
    BotMode.SUMO, BotMode.BOXING -> true
}

/** Le faux Hypixel tourne en solo : la cadence doit y monter peu à peu, puis se maintenir. */
private fun acceleration(paces: List<Int>) {
    val attack = paces.dropWhile { it == 0 }.takeWhile { it > 0 }
    val detail = attack.take(12)
    Report.check("Les clics commencent à la cadence de départ", attack.firstOrNull() == Kira.settings.clickStartCPS, detail)
    Report.check("Puis ils atteignent la cadence réglée", paces.any { it in Kira.settings.clicksPerSecond }, detail)
}

/** Choisit le mode, et met le bot en marche avec sa touche s'il ne l'est pas déjà. */
suspend fun Steps.startBot(mode: BotMode) {
    GameMenuHost.chooseMode(mode)
    if (Bot.isRunning) return
    RealInput.press("semicolon")
    expect("La touche « ; » met le bot en marche", 5) { Bot.isRunning }
}

private suspend fun Steps.restartBot() {
    Bot.stop()
    pause(500)
    Bot.start()
}

fun noKeyHeld() {
    val held = Key.values().filter { it.binding.isKeyDown }
    Report.check("Toutes les touches sont relâchées", held.isEmpty(), held)
}
