package best.spaghetcodes.kira.gametest

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.bot.Bot
import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.bot.Phase
import best.spaghetcodes.kira.core.HitBlockMode
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.gametest.FakeHypixel.Trouble
import best.spaghetcodes.kira.stats.Stats
import net.minecraft.client.renderer.ActiveRenderInfo
import net.minecraft.util.Vec3
import java.io.File
import kotlin.math.abs

suspend fun Steps.cinematicCamera() {
    val view = mc.gameSettings.thirdPersonView
    Kira.settings.cinematicCamera = true
    expect("Elle recule d'une douzaine de blocs", 5) { cameraOffset().lengthVector() in 10.0..14.0 }
    val offset = cameraOffset()
    val look = mc.thePlayer.lookVec
    val ahead = offset.xCoord * look.xCoord + offset.zCoord * look.zCoord
    Report.check("Elle filme le joueur de côté", abs(ahead) < 1, "%.2f blocs devant lui".format(ahead))
    Camera.kept = "camera-cinematique"
    pause(500)
    Kira.settings.cinematicCamera = false
    expect("Elle rend ensuite sa vue au joueur", 5) { mc.gameSettings.thirdPersonView == view && cameraOffset().lengthVector() < 1 }
}

/** Des yeux du joueur à la caméra dont la carte graphique vient de se servir. */
private fun cameraOffset(): Vec3 {
    val player = mc.thePlayer
    return ActiveRenderInfo.projectViewFromEntity(player, 1.0).subtract(player.getPositionEyes(1f))
}

/** Trois duels avec les options que le joueur peut ajouter, un pour chaque façon de bloquer. */
suspend fun Steps.duelOptions() {
    val settings = Kira.settings
    settings.remoteMonitoringEnabled = true
    settings.sendStartMessage = true
    settings.startMessage = "bonne chance"
    settings.winSneak = true
    settings.hitBlock = true
    settings.hitBlockChance = 100
    settings.hitBlockMinHits = 2
    settings.hitBlockMaxHits = 2

    startBot(BotMode.CLASSIC)
    val duels = HitBlockMode.values().mapNotNull { kind ->
        settings.hitBlockMode = kind.ordinal
        SwordProbe.reset()
        // Un coup sur deux : il en faut plusieurs à la suite, et c'est en Combo qu'il y en a le plus
        duelIn(if (kind == HitBlockMode.HITS) BotMode.COMBO else BotMode.CLASSIC)?.also {
            Report.check("« Hit & Block », réglage $kind : il bloque à l'épée", it.blocks > 0, "${it.blocks} fois pour ${it.swordHits} coups")
            Report.check("Son épée finit ses coups en parant", SwordProbe.blockHitFrames > 0, "visible sur ${SwordProbe.blockHitFrames} images")
        }
    }
    pause(2000)
    Report.check("Il bouge dans la salle d'attente", duels.all { it.wandered > 3 }, duels.map { "%.1f blocs".format(it.wandered) })
    Report.check("Il envoie son message de début", FakeHypixel.commands.count { it == "/ac bonne chance" } == duels.size)
    val victories = duels.filter { it.won == true }
    Report.check("Il fête ses victoires accroupi", victories.isNotEmpty() && victories.all { it.sneaks >= 3 }, victories.map { "${it.sneaks} fois" })
    settings.sendStartMessage = false
    settings.winSneak = false
    settings.hitBlock = false
}

/** Hypixel ne répond pas toujours à une demande, et en refuse parfois. */
suspend fun Steps.askAgain() {
    val settings = Kira.settings
    settings.rqNoGame = 15
    FakeHypixel.troubles += listOf(Trouble.SILENCE, Trouble.REFUSAL)
    val asked = requests()
    expect("Une demande reste sans réponse", 15) { requests() == asked + 1 }
    val since = System.currentTimeMillis()
    expect("Le bot redemande une partie", 30) { requests() == asked + 2 }
    val waited = (System.currentTimeMillis() - since) / 1000f
    Report.check("Il a attendu le temps choisi", waited in 14.5f..18f, "%.1f s pour ${settings.rqNoGame}".format(waited))
    expect("Refusé, il réessaie un peu plus tard", 15) { requests() == asked + 3 }
    expect("Et il trouve une partie", 30) { Bot.phase == Phase.PLAYING }
}

private fun requests() = FakeHypixel.commands.count { it.startsWith("/play") }

/** Le joueur reprend la main en plein combat, puis joue une partie lui-même. */
suspend fun Steps.ownGame() {
    val status = File(mc.mcDataDir, "kira/kira_status.json")
    expect("L'état du bot est écrit pour un autre écran", 10) {
        status.exists() && status.readText().let { "\"IN_GAME\"" in it && "\"botEnabled\":true" in it && Rival.NAME in it }
    }
    RealInput.press("semicolon")
    expect("La touche « ; » l'arrête en plein combat", 5) { !Bot.isRunning }
    noKeyHeld()

    val before = Stats.session()
    FakeHypixel.isNextRigged = true
    say("/play ${Rules.OP.queue}")
    expect("Une partie jouée à la main est comptée à part", 60) { Stats.session(Stats.OWN_GAMES).losses == 1 }
    val game = Stats.recentGames().last()
    Report.check("Elle est notée sous le bon mode", game.mode == BotMode.OP.displayName && !game.byBot, game)
    Report.check("Elle ne compte pas dans les résultats du bot", Stats.session() == before, "$before puis ${Stats.session()}")
    noErrors("pendant une partie jouée à la main")
}
