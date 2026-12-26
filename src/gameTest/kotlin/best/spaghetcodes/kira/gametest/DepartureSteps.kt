package best.spaghetcodes.kira.gametest

import best.spaghetcodes.kira.bot.control.Reconnector
import best.spaghetcodes.kira.core.mc
import net.minecraft.client.gui.GuiMultiplayer
import java.util.Random

/** Provisoire : quitter son propre monde encore et encore, avec un serveur interne lent. */
suspend fun Steps.departures() {
    val random = Random()
    repeat(40) { turn ->
        if (turn > 0) {
            mc.launchIntegratedServer("essai", "essai", null)
            expect("Retour dans le monde", 60) { mc.thePlayer != null && mc.theWorld != null && mc.currentScreen == null }
        }
        pause(400)
        FakeHypixel.isSlow = true
        pause(150L + random.nextInt(100))
        val server = mc.integratedServer
        val connection = mc.netHandler.networkManager
        val since = System.nanoTime()
        Reconnector.quit()
        val spent = (System.nanoTime() - since) / 1e6
        Report.check("Départ ${turn + 1}", mc.theWorld == null && mc.currentScreen is GuiMultiplayer, "%.0f ms".format(spent))
        expect("Le serveur interne s'arrête, la connexion est coupée", 30) { server.isServerStopped && !connection.isChannelOpen }
        FakeHypixel.isSlow = false
    }
    noErrors("pendant les départs")
}
