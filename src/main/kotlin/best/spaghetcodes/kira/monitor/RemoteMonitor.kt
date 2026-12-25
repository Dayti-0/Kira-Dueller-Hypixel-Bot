package best.spaghetcodes.kira.monitor

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.bot.Bot
import best.spaghetcodes.kira.bot.Phase
import best.spaghetcodes.kira.core.KiraLog
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.stats.Stats
import best.spaghetcodes.kira.utils.Background
import best.spaghetcodes.kira.utils.SafeFiles
import com.google.gson.Gson
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent
import net.minecraftforge.fml.common.gameevent.TickEvent
import java.io.File
import java.io.IOException

/**
 * Écrit l'état du bot dans kira/kira_status.json, pour un script ou un écran externe.
 *
 * Le fichier est mis à jour à chaque changement, et au moins toutes les [HEARTBEAT_SECONDS]
 * secondes : un horodatage qui n'avance plus veut dire que le jeu est fermé.
 */
object RemoteMonitor {

    private const val HEARTBEAT_SECONDS = 5L

    // Les noms de ces champs sont ceux du fichier : des scripts les lisent
    private data class Status(
        val botEnabled: Boolean,
        val currentMode: String,
        val phase: String,
        val opponent: Opponent,
        val wins: Int,
        val losses: Int
    )

    private data class Opponent(val name: String?)

    private val gson = Gson()
    private val file by lazy { File(mc.mcDataDir, "kira/kira_status.json") }

    private var lastStatus: Status? = null
    private var lastWriteAt = 0L

    @SubscribeEvent
    fun onClientTick(event: TickEvent.ClientTickEvent) {
        if (event.phase != TickEvent.Phase.END || !Kira.settings.remoteMonitoringEnabled) return
        val status = currentStatus()
        val seconds = System.currentTimeMillis() / 1000
        if (status == lastStatus && seconds - lastWriteAt < HEARTBEAT_SECONDS) return
        lastStatus = status
        lastWriteAt = seconds
        Background.run { write(status, seconds) }
    }

    private fun currentStatus(): Status {
        val session = Stats.session()
        return Status(
            botEnabled = Bot.isRunning,
            currentMode = Bot.mode.displayName,
            phase = when (Bot.phase) {
                Phase.LOBBY -> "LOBBY"
                Phase.WAITING -> "QUEUING"
                Phase.PLAYING -> "IN_GAME"
            },
            opponent = Opponent(Bot.match?.opponentName),
            wins = session.wins,
            losses = session.losses
        )
    }

    private fun write(status: Status, seconds: Long) {
        val json = gson.toJsonTree(status).asJsonObject.apply { addProperty("timestamp", seconds) }
        try {
            SafeFiles.write(file, json.toString())
        } catch (e: IOException) {
            KiraLog.warn("État du bot impossible à écrire", e)
        }
    }
}
