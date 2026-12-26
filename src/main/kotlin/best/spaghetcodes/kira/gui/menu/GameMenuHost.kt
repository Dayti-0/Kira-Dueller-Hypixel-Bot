package best.spaghetcodes.kira.gui.menu

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.bot.Bot
import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.bot.tuning.Learning
import best.spaghetcodes.kira.core.Diagnostics
import best.spaghetcodes.kira.core.HealthCheck
import best.spaghetcodes.kira.core.KeyBindings
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.gui.Screens
import best.spaghetcodes.kira.utils.Background
import best.spaghetcodes.kira.utils.Clock
import net.minecraft.client.gui.GuiScreen
import net.minecraft.client.settings.GameSettings
import net.minecraft.util.Util
import java.awt.Desktop

/** Relie le menu au jeu et au bot. */
object GameMenuHost : MenuHost {

    private const val CHECK_EVERY_MS = 1000L

    override val settings get() = Kira.settings

    override val status
        get() = BotStatus(Bot.isRunning, Bot.phase, Bot.mode, Bot.match?.opponentName, Bot.runningMs)

    override val toggleKey: String
        get() = GameSettings.getKeyDisplayString(KeyBindings.toggleBot.keyCode)

    private var checks = emptyList<HealthCheck>()
    private var checkedAt = 0L

    override val healthChecks: List<HealthCheck>
        get() {
            val now = Clock.now()
            if (now - checkedAt >= CHECK_EVERY_MS) {
                checks = Diagnostics.checks()
                checkedAt = now
            }
            return checks
        }

    override val bowAim get() = Learning.bow

    override fun tuner(mode: BotMode) = Learning.of(mode)

    override fun toggleBot() = Bot.toggle()

    override fun chooseMode(mode: BotMode) {
        Kira.changeMode(mode)
        Bot.onModeChosen()
    }

    override fun openHudEditor() = Screens.openHudEditor()

    override fun openFolder() = Background.run {
        // Sur Mac, la fenêtre de Java et celle du jeu ne s'entendent pas : on passe par le système
        if (Util.getOSType() == Util.EnumOS.OSX) {
            Runtime.getRuntime().exec(arrayOf("/usr/bin/open", Kira.folder.absolutePath))
        } else {
            Desktop.getDesktop().open(Kira.folder)
        }
    }

    override fun copyReport() = GuiScreen.setClipboardString(Diagnostics.report())

    override fun close() = mc.displayGuiScreen(null)
}
