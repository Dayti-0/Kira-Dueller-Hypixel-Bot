package best.spaghetcodes.kira.gametest

import best.spaghetcodes.kira.bot.Bot
import best.spaghetcodes.kira.bot.BotMode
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
    server.say("This proxy is restarting soon! Please reconnect to mc.hypixel.net")
    expect("Prévenu d'un redémarrage, il change aussitôt de serveur", 10) { isInside && hypixel.logins == 1 }
    expect("Et y cherche une partie", 15) { hypixel.requests == 1 }
    hypixel.close()
    expect("Coupé à nouveau, il revient à l'adresse choisie par le joueur", 45) { isInside && server.logins == logins + 1 }
    Bot.stop()
    Reconnector.quit()
}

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

/** Du quart de la hauteur de l'écran au milieu du bouton « Se déconnecter ». */
private const val DISCONNECT_BUTTON = 114

private val isInside: Boolean
    get() = mc.theWorld != null && mc.thePlayer != null && mc.currentScreen == null

private fun wasTold(key: String) = KiraLog.recent().any { tr(key) in it.message }
