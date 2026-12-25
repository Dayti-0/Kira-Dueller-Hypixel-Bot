package best.spaghetcodes.kira.commands

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.bot.Bot
import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.core.Diagnostics
import best.spaghetcodes.kira.gui.Screens
import best.spaghetcodes.kira.stats.Stats
import best.spaghetcodes.kira.utils.Chat
import net.minecraft.client.gui.GuiScreen
import net.minecraft.command.CommandBase
import net.minecraft.command.ICommandSender
import net.minecraft.util.BlockPos

/** /kira : ouvre le menu, ou exécute l'action demandée. */
object KiraCommand : CommandBase() {

    private val actions = listOf("on", "off", "mode", "stats", "hud", "rapport", "aide")

    override fun getCommandName() = "kira"

    override fun getCommandUsage(sender: ICommandSender?) = "/kira [${actions.joinToString("|")}]"

    override fun getRequiredPermissionLevel() = 0

    override fun canCommandSenderUseCommand(sender: ICommandSender?) = true

    override fun processCommand(sender: ICommandSender?, args: Array<String>) {
        when (args.firstOrNull()?.lowercase()) {
            null, "menu" -> Screens.openMenu()
            "on" -> Bot.start()
            "off" -> Bot.stop()
            "toggle" -> Bot.toggle()
            "mode" -> chooseMode(args.getOrNull(1))
            "stats" -> showStats()
            "hud" -> Screens.openHudEditor()
            "rapport", "report" -> {
                GuiScreen.setClipboardString(Diagnostics.report())
                Chat.info("kira.msg.reportCopied", always = true)
            }
            else -> (1..HELP_LINES).forEach { Chat.info("kira.msg.help.$it", always = true) }
        }
    }

    override fun addTabCompletionOptions(sender: ICommandSender?, args: Array<String>, pos: BlockPos?): List<String> {
        val choices = when {
            args.size <= 1 -> actions
            args.size == 2 && args[0].equals("mode", ignoreCase = true) -> BotMode.values().map { it.displayName }
            else -> emptyList()
        }
        return choices.filter { it.startsWith(args.lastOrNull().orEmpty(), ignoreCase = true) }
    }

    private fun chooseMode(name: String?) {
        val mode = name?.let(BotMode::byName)
        if (mode == null) {
            Chat.warn("kira.msg.modes", BotMode.values().joinToString(", ") { it.displayName }, always = true)
            return
        }
        Kira.changeMode(mode)
        Bot.onModeChosen()
        Chat.info("kira.msg.mode", mode.displayName, always = true)
    }

    private fun showStats() {
        val session = Stats.session()
        val total = Stats.total()
        Chat.info("kira.msg.stats.session", session.wins, session.losses, always = true)
        Chat.info("kira.msg.stats.total", total.wins, total.losses, always = true)
    }

    private const val HELP_LINES = 6
}
