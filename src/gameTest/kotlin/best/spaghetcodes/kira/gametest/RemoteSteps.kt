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
import net.minecraft.client.multiplayer.ServerData
import net.minecraftforge.fml.client.FMLClientHandler

/** Le bot doit revenir après une coupure, mais ni après un bannissement ni quand le joueur s'en va. */
suspend fun Steps.reconnection() {
    Reconnector.quit()
    val server = RemoteServer()
    server.open()
    join(server)
    startBot(BotMode.CLASSIC)
    expect("Le bot y cherche une partie", 10) { server.requests == 1 }

    server.cut()
    expect("La connexion est coupée", 10) { mc.currentScreen is GuiDisconnected }
    expect("Le bot se reconnecte tout seul", 20) { isInside && server.logins == 2 }
    expect("Et cherche de nouveau une partie", 15) { server.requests == 2 }

    server.close()
    expect("Le serveur s'arrête", 10) { mc.currentScreen is GuiDisconnected }
    pause(35_000)
    Report.check("Un premier essai a échoué", KiraLog.recent().count { "Reconnexion à" in it.message } == 2 && !isInside)
    server.open()
    expect("Le bot revient quand le serveur redémarre", 70) { isInside && server.logins == 3 }
    noErrors("pendant les reconnexions")

    server.kick("You are temporarily banned for 29d 23h 59m 59s from this server!")
    expect("Banni, le bot s'arrête", 10) { !Bot.isRunning && wasTold("kira.msg.banned") }

    join(server)
    startBot(BotMode.CLASSIC)
    RealInput.press("Escape")
    expect("Échap ouvre le menu du jeu", 5) { mc.currentScreen is GuiIngameMenu }
    val screen = ScaledResolution(mc)
    RealInput.click(screen.scaledWidth / 2 * screen.scaleFactor, (screen.scaledHeight / 4 + DISCONNECT_BUTTON) * screen.scaleFactor)
    expect("Le joueur s'en va : le bot s'arrête", 10) { mc.theWorld == null && !Bot.isRunning && wasTold("kira.msg.leftServer") }
    pause(10_000)
    Report.check("Et il ne revient pas", server.logins == 4 && mc.theWorld == null, "${server.logins} connexions")
    server.close()
    noErrors("après les reconnexions")
}

/** Du quart de la hauteur de l'écran au milieu du bouton « Se déconnecter ». */
private const val DISCONNECT_BUTTON = 114

private val isInside: Boolean
    get() = mc.theWorld != null && mc.thePlayer != null && mc.currentScreen == null

private suspend fun Steps.join(server: RemoteServer) {
    val logins = server.logins
    val fml = FMLClientHandler.instance()
    fml.setupServerList()
    fml.connectToServer(mc.currentScreen, ServerData("Essai", server.address, false))
    expect("Le joueur rejoint un serveur distant", 30) { isInside && server.logins == logins + 1 }
}

private fun wasTold(key: String) = KiraLog.recent().any { tr(key) in it.message }
