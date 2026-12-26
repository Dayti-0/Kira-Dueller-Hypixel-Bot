package best.spaghetcodes.kira.gametest

import best.spaghetcodes.kira.BuildInfo
import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.bot.tuning.Learning
import best.spaghetcodes.kira.core.KiraLog
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.stats.Stats
import best.spaghetcodes.kira.utils.tr
import net.minecraft.client.gui.GuiMainMenu
import net.minecraft.server.MinecraftServer
import net.minecraft.world.WorldSettings
import net.minecraft.world.WorldType
import net.minecraftforge.fml.common.Loader
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent
import net.minecraftforge.fml.common.gameevent.TickEvent
import net.minecraftforge.fml.common.network.handshake.FMLHandshakeMessage
import org.lwjgl.opengl.GL11
import java.io.File

/** L'essai lui-même : ce qu'un joueur ferait avec Kira, du chargement du jeu jusqu'à l'arrêt automatique. */
object Scenario {

    private class Chapter(val title: String, val play: suspend Steps.() -> Unit)

    /** Ce qui peut se vérifier séparément : en ligne, chaque partie a son propre Minecraft, et toutes tournent en même temps. */
    private val parts = mapOf(
        "menu" to listOf(
            Chapter("Menu, avec un vrai clavier et une vraie souris") { menu() },
            Chapter("Affichage en jeu") { hud() },
            Chapter("Commandes") { commands() }
        ),
        "epee" to listOf(Chapter("Épée comme en 1.7") { oldSword() }),
        "duels-1" to listOf(Chapter("Un duel par mode") { duels(BotMode.CLASSIC, BotMode.CLASSIC_V2, BotMode.OP, BotMode.COMBO) }),
        "duels-2" to listOf(Chapter("Un duel par mode") { duels(BotMode.SUMO, BotMode.BOXING, BotMode.BOW, BotMode.BLITZ) }),
        "situations-1" to listOf(
            Chapter("Marches à sauter") { steps() },
            Chapter("Flèches à esquiver") { arrowsToDodge() }
        ),
        "situations-2" to listOf(
            Chapter("Adversaire qui fuit") { taunts() },
            Chapter("Feu au sol") { fire() }
        ),
        "arc" to listOf(
            Chapter("Mesure des flèches") { arrowMeasures() },
            Chapter("Bow de loin") { bowFromAfar() },
            Chapter("Bow derrière un mur") { bowAroundWall() }
        ),
        "options" to listOf(
            Chapter("Caméra cinématique") { cinematicCamera() },
            Chapter("Options des duels") { duelOptions() },
            Chapter("Recherche d'une partie") { askAgain() },
            Chapter("Partie jouée à la main") { ownGame() }
        ),
        // Ces trois parties quittent le monde du faux Hypixel : à garder en dernier
        "enchainement" to listOf(
            Chapter("Enchaînement des parties") { queue() },
            Chapter("Arrêt automatique") { autoStop() }
        ),
        "reconnexion" to listOf(Chapter("Reconnexion") { reconnection() }),
        "limites" to listOf(Chapter("Limites de défaites et de temps") { limits() })
    )

    /** La partie demandée au lancement, ou toutes à la suite. */
    private val chapters = ArrayDeque(
        listOf(Chapter("Chargement du jeu") { loading() }) +
            (parts[System.getProperty("kira.essai")] ?: parts.values.flatten()) +
            Chapter("Bilan") { summary() }
    )

    private var current: Iterator<Unit>? = null
    private var isFinished = false

    @SubscribeEvent
    fun onClientTick(event: TickEvent.ClientTickEvent) {
        if (event.phase != TickEvent.Phase.END || isFinished) return
        try {
            val steps = current
            if (steps != null && steps.hasNext()) return steps.next()
            val chapter = chapters.removeFirstOrNull() ?: return finish()
            Report.title(chapter.title)
            current = iterator(chapter.play)
        } catch (e: Throwable) {
            Report.error("Étape interrompue", e)
            current = null
        }
    }

    private fun finish() {
        isFinished = true
        // De quoi comprendre un échec sans avoir vu le jeu
        if (Report.hasFailures) KiraLog.recent().forEach { Report.note("%tT %s %s".format(it.time, it.level, it.message)) }
        Report.finish()
        mc.shutdown()
    }

    private suspend fun Steps.loading() {
        expect("Le jeu arrive à son menu principal", 60) { mc.currentScreen is GuiMainMenu }
        val mods = Loader.instance().activeModList
        Report.note("Mods chargés : ${mods.joinToString { "${it.modId} ${it.version}" }}")
        Report.note("Java ${System.getProperty("java.version")}, carte graphique : ${GL11.glGetString(GL11.GL_RENDERER)}")
        Report.check("Forge a chargé Kira ${BuildInfo.VERSION}", mods.any { it.modId == Kira.MOD_ID && it.version == BuildInfo.VERSION })
        Report.check("Les textes français sont chargés", tr("kira.page.home") == "Accueil", tr("kira.page.home"))
        val handshake = FMLHandshakeMessage.ModList::class.java.declaredMethods.map { it.name }
        Report.check("Le mixin de Kira est appliqué", handshake.any { "removeMod" in it })
        expect("kira.toml est créé", 5) { File(Kira.folder, "kira.toml").length() > 0 }
        // Le temps de choisir le mode suivant avant que le bot ne relance le même
        Kira.settings.requeueDelayMs = 3000
        Kira.settings.requeueDelayAfterLossMs = 3000

        val world = WorldSettings(1L, WorldSettings.GameType.SURVIVAL, false, false, WorldType.FLAT)
        world.setWorldName("3;minecraft:bedrock,2*minecraft:dirt,minecraft:grass;1;")
        mc.launchIntegratedServer("essai", "essai", world)
        expect("Le joueur entre dans un monde", 120) { mc.thePlayer != null && mc.theWorld != null && mc.currentScreen == null }
        val server = MinecraftServer.getServer()
        server.addScheduledTask {
            val lobby = server.worldServerForDimension(0)
            lobby.gameRules.setOrCreateGameRule("doMobSpawning", "false")
            lobby.gameRules.setOrCreateGameRule("doDaylightCycle", "false")
            lobby.worldTime = NOON
        }
        pause(3000)
        noErrors("pendant le chargement")
    }

    private suspend fun Steps.summary() {
        pause(1000)
        val games = Stats.session().games
        if (games > 0) {
            val history = File(Kira.folder, "history.csv").readLines()
            Report.check("L'historique contient toutes les parties", history.count { it.isNotBlank() } >= games, "${history.size} lignes")
        }
        val learned = BotMode.values().sumOf { Learning.of(it).games }
        Report.check("L'apprentissage a retenu toutes les parties", learned == games, "$learned sur $games")
        Report.note("Dessin du menu : ${Camera.menuTimer}")
        Report.note("Dessin de l'affichage en jeu : ${Camera.hudTimer}")
        noErrors("de tout l'essai")
    }

    private const val NOON = 6000L
}
