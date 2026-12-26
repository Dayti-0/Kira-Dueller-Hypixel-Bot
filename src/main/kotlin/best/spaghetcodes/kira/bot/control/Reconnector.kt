package best.spaghetcodes.kira.bot.control

import best.spaghetcodes.kira.core.KiraLog
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.utils.Clock
import best.spaghetcodes.kira.utils.RandomUtils
import best.spaghetcodes.kira.utils.Task
import best.spaghetcodes.kira.utils.Tasks
import net.minecraft.client.gui.GuiDisconnected
import net.minecraft.client.gui.GuiMainMenu
import net.minecraft.client.gui.GuiMultiplayer
import net.minecraft.client.gui.GuiScreen
import net.minecraft.client.multiplayer.GuiConnecting
import net.minecraft.client.multiplayer.ServerData
import net.minecraft.util.IChatComponent
import net.minecraftforge.fml.client.FMLClientHandler

/**
 * Se reconnecte au serveur sur lequel jouait le joueur quand la connexion est perdue.
 *
 * Si c'est le joueur qui est parti, ou si le compte est banni, [onGiveUp] est appelé à la place.
 */
class Reconnector(private val onGiveUp: (messageKey: String) -> Unit) {

    private val plan = ReconnectPlan(RandomUtils::randomIntInRange)
    private var attempt: Task? = null

    private var server: String? = null
    private var connectedAt = 0L

    /** Adresse donnée par Hypixel quand un de ses serveurs redémarre. */
    private var restartAddress: String? = null

    /** Le bot vient de couper la connexion lui-même. */
    private var quitOnPurpose = false

    /** Un redémarrage a été annoncé : il faudra se reconnecter dès que possible. */
    val isRestartPending: Boolean
        get() = restartAddress != null

    fun onConnected(isLocal: Boolean) {
        // L'adresse donnée pour un redémarrage est provisoire : on garde celle choisie par le joueur
        if (restartAddress == null || isLocal) server = if (isLocal) null else mc.currentServerData?.serverIP
        connectedAt = Clock.now()
        cancel()
    }

    /** Le bot s'arrête : la prochaine fois, tout repart de zéro. */
    fun reset() {
        cancel()
        plan.reset()
    }

    private fun cancel() {
        attempt?.cancel()
        attempt = null
        restartAddress = null
        quitOnPurpose = false
    }

    /** Hypixel annonce un redémarrage. Faux si c'était déjà connu. */
    fun onServerRestart(address: String): Boolean {
        if (restartAddress != null) return false
        restartAddress = address
        return true
    }

    /** Quitte le serveur pour s'y reconnecter tout de suite après. */
    fun restartConnection() {
        quitOnPurpose = true
        quit()
    }

    /** À appeler une fois revenu au menu, quand Minecraft a affiché l'écran qui explique le départ. */
    fun onDisconnected() {
        if (attempt != null) return
        // Un serveur qui renvoie aussitôt le joueur ne doit pas remettre le compteur d'essais à zéro
        if (Clock.now() - connectedAt > STABLE_CONNECTION_MS) plan.reset()
        val screen = mc.currentScreen
        when {
            server == null -> {}
            quitOnPurpose -> tryAgain()
            screen !is GuiDisconnected -> onGiveUp("kira.msg.leftServer")
            else -> {
                val reason = reasonOf(screen)
                KiraLog.info("Connexion perdue : $reason")
                if (ReconnectPlan.isBan(reason)) onGiveUp("kira.msg.banned") else tryAgain()
            }
        }
        quitOnPurpose = false
    }

    private fun tryAgain() {
        val delay = plan.nextDelayMs(serverRestart = restartAddress != null)
        if (delay == null) {
            KiraLog.warn("Reconnexion abandonnée après ${ReconnectPlan.MAX_ATTEMPTS} essais")
            onGiveUp("kira.msg.reconnectFailed")
            return
        }
        attempt = Tasks.session.after(delay) {
            if (mc.theWorld == null && mc.currentScreen !is GuiConnecting) connect()
            tryAgain()
        }
    }

    private fun connect() {
        val address = restartAddress ?: server ?: return
        KiraLog.info("Reconnexion à $address (essai ${plan.attempts})")
        val parent: GuiScreen = GuiMultiplayer(GuiMainMenu())
        val fml = FMLClientHandler.instance()
        fml.setupServerList()
        fml.connectToServer(parent, ServerData("Kira", address, false))
    }

    /** Le texte affiché à l'écran. Minecraft le garde dans un champ privé, le seul de ce type. */
    private fun reasonOf(screen: GuiDisconnected): String = try {
        val field = GuiDisconnected::class.java.declaredFields.first { it.type == IChatComponent::class.java }
        field.isAccessible = true
        (field.get(screen) as IChatComponent?)?.unformattedText.orEmpty()
    } catch (e: Exception) {
        KiraLog.warn("Motif de déconnexion illisible", e)
        ""
    }

    companion object {
        private const val STABLE_CONNECTION_MS = 60_000L

        fun quit() {
            val world = mc.theWorld ?: return
            // Dans son propre monde, le jeu arrête aussi son serveur interne, et attend sa réponse. Si la connexion est
            // coupée avant, ce serveur peut s'arrêter de lui-même sans répondre : le jeu reste figé pour toujours
            val isLocal = mc.isIntegratedServerRunning
            if (!isLocal) world.sendQuittingDisconnectingPacket()
            mc.loadWorld(null)
            if (isLocal) world.sendQuittingDisconnectingPacket()
            mc.displayGuiScreen(GuiMultiplayer(GuiMainMenu()))
        }
    }
}
