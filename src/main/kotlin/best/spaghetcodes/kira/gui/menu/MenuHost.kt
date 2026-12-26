package best.spaghetcodes.kira.gui.menu

import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.bot.Phase
import best.spaghetcodes.kira.bot.tuning.BowCalibration
import best.spaghetcodes.kira.bot.tuning.Tuner
import best.spaghetcodes.kira.core.HealthCheck
import best.spaghetcodes.kira.core.Settings

/** L'état du bot au moment de l'affichage. */
class BotStatus(
    val isRunning: Boolean,
    val phase: Phase,
    val mode: BotMode,
    val opponent: String?,
    val runningMs: Long
)

/** Ce que le menu montre et commande : le vrai jeu ([GameMenuHost]), ou un exemple dans les tests. */
interface MenuHost {
    val settings: Settings
    val status: BotStatus

    /** Nom de la touche qui met le bot en marche. */
    val toggleKey: String

    val healthChecks: List<HealthCheck>

    /** La visée à l'arc, corrigée d'après les flèches déjà tirées. */
    val bowAim: BowCalibration

    fun tuner(mode: BotMode): Tuner
    fun toggleBot()
    fun chooseMode(mode: BotMode)
    fun openHudEditor()
    fun openFolder()
    fun copyReport()
    fun close()
}
