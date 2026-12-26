package best.spaghetcodes.kira.gametest

import best.spaghetcodes.kira.BuildInfo
import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.bot.Bot
import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.bot.player.Key
import best.spaghetcodes.kira.bot.tuning.Learning
import best.spaghetcodes.kira.core.KiraLog
import best.spaghetcodes.kira.core.RequeueMode
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.gui.menu.GameMenuHost
import best.spaghetcodes.kira.stats.Stats
import best.spaghetcodes.kira.utils.tr
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiChat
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
import kotlin.math.abs

/** Une étape de l'essai avance d'un pas par tick : elle attend avec `yield`, sans jamais bloquer le jeu. */
private typealias Steps = SequenceScope<Unit>

/** L'essai lui-même : ce qu'un joueur ferait avec Kira, du chargement du jeu jusqu'à l'arrêt automatique. */
object Scenario {

    private class Chapter(val title: String, val play: suspend Steps.() -> Unit)

    /** Ce qui peut se vérifier séparément : en ligne, chaque partie a son propre Minecraft, et toutes tournent en même temps. */
    private val parts = mapOf(
        "menu" to listOf(
            Chapter("Menu, avec un vrai clavier et une vraie souris") { menu() },
            Chapter("Affichage en jeu") { hud() }
        ),
        "duels-1" to listOf(Chapter("Un duel par mode") { duels(BotMode.CLASSIC, BotMode.CLASSIC_V2, BotMode.OP, BotMode.COMBO) }),
        "duels-2" to listOf(Chapter("Un duel par mode") { duels(BotMode.SUMO, BotMode.BOXING, BotMode.BOW, BotMode.BLITZ) }),
        "enchainement" to listOf(
            Chapter("Enchaînement des parties") { queue() },
            Chapter("Arrêt automatique") { autoStop() }
        )
    )

    /** La partie demandée au lancement, ou toutes à la suite. */
    private val chapters = ArrayDeque(
        listOf(Chapter("Chargement du jeu") { loading() }) +
            (parts[System.getProperty("kira.essai")] ?: parts.values.flatten()) +
            Chapter("Bilan") { summary() }
    )

    private var current: Iterator<Unit>? = null
    private var isFinished = false
    private var played = 0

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
        Report.finish()
        mc.shutdown()
    }

    // --- Étapes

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

    private suspend fun Steps.menu() {
        val mirror = MenuMirror()
        val settings = Kira.settings

        mc.displayGuiScreen(GuiChat("/kira"))
        pause(500)
        RealInput.press("Return")
        expect("La commande /kira ouvre le menu", 5) { Camera.menuPage != null }
        pause(800)

        for (page in listOf("combat", "automation", "display", "stats", "learning", "diagnostic", "home")) {
            mirror.click(Camera.menuPage ?: "home", tr("kira.page.$page"))
            expect("Un clic ouvre la page « ${tr("kira.page.$page")} »", 5) { Camera.menuPage == page }
            pause(600)
            compare("menu-$page")
        }

        mirror.click("home", tr("kira.page.combat"))
        pause(400)
        val wasOn = settings.kiraHit
        mirror.click("combat", tr("kira.setting.kiraHit"))
        expect("Un clic change un interrupteur", 5) { settings.kiraHit != wasOn }
        mirror.click("combat", tr("kira.setting.kiraHit"))
        expect("Un second clic le remet", 5) { settings.kiraHit == wasOn }

        for (speed in listOf(23, 14)) {
            mirror.click("combat", "${settings.lookSpeedHorizontal}°")
            pause(200)
            RealInput.type("$speed")
            RealInput.press("Return")
            expect("Une valeur se tape au clavier", 5) { settings.lookSpeedHorizontal == speed }
            expect("Elle est écrite dans kira.toml", 5) { "horizontal_look_speed = $speed" in File(Kira.folder, "kira.toml").readText() }
        }

        RealInput.press("Escape")
        expect("Échap ferme le menu", 5) { mc.currentScreen == null }
        RealInput.press("Shift_R")
        expect("La touche Maj droite ouvre le menu", 5) { Camera.menuPage != null }
        RealInput.press("Shift_R")
        expect("La même touche le referme", 5) { mc.currentScreen == null }
        noErrors("pendant l'utilisation du menu")
    }

    private suspend fun Steps.hud() {
        compare("affichage-en-jeu")
        mc.displayGuiScreen(GuiChat("/kira hud"))
        pause(500)
        RealInput.press("Return")
        expect("/kira hud ouvre l'éditeur de l'affichage", 5) { Camera.isEditingHud }
        pause(500)
        compare("editeur-affichage")
        RealInput.press("Escape")
        expect("Échap ferme l'éditeur", 5) { mc.currentScreen == null }
    }

    private suspend fun Steps.duels(vararg modes: BotMode) {
        startBot(modes.first())
        for (mode in modes) {
            if (Kira.settings.mode != mode) GameMenuHost.chooseMode(mode)
            duel(mode)
        }
    }

    private suspend fun Steps.queue() {
        val settings = Kira.settings
        settings.requeue = RequeueMode.PAPER
        FakeHypixel.isNextRigged = true
        startBot(BotMode.CLASSIC)
        duel(BotMode.CLASSIC, mustLose = true)
        duel(BotMode.CLASSIC)
        Report.check("Le bot relance avec la feuille de papier", "papier" in FakeHypixel.commands)
        settings.requeue = RequeueMode.FAST

        settings.enableModeRotation = true
        settings.modeRotationGames = 1
        settings.rotation = listOf(BotMode.SUMO, BotMode.BOXING)
        restartBot()
        duel(BotMode.SUMO)
        duel(BotMode.BOXING)
        settings.enableModeRotation = false
    }

    private suspend fun Steps.autoStop() {
        val settings = Kira.settings
        settings.disconnectAfterGames = 1
        restartBot()
        duel(settings.mode)
        expect("Le bot s'arrête après une partie", 15) { !Bot.isRunning }
        val held = Key.values().filter { it.binding.isKeyDown }
        Report.check("Toutes les touches sont relâchées", held.isEmpty(), held)
        expect("Il passe par le lobby", 15) { "/l duels" in FakeHypixel.commands }
        expect("Puis il quitte le serveur", 30) { mc.theWorld == null }
        settings.disconnectAfterGames = 0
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

    // --- Un duel

    /** Attend le prochain duel, le laisse se jouer, et vérifie ce que le bot en a fait et en a retenu. */
    private suspend fun Steps.duel(mode: BotMode, mustLose: Boolean = false) {
        val name = mode.displayName
        val previous = FakeHypixel.duel
        val before = Stats.session(name)
        val messages = endMessages()
        val hasStarted = expect("$name : le bot trouve une partie", 45) {
            FakeHypixel.duel.let { it != null && it !== previous && it.state != Duel.State.WAITING }
        }
        if (!hasStarted) return
        val duel = checkNotNull(FakeHypixel.duel)
        Report.check("$name : c'est le bon mode", duel.rules.queue == mode.queueCommand.removePrefix("/play "), duel.rules)

        val trace = Trace("${++played}-${name.lowercase()}")
        var landed = 0
        var frames = 0
        var ticks = 0
        while (duel.won == null) {
            Bot.match?.let { landed = it.hitsLanded }
            trace.add(duel)
            frames += Minecraft.getDebugFPS()
            if (++ticks == PHOTO_TICK) Camera.kept = "duel-${name.lowercase()}"
            yield(Unit)
        }
        trace.save()
        val (health, rivalHealth) = duel.healths
        Report.note(
            "$name : ${if (duel.won == true) "gagné" else "perdu"} en ${duel.seconds} s, " +
                "vie restante %.1f contre %.1f, ".format(health, rivalHealth) +
                "${duel.swordHits} coups d'épée (dont ${duel.silentHits} après la canne) contre ${duel.hitsTaken}, " +
                "canne ${duel.rodHits} sur ${duel.rods}, flèches ${duel.arrowHits} sur ${duel.arrows}, " +
                "${duel.pearls} perles, ${duel.potions} potions jetées, ${duel.consumed} consommées, ${frames / ticks} images par seconde"
        )
        // Le jeu n'est pas averti des coups qui suivent la canne
        val visible = duel.swordHits - duel.silentHits
        Report.check("$name : le bot compte bien ses coups", abs(landed - visible) <= 2, "$landed pour lui, $visible pour le serveur")
        if (mustLose) {
            Report.check("$name : le duel truqué est perdu", duel.won == false)
        } else {
            val hits = duel.swordHits + duel.arrowHits
            Report.check("$name : il se bat vraiment", hits >= if (mode == BotMode.SUMO) 1 else 4, "$hits coups qui blessent")
            tools(mode, duel)
        }

        expect("$name : le résultat est enregistré", 15) { Stats.session(name).games > before.games }
        val after = Stats.session(name)
        val isRight = if (duel.won == true) after.wins == before.wins + 1 else after.losses == before.losses + 1
        Report.check("$name : c'est le bon résultat", isRight, "$before puis $after")
        expect("$name : il envoie son message de fin", 5) { endMessages() == messages + 1 }
        noErrors("pendant $name")
    }

    private fun endMessages() = FakeHypixel.commands.count { it == "/ac gg" }

    /** Chaque mode a ses objets, et le bot doit s'en servir. */
    private fun tools(mode: BotMode, duel: Duel) = when (mode) {
        BotMode.CLASSIC, BotMode.CLASSIC_V2 -> Report.check("${mode.displayName} : il lance la canne", duel.rods > 0, duel.rods)
        BotMode.OP -> Report.check("OP : il jette ses potions", duel.potions >= 2, duel.potions)
        BotMode.COMBO -> Report.check("Combo : il boit sa potion et mange une pomme", duel.consumed >= 2, duel.consumed)
        BotMode.BOW -> Report.check("Bow : il tire à l'arc et touche", duel.arrowHits > 0, "${duel.arrowHits} sur ${duel.arrows}")
        BotMode.BLITZ -> Report.check("Blitz : il se sert de son arc", duel.arrows > 0, duel.arrows)
        BotMode.SUMO, BotMode.BOXING -> true
    }

    // --- Outils

    /** Choisit le mode, et met le bot en marche avec sa touche s'il ne l'est pas déjà. */
    private suspend fun Steps.startBot(mode: BotMode) {
        GameMenuHost.chooseMode(mode)
        if (Bot.isRunning) return
        RealInput.press("semicolon")
        expect("La touche « ; » met le bot en marche", 5) { Bot.isRunning }
    }

    private suspend fun Steps.restartBot() {
        Bot.stop()
        pause(500)
        Bot.start()
    }

    private suspend fun Steps.compare(name: String) {
        Camera.compared = name
        expect("Image « $name » prise", 10) { Camera.compared == null }
    }

    private suspend fun Steps.pause(ms: Long) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) yield(Unit)
    }

    private suspend fun Steps.expect(what: String, seconds: Int, condition: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + seconds * 1000L
        while (!condition()) {
            if (System.currentTimeMillis() > end) return Report.check(what, false, "toujours pas après $seconds s")
            yield(Unit)
        }
        return Report.check(what, true)
    }

    private var knownErrors = 0

    /** Kira note lui-même ses erreurs : il ne doit pas y en avoir de nouvelle. */
    private fun noErrors(moment: String) {
        val count = KiraLog.errorCount - knownErrors
        knownErrors = KiraLog.errorCount
        val last = KiraLog.recent().lastOrNull { it.level == KiraLog.Level.ERROR }?.message
        Report.check("Aucune erreur de Kira $moment", count == 0, if (count == 0) null else "$count, dont : $last")
    }

    private const val NOON = 6000L
    private const val PHOTO_TICK = 120
}
