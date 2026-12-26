package best.spaghetcodes.kira.gametest

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.bot.Bot
import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.bot.Phase
import best.spaghetcodes.kira.bot.control.AutoStop
import best.spaghetcodes.kira.bot.control.Reconnector
import best.spaghetcodes.kira.core.KiraLog
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.utils.tr
import net.minecraft.client.gui.GuiDisconnected
import net.minecraft.client.gui.GuiIngameMenu
import net.minecraft.client.gui.ScaledResolution
import net.minecraft.client.multiplayer.ServerAddress
import net.minecraft.client.multiplayer.ServerData
import net.minecraftforge.fml.client.FMLClientHandler
import java.net.InetAddress

/** Le bot doit revenir après une coupure, mais ni après un bannissement ni quand le joueur s'en va. */
suspend fun Steps.reconnection() {
    leaveOwnWorld()
    val server = RemoteServer()
    server.open()
    outage(server)
    ban(server)
    restart(server)
    departure(server)
    server.close()
    noErrors("pendant les reconnexions")
}

/** Les limites qu'il serait trop long d'atteindre avec de vrais duels. */
suspend fun Steps.limits() {
    leaveOwnWorld()
    val server = RemoteServer()
    server.open()
    losingStreak(server)
    timeLimit(server)
    server.close()
    noErrors("pendant les arrêts automatiques")
}

/** Quitte le monde du faux Hypixel, si une autre partie ne l'a pas déjà fait. */
private suspend fun Steps.leaveOwnWorld() {
    FakeHypixel.isClosing = true
    expect("Quitter un monde solo ne fige pas le jeu", 15) { mc.theWorld == null }
}

private suspend fun Steps.outage(server: RemoteServer) {
    join(server)
    expect("Le bot y cherche une partie", 10) { server.requests == 1 }
    server.close()
    expect("Le serveur s'arrête sans prévenir", 10) { mc.currentScreen is GuiDisconnected }
    expect("Le bot essaie de revenir", 10) { KiraLog.recent().any { "Reconnexion à" in it.message } }
    pause(3000)
    server.open()
    expect("Il insiste jusqu'au retour du serveur", 45) { isInside && server.logins == 2 }
    expect("Et cherche de nouveau une partie", 15) { server.requests == 2 }
}

private suspend fun Steps.ban(server: RemoteServer) {
    server.kick("You are temporarily banned for 29d 23h 59m 59s from this server!")
    expect("Banni, il s'arrête", 10) { !Bot.isRunning && wasTold("kira.msg.banned") }
}

/** Hypixel prévient avant de redémarrer un de ses serveurs, et donne l'adresse où revenir. */
private suspend fun Steps.restart(server: RemoteServer) {
    val address = ServerAddress.fromString("mc.hypixel.net")
    val isOurs = InetAddress.getByName(address.ip).isLoopbackAddress
    if (!Report.check("L'adresse d'Hypixel mène à l'essai", isOurs, "${address.ip}, port ${address.port}")) return
    val hypixel = RemoteServer(address.port)
    hypixel.open()

    join(server)
    val logins = server.logins
    server.announceRestart()
    expect("Prévenu d'un redémarrage, il change aussitôt de serveur", 10) { isInside && hypixel.logins == 1 }
    expect("Et y cherche une partie", 15) { hypixel.requests == 1 }
    hypixel.close()
    expect("Coupé à nouveau, il revient à l'adresse choisie par le joueur", 45) { isInside && server.logins == logins + 1 }
    Bot.stop()
    Reconnector.quit()

    hypixel.open()
    restartDuringDuel(server, hypixel)
    hypixel.close()
}

private suspend fun Steps.restartDuringDuel(server: RemoteServer, hypixel: RemoteServer) {
    Kira.settings.disconnectAfterGames = 2
    join(server)
    server.startDuel()
    server.announceRestart()
    pause(3000)
    Report.check("Prévenu d'un redémarrage en plein duel, il reste", Bot.phase == Phase.PLAYING && hypixel.logins == 1)
    server.endDuel(isWon = true)
    expect("Le duel fini, il change de serveur", 10) { isInside && hypixel.logins == 2 }
    playDuel(hypixel, isWon = true)
    expect("Ce duel a compté : le bot s'arrête après deux parties", 5) { !Bot.isRunning && wasTold("kira.msg.autoStop.games") }
    expect("Et il quitte le serveur", 30) { mc.theWorld == null }
    Kira.settings.disconnectAfterGames = 0
}

private suspend fun Steps.losingStreak(server: RemoteServer) {
    Kira.settings.antiBug = true
    join(server)
    repeat(AutoStop.MAX_LOSSES_IN_A_ROW - 1) { playDuel(server, isWon = false) }
    Report.check("Une défaite de moins que la limite ne l'arrête pas", Bot.isRunning)
    playDuel(server, isWon = false)
    expect("La dernière défaite l'arrête", 5) { !Bot.isRunning && wasTold("kira.msg.autoStop.losses") }
    expect("Et il quitte le serveur", 30) { mc.theWorld == null }
    Kira.settings.antiBug = false
}

private suspend fun Steps.timeLimit(server: RemoteServer) {
    Kira.settings.disconnectAfterMinutes = 1
    join(server)
    val since = System.currentTimeMillis()
    expect("Le temps choisi est écoulé : le bot s'arrête", 75) { !Bot.isRunning && wasTold("kira.msg.autoStop.minutes") }
    val seconds = (System.currentTimeMillis() - since) / 1000f
    Report.check("Il a tenu une minute", seconds in 58f..62f, "%.1f s".format(seconds))
    expect("Et il quitte le serveur", 30) { mc.theWorld == null }
    Kira.settings.disconnectAfterMinutes = 0
}

/** Un duel réduit aux lignes du chat : il n'y a personne en face. */
private suspend fun Steps.playDuel(server: RemoteServer, isWon: Boolean) {
    server.startDuel()
    pause(300)
    server.endDuel(isWon)
    pause(300)
}

private fun RemoteServer.startDuel() = say("Opponent: $RIVAL")

private fun RemoteServer.endDuel(isWon: Boolean) {
    val me = mc.thePlayer.name
    say("Classic Duel - 00:03")
    say(if (isWon) "$me WINNER! $RIVAL" else "$RIVAL WINNER! $me")
    say("45% - Melee Accuracy - 38%")
}

private fun RemoteServer.announceRestart() = say("This proxy is restarting soon! Please reconnect to mc.hypixel.net")

private suspend fun Steps.departure(server: RemoteServer) {
    join(server)
    val logins = server.logins
    RealInput.press("Escape")
    expect("Échap ouvre le menu du jeu", 5) { mc.currentScreen is GuiIngameMenu }
    val screen = ScaledResolution(mc)
    RealInput.click(screen.scaledWidth / 2 * screen.scaleFactor, (screen.scaledHeight / 4 + DISCONNECT_BUTTON) * screen.scaleFactor)
    expect("Le joueur s'en va : le bot s'arrête", 10) { mc.theWorld == null && !Bot.isRunning && wasTold("kira.msg.leftServer") }
    pause(10_000)
    Report.check("Et il ne revient pas", server.logins == logins && mc.theWorld == null)
}

/** Rejoint [server] comme depuis la liste des serveurs, puis met le bot en marche. */
private suspend fun Steps.join(server: RemoteServer) {
    val logins = server.logins
    val fml = FMLClientHandler.instance()
    fml.setupServerList()
    fml.connectToServer(mc.currentScreen, ServerData("Essai", server.address, false))
    expect("Le joueur rejoint un serveur distant", 30) { isInside && server.logins == logins + 1 }
    startBot(BotMode.CLASSIC)
}

private const val RIVAL = "Rival"

/** Du quart de la hauteur de l'écran au milieu du bouton « Se déconnecter ». */
private const val DISCONNECT_BUTTON = 114

private val isInside: Boolean
    get() = mc.theWorld != null && mc.thePlayer != null && mc.currentScreen == null

private fun wasTold(key: String) = KiraLog.recent().any { tr(key) in it.message }
