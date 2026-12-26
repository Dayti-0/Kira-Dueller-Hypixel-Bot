package best.spaghetcodes.kira

import best.spaghetcodes.kira.bot.Bot
import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.commands.KiraCommand
import best.spaghetcodes.kira.core.CameraController
import best.spaghetcodes.kira.core.Config
import best.spaghetcodes.kira.core.DefaultSettings
import best.spaghetcodes.kira.core.KeyBindings
import best.spaghetcodes.kira.core.KiraLog
import best.spaghetcodes.kira.core.OldSword
import best.spaghetcodes.kira.core.Settings
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.gui.hud.Hud
import best.spaghetcodes.kira.gui.settings.SettingsCatalog
import best.spaghetcodes.kira.monitor.RemoteMonitor
import best.spaghetcodes.kira.stats.Stats
import best.spaghetcodes.kira.utils.Background
import net.minecraftforge.client.ClientCommandHandler
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.fml.common.Mod
import net.minecraftforge.fml.common.event.FMLInitializationEvent
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent
import java.io.File

/** Point d'entrée du mod : charge les fichiers, puis branche chaque partie sur les évènements de Forge. */
@Mod(
    modid = Kira.MOD_ID,
    name = Kira.MOD_NAME,
    version = BuildInfo.VERSION,
    clientSideOnly = true,
    acceptedMinecraftVersions = "[1.8.9]"
)
class Kira {

    /** Le jeu prépare les modèles des objets avant `init` : l'épée doit déjà les attendre. */
    @Mod.EventHandler
    @Suppress("UNUSED_PARAMETER")
    fun preInit(event: FMLPreInitializationEvent) = MinecraftForge.EVENT_BUS.register(OldSword)

    @Mod.EventHandler
    @Suppress("UNUSED_PARAMETER")
    fun init(event: FMLInitializationEvent) {
        tunerDir.mkdirs()
        settings = Config(File(folder, "kira.toml")).also(SettingsCatalog::fit)
        Stats.load(folder)

        KeyBindings.register()
        ClientCommandHandler.instance.registerCommand(KiraCommand)
        listOf(Bot, KeyBindings, CameraController, RemoteMonitor, Hud).forEach(MinecraftForge.EVENT_BUS::register)

        Runtime.getRuntime().addShutdownHook(Thread { settings.save(); Background.flush() })
        KiraLog.info("Kira ${BuildInfo.VERSION} prêt, mode ${settings.mode.displayName}")
    }

    companion object {
        const val MOD_ID = "kira"
        const val MOD_NAME = "Kira"

        val folder: File by lazy { File(mc.mcDataDir, "config/Kira") }
        val tunerDir: File by lazy { File(folder, "Tuner") }

        /** Les valeurs d'origine tant que kira.toml n'est pas chargé, et dans les tests. */
        var settings: Settings = DefaultSettings()

        fun changeMode(mode: BotMode) {
            if (settings.mode == mode) return
            settings.mode = mode
            settings.save()
        }
    }
}
