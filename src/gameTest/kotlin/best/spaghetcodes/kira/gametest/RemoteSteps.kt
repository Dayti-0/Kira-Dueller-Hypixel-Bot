package best.spaghetcodes.kira.gametest

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.bot.Bot
import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.bot.Phase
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
    Reconnector.quit()
    val server = RemoteServer()
    server.open()
    outage(server)
    ban(server)
    restart(server)
    departure(server)
    server.close()
    noErrors("pendant les reconnexions")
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
    hypixel.open()
    restartDuringDuel(server, hypixel)
    hypixel.close()
}

private suspend fun Steps.restartDuringDuel(server: RemoteServer, hypixel: RemoteServer) {
    Kira.settings.disconnectAfterGames = 2
    startDuel(server)
    server.announceRestart()
    pause(3000)
    Report.check("Prévenu d'un redémarrage en plein duel, il reste", isInside && hypixel.logins == 1)
    server.endDuel()
    expect("Le duel fini, il change de serveur", 10) { isInside && hypixel.logins == 2 }
    startDuel(hypixel)
    hypixel.endDuel()
    expect("Ce duel a compté : le bot s'arrête après deux parties", 10) { !Bot.isRunning && wasTold("kira.msg.autoStop.games") }
    expect("Et il quitte le serveur", 30) { mc.theWorld == null }
    Kira.settings.disconnectAfterGames = 0
}

/** Un duel réduit aux lignes du chat : il n'y a personne en face. */
private suspend fun Steps.startDuel(server: RemoteServer) {
    server.say("Opponent: $RIVAL")
    expect("Un duel commence", 10) { Bot.phase == Phase.PLAYING }
}

private fun RemoteServer.endDuel() {
    say("Classic Duel - 00:03")
    say("${mc.thePlayer.name} WINNER! $RIVAL")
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
