package best.spaghetcodes.kira.gametest

import best.spaghetcodes.kira.core.mc
import net.minecraft.client.gui.GuiMultiplayer

/** Provisoire : quitter son propre monde encore et encore, toujours au pire moment. */
suspend fun Steps.departures() {
    repeat(40) { turn ->
        if (turn > 0) {
            mc.launchIntegratedServer("essai", "essai", null)
            expect("Retour dans le monde", 60) { mc.thePlayer != null && mc.theWorld != null && mc.currentScreen == null }
        }
        pause(400)
        val server = mc.integratedServer
        val connection = mc.netHandler.networkManager
        FakeHypixel.isClosing = true
        expect("Départ ${turn + 1}", 15) { mc.theWorld == null && mc.currentScreen is GuiMultiplayer }
        expect("Le serveur interne s'arrête, la connexion est coupée", 30) { server.isServerStopped && !connection.isChannelOpen }
    }
    noErrors("pendant les départs")
}
