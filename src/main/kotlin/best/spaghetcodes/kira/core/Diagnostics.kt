package best.spaghetcodes.kira.core

import best.spaghetcodes.kira.BuildInfo
import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.bot.Bot
import best.spaghetcodes.kira.bot.player.Key
import best.spaghetcodes.kira.core.HealthCheck.State.INFO
import best.spaghetcodes.kira.core.HealthCheck.State.OK
import best.spaghetcodes.kira.core.HealthCheck.State.WARNING
import best.spaghetcodes.kira.gui.settings.SettingsCatalog
import best.spaghetcodes.kira.utils.tr
import net.minecraft.client.settings.GameSettings
import net.minecraft.client.settings.KeyBinding
import net.minecraftforge.common.ForgeVersion
import net.minecraftforge.fml.common.Loader
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date

/** Vérifie ce qui empêche le plus souvent le bot de marcher, et rédige un rapport à partager. */
object Diagnostics {

    private const val MEGABYTE = 1024 * 1024
    private const val REPORT_LINES = 80

    fun checks(): List<HealthCheck> = listOf(versions(), gameKeys(), shortcuts(), server(), files(), errors(), memory())

    private fun versions() = HealthCheck(
        OK, tr("kira.check.versions"),
        tr("kira.check.versions.detail", BuildInfo.VERSION, Loader.MC_VERSION, ForgeVersion.getVersion())
    )

    /** Le bot joue avec les touches du jeu : sans touche attribuée, il ne peut pas faire le geste. */
    private fun gameKeys(): HealthCheck {
        val missing = Key.values().filterNot { it.isAssigned }.joinToString(", ") { tr(it.binding.keyDescription) }
        return if (missing.isEmpty()) {
            HealthCheck(OK, tr("kira.check.gameKeys"), tr("kira.check.gameKeys.ok"))
        } else {
            HealthCheck(WARNING, tr("kira.check.gameKeys"), tr("kira.check.gameKeys.missing", missing))
        }
    }

    /** Minecraft ne prévient qu'une seule action par touche : un doublon rend l'une des deux muette. */
    private fun shortcuts(): HealthCheck {
        val title = tr("kira.check.shortcuts")
        val ours = listOf(KeyBindings.toggleBot, KeyBindings.openMenu)
        ours.firstOrNull { it.keyCode == 0 }?.let {
            return HealthCheck(INFO, title, tr("kira.check.shortcuts.none", tr(it.keyDescription)))
        }
        for (shortcut in ours) {
            val other = mc.gameSettings.keyBindings.firstOrNull { it !== shortcut && it.keyCode == shortcut.keyCode } ?: continue
            return HealthCheck(WARNING, title, tr("kira.check.shortcuts.conflict", nameOf(shortcut), tr(other.keyDescription)))
        }
        return HealthCheck(OK, title, tr("kira.check.shortcuts.ok", nameOf(ours[0]), nameOf(ours[1])))
    }

    private fun nameOf(binding: KeyBinding) = GameSettings.getKeyDisplayString(binding.keyCode)

    private fun server(): HealthCheck {
        val title = tr("kira.check.server")
        val address = mc.currentServerData?.serverIP
        return when {
            mc.theWorld == null || address == null -> HealthCheck(INFO, title, tr("kira.check.server.none"))
            address.contains("hypixel.net", ignoreCase = true) -> HealthCheck(OK, title, tr("kira.check.server.hypixel"))
            else -> HealthCheck(INFO, title, tr("kira.check.server.other"))
        }
    }

    private fun files(): HealthCheck {
        val isWritable = Kira.folder.isDirectory && Kira.folder.canWrite()
        return HealthCheck(
            if (isWritable) OK else WARNING, tr("kira.check.files"),
            tr(if (isWritable) "kira.check.files.ok" else "kira.check.files.blocked")
        )
    }

    private fun errors(): HealthCheck {
        val count = KiraLog.errorCount
        val detail = if (count == 0) tr("kira.check.errors.none") else tr("kira.check.errors.some", count)
        return HealthCheck(if (count == 0) OK else WARNING, tr("kira.check.errors"), detail)
    }

    private fun memory(): HealthCheck {
        val runtime = Runtime.getRuntime()
        val used = (runtime.totalMemory() - runtime.freeMemory()) / MEGABYTE
        return HealthCheck(INFO, tr("kira.check.memory"), tr("kira.check.memory.detail", used, runtime.maxMemory() / MEGABYTE))
    }

    /** Tout ce qu'il faut pour comprendre un problème, sans rien de personnel. */
    fun report(): String {
        val hour = SimpleDateFormat("HH:mm:ss")
        return buildString {
            appendLine("Kira ${BuildInfo.VERSION} · ${SimpleDateFormat("yyyy-MM-dd HH:mm").format(Date())}")
            appendLine("Java ${System.getProperty("java.version")}, ${System.getProperty("os.name")} ${System.getProperty("os.arch")}")
            appendLine("Bot : ${if (Bot.isRunning) "en marche" else "arrêté"}, ${Bot.mode.displayName}, ${Bot.phase}")
            appendLine("Mods : ${Loader.instance().activeModList.joinToString(", ") { "${it.modId} ${it.version}" }}")
            appendLine()
            for (check in checks()) appendLine("[${check.state}] ${check.title} : ${check.detail}")
            appendLine()
            appendLine("Réglages modifiés")
            for (setting in SettingsCatalog.all) {
                if (!setting.isDefault(Kira.settings)) appendLine("- ${setting.id} = ${setting.describe(Kira.settings)}")
            }
            appendLine()
            appendLine("Journal")
            for (entry in KiraLog.recent().takeLast(REPORT_LINES)) {
                appendLine("${hour.format(Date(entry.time))} ${entry.level} ${entry.message}")
            }
        }.withoutUserName()
    }

    /** Les chemins de fichiers contiennent souvent le nom de la session Windows. */
    private fun String.withoutUserName(): String {
        val home = System.getProperty("user.home")?.takeIf { it.length > 1 } ?: return this
        return replace(home, "~").replace(File(home).toURI().path.trimEnd('/'), "~")
    }
}
