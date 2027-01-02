package best.spaghetcodes.kira.bot

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.bot.MatchFlow.Change
import best.spaghetcodes.kira.bot.bots.playbook
import best.spaghetcodes.kira.bot.chat.ChatEvent
import best.spaghetcodes.kira.bot.chat.ChatParser
import best.spaghetcodes.kira.bot.control.AntiDetection
import best.spaghetcodes.kira.bot.control.AutoStop
import best.spaghetcodes.kira.bot.control.Celebration
import best.spaghetcodes.kira.bot.control.Flair
import best.spaghetcodes.kira.bot.control.HitBlock
import best.spaghetcodes.kira.bot.control.HitDelay
import best.spaghetcodes.kira.bot.control.HitSelect
import best.spaghetcodes.kira.bot.control.KitChoice
import best.spaghetcodes.kira.bot.control.LobbyReturn
import best.spaghetcodes.kira.bot.control.MessageSender
import best.spaghetcodes.kira.bot.control.ModeRotation
import best.spaghetcodes.kira.bot.control.QueueController
import best.spaghetcodes.kira.bot.control.Reconnector
import best.spaghetcodes.kira.bot.control.Taunt
import best.spaghetcodes.kira.bot.features.ArrowWatch
import best.spaghetcodes.kira.bot.features.KitItems
import best.spaghetcodes.kira.bot.features.KitPicker
import best.spaghetcodes.kira.bot.player.Aim
import best.spaghetcodes.kira.bot.player.BorderGuard
import best.spaghetcodes.kira.bot.player.Controls
import best.spaghetcodes.kira.bot.player.Inventory
import best.spaghetcodes.kira.bot.player.Keys
import best.spaghetcodes.kira.bot.player.LobbyMovement
import best.spaghetcodes.kira.bot.player.Mouse
import best.spaghetcodes.kira.bot.player.Movement
import best.spaghetcodes.kira.bot.player.LowCeiling
import best.spaghetcodes.kira.bot.player.RecoilJump
import best.spaghetcodes.kira.bot.player.StepJump
import best.spaghetcodes.kira.bot.player.WaterHop
import best.spaghetcodes.kira.bot.tuning.Learning
import best.spaghetcodes.kira.core.KiraLog
import best.spaghetcodes.kira.core.RequeueMode
import best.spaghetcodes.kira.core.Settings
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.events.PacketBridge
import best.spaghetcodes.kira.monitor.DuelRecorder
import best.spaghetcodes.kira.stats.GameRecord
import best.spaghetcodes.kira.stats.Stats
import best.spaghetcodes.kira.utils.Chat
import best.spaghetcodes.kira.utils.Clock
import best.spaghetcodes.kira.utils.EntityUtils
import best.spaghetcodes.kira.utils.RandomUtils
import best.spaghetcodes.kira.utils.Tasks
import best.spaghetcodes.kira.utils.tr
import net.minecraft.client.entity.EntityPlayerSP
import net.minecraft.client.gui.inventory.GuiChest
import net.minecraft.client.network.NetHandlerPlayClient
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemBow
import net.minecraftforge.client.event.ClientChatReceivedEvent
import net.minecraftforge.event.entity.EntityJoinWorldEvent
import net.minecraftforge.event.entity.player.AttackEntityEvent
import net.minecraftforge.fml.common.eventhandler.EventPriority
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent
import net.minecraftforge.fml.common.gameevent.TickEvent

/**
 * Le bot : le seul endroit qui écoute le jeu pour lui.
 *
 * Il suit la partie en cours ([MatchFlow]), confie le combat à une [Strategy] créée pour elle, et
 * enchaîne : résultat, file d'attente, rotation des modes, reconnexion, arrêt automatique.
 */
object Bot {

    /** Tout ce qui n'existe que le temps d'un combat joué par le bot. */
    private class Fight(val match: Match) {
        private val playbook = match.mode.playbook
        private val trial = if (Kira.settings.enableTuner) Learning.of(match.mode).newTrial() else null

        private val values = trial?.values ?: playbook.params.defaults()

        val strategy = playbook.create(match, values)
        val hitBlock = HitBlock(match, hitDelay)
        val hitSelect = HitSelect(hitDelay, if (match.mode == BotMode.COMBO) HitSelect.COMBO_PROTECTION_MS else HitSelect.PROTECTION_MS)
        val antiDetection = AntiDetection(match)
        val taunt = Taunt()
        val flair = Flair(match)
        val arrowWatch = if (Kira.settings.enableTuner) ArrowWatch(Learning.bow::record) else null
        var opponentFound = false
        var errors = 0

        init {
            DuelRecorder.start(match, values.all)
        }

        fun learn() {
            val won = match.won ?: return
            trial?.finish(won, match.score(won))
        }
    }

    private object QueueGame : QueueController.Game {
        override val phase get() = flow.phase
        override val isRoomFull get() = flow.isRoomFull
        override val mode get() = Kira.settings.mode
        override val settings get() = Kira.settings
        override fun sendCommand(command: String) = Chat.send(command)

        override fun usePaper(): Boolean {
            if (!Inventory.select("paper")) return false
            val first = RandomUtils.randomIntInRange(100, 300)
            Tasks.session.after(first) { Mouse.rightClick(RandomUtils.randomIntInRange(30, 70)) }
            Tasks.session.after(first + RandomUtils.randomIntInRange(170, 370)) {
                Mouse.rightClick(RandomUtils.randomIntInRange(30, 70))
            }
            return true
        }
    }

    private const val NOBODY = -1
    private const val MAX_STRATEGY_ERRORS = 20

    /** Le serveur confirme un coup en un aller-retour, au plus. */
    private const val HIT_ANSWER_MS = 500L

    /** Distance entre l'hameçon et les pieds de celui qu'il accroche, avec un peu de marge pour le retard du jeu. */
    private const val HOOK_DISTANCE = 2.5f
    private const val ACTION_BAR: Byte = 2

    /** Le serveur donne parfois les objets du kit un peu après le début du combat. */
    private const val KIT_TIMEOUT_MS = 4000L

    private val flow = MatchFlow(Clock::now)
    private val queue = QueueController(Tasks.session, Clock::now, QueueGame)
    private val rotation = ModeRotation(Stats::recentGames, Stats::sessionStart, Clock::now)
    private val autoStop = AutoStop(Clock::now)
    /** Ses messages partent même si le bot s'arrête entre-temps, comme après la dernière partie. */
    private val messages = MessageSender(Tasks.client, Clock::now) { Chat.send("/ac $it") }
    private val reconnector = Reconnector(onGiveUp = { stop(it) })
    private val lobbyReturn = LobbyReturn(Tasks.client, Clock::now) {
        KiraLog.info("Retour au lobby")
        Chat.send("/hub")
    }
    private val kitPicker = KitPicker(onDone = ::strollInRoom)
    private val hitDelay = HitDelay()

    /** Temps que met le serveur à répondre à un clic, en millisecondes. Voir [HitDelay]. */
    val serverDelayMs: Long
        get() = hitDelay.ms

    /** Le même temps, ou null tant qu'il n'est pas mesuré. Le ping annoncé par le serveur, lui, peut être faux. */
    val measuredDelayMs: Long?
        get() = hitDelay.measuredMs

    fun onHookSeen(delay: Long) = hitDelay.onHookSeen(delay)
    private val packets = PacketBridge(::onEntityHurt, ::onTitle)

    /** La connexion au serveur : elle ne change pas quand il envoie le joueur dans un autre monde. */
    private var connection: NetHandlerPlayClient? = null
    private var fight: Fight? = null
    private var attackedId = NOBODY
    private var attackedAt = 0L

    private var runningSince = 0L
    private var pastRunningMs = 0L

    var isRunning = false
        private set

    /** Pourquoi le bot s'est arrêté tout seul : la clé d'un texte. Null s'il est en marche, ou arrêté par le joueur. */
    var stopReason: String? = null
        private set

    /** Le duel en cours, que ce soit le bot ou le joueur qui le joue. */
    var match: Match? = null
        private set

    /** Le kit du duel de Blitz en cours ou, dans la salle d'attente, celui que le bot vient de prendre. Null s'il n'en sait rien. */
    val kit: BlitzKit?
        get() = match?.kit ?: kitPicker.picked

    val phase: Phase
        get() = flow.phase

    /** Le mode joué, ou celui qui sera lancé. */
    val mode: BotMode
        get() = fight?.match?.mode ?: Kira.settings.mode

    val isBlocking: Boolean
        get() = fight?.hitBlock?.isActive == true

    /** Temps de marche du bot depuis le lancement du jeu. */
    val runningMs: Long
        get() = pastRunningMs + if (isRunning) Clock.now() - runningSince else 0L

    private val settings: Settings
        get() = Kira.settings

    // --- Marche et arrêt

    fun toggle() = if (isRunning) stop() else start()

    fun start() {
        if (isRunning) return
        isRunning = true
        stopReason = null
        runningSince = Clock.now()
        Keys.enabled = true
        lobbyReturn.cancel()
        autoStop.onBotStarted()
        rotation.reset()
        KiraLog.info("Bot activé, mode ${settings.mode.displayName}")

        when (phase) {
            Phase.PLAYING -> beginFight()
            Phase.WAITING -> { strollInRoom(); pickKit(); queue.request() }
            Phase.LOBBY -> queue.request()
        }
    }

    /** [reason] devient [stopReason] : à donner quand ce n'est pas le joueur qui arrête le bot. */
    fun stop(reason: String? = null) {
        if (!isRunning) return
        // Une partie dont le vainqueur est connu compte, même si le joueur n'attend pas le récapitulatif
        if (match?.won != null) closeMatch(null)
        isRunning = false
        stopReason = reason
        pastRunningMs += Clock.now() - runningSince
        fight?.let { ending ->
            guarded(ending) { ending.strategy.onEnd(null) }
            Learning.bow.save()
            DuelRecorder.finish(null)
        }
        fight = null
        Tasks.session.clear()
        queue.cancel()
        kitPicker.cancel()
        reconnector.reset()
        Celebration.cancel()
        Controls.stopAll()
        mc.thePlayer?.let(Mouse::letGo)
        Keys.enabled = false
        KiraLog.info("Bot arrêté" + if (reason == null) "" else " : ${tr(reason)}")
        if (reason == null && settings.lobbyOnStop && !flow.isFighting) {
            lobbyReturn.start(isInRoom = phase != Phase.LOBBY, isRoomAsked = queue.isRoomAsked)
        }
    }

    /** Le joueur choisit un mode. Un combat en cours se termine avec l'ancien. */
    fun chooseMode(mode: BotMode) {
        settings.choose(mode)
        settings.save()
        rotation.reset()
        if (isRunning && phase != Phase.PLAYING) queue.requestNewMode(RandomUtils.randomIntInRange(300, 500))
    }

    // --- Évènements du jeu

    @SubscribeEvent
    fun onRenderTick(event: TickEvent.RenderTickEvent) {
        if (event.phase == TickEvent.Phase.START) Tasks.runDue()
    }

    @SubscribeEvent
    fun onClientTick(event: TickEvent.ClientTickEvent) {
        Tasks.runDue()
        checkConnection()
        val player = mc.thePlayer ?: return
        val isEndOfTick = event.phase == TickEvent.Phase.END
        if (!isEndOfTick) packets.attach(player)
        flow.onTick()?.let(::onFlowChange)
        updateOpponent(player)
        if (!isRunning) return

        Keys.reapply()
        val fight = fight
        if (!isEndOfTick) {
            if (fight == null) LobbyMovement.pauseBehindMenu() else closeServerMenu(player)
        }
        if (fight != null && isEndOfTick) Inventory.takeBack()
        val opponent = match?.opponent
        if (fight != null && opponent != null && !isEndOfTick) {
            fight.hitBlock.tick(player, opponent, fight.strategy.areHandsFree)
        }
        Mouse.tick(player, opponent, isEndOfTick, fight?.hitSelect?.isUseful(Clock.now(), HitSelect.powerOf(player), player.hurtTime) ?: true)
        if (!Celebration.turn(player)) {
            Aim.tick(player, opponent)
            if (isEndOfTick) LobbyMovement.tick(player)
        }
        if (fight != null) {
            if (opponent != null) {
                fightTick(fight, player, opponent, isEndOfTick)
            } else {
                guarded(fight) { fight.strategy.onSearch(player) }
            }
            if (isEndOfTick) recognizeKit(fight.match, player)
            fight.strategy.avoidFire(player, opponent)
            BorderGuard.tick(player, opponent)
            StepJump.tick(player, opponent) { top -> opponent == null || fight.strategy.mayClimb(player, opponent, top) }
            LowCeiling.tick(player)
            WaterHop.tick(player)
            Movement.keepCourse(player)
            if (!isEndOfTick && opponent != null && settings.recoilJump) RecoilJump.tick(player, opponent)
            if (isEndOfTick) DuelRecorder.tick(player, opponent, fight.strategy::gestures)
        } else if (isEndOfTick) {
            waitTick()
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    fun onChat(event: ClientChatReceivedEvent) {
        if (event.type == ACTION_BAR) return
        val line = ChatParser.parse(event.message.unformattedText) ?: return
        flow.onChat(line)?.let(::onFlowChange)
        when (line) {
            is ChatEvent.Outcome -> onOutcome(line.winner, line.loser)
            is ChatEvent.PlayerMessage -> fight?.antiDetection?.onPlayerMessage(line.author, line.text)
            is ChatEvent.MessageRefused -> messages.onRefused()
            else -> if (isRunning) onServerMessage(line) else lobbyReturn.onChat(line)
        }
    }

    @SubscribeEvent
    fun onAttack(event: AttackEntityEvent) {
        if (event.entity !== mc.thePlayer) return
        attackedId = event.target.entityId
        attackedAt = Clock.now()
        val fight = fight ?: return
        val opponent = fight.match.opponent ?: return
        if (event.target !== opponent) return
        hitDelay.onClick(attackedAt)
        DuelRecorder.note("frappe")
        val losesSprint = fight.hitSelect.onClick(attackedAt, HitSelect.powerOf(mc.thePlayer))
        fight.hitBlock.onAttack(mc.thePlayer, opponent)
        if (losesSprint && !fight.hitBlock.hasResetSprint) guarded(fight) { fight.strategy.onSprintLost() }
    }

    @SubscribeEvent
    fun onJoinWorld(event: EntityJoinWorldEvent) {
        if (event.entity === mc.thePlayer) leaveRoom()
    }

    /** Forge a des évènements pour ça, mais aucun quand c'est le serveur qui coupe la connexion sans prévenir. */
    private fun checkConnection() {
        val current = mc.thePlayer?.sendQueue
        if (current === connection) return
        if (connection != null) onDisconnected()
        connection = current
        if (current != null) onConnected(isLocal = mc.isIntegratedServerRunning)
    }

    private fun onConnected(isLocal: Boolean) {
        reconnector.onConnected(isLocal)
        hitDelay.reset()
        if (isRunning) if (isLocal) stop("kira.stop.leftServer") else queue.retryLater()
    }

    private fun onDisconnected() {
        leaveRoom()
        if (isRunning) reconnector.onDisconnected()
    }

    // --- Combat

    private fun beginFight() {
        val match = match ?: return
        kitPicker.cancel()
        Controls.stopAll()
        Inventory.forgetChoice()
        val fight = Fight(match)
        this.fight = fight
        guarded(fight) { fight.strategy.onStart() }
    }

    /** Le kit se reconnaît à ses objets, que ce soit le bot, le joueur ou le serveur qui l'ait choisi. */
    private fun recognizeKit(match: Match, player: EntityPlayer) {
        if (match.mode != BotMode.BLITZ || match.kit != null || match.isKitUnknown) return
        val items = KitPicker.itemsOf(player)
        val kit = BlitzKit.recognize(items, expected = kitPicker.picked)
        if (kit != null) {
            match.kit = kit
            kitPicker.onRecognized(kit)
            KiraLog.info("Kit reconnu : ${kit.displayName}. ${BlitzPlan.of(kit).strategy}")
            val unknown = items.filter { KitItems.useOf(it) == null }
            if (unknown.isNotEmpty()) KiraLog.warn("Objets dont le bot ne sait pas se servir : ${unknown.sorted().joinToString(" ")}")
        } else if (Clock.now() - match.startedAt > KIT_TIMEOUT_MS) {
            match.isKitUnknown = true
            match.kit = kitPicker.picked
            KiraLog.warn("Kit inconnu : ${items.sorted().joinToString(" ")}")
        }
    }

    /** Le menu des kits peut être resté ouvert, ou s'ouvrir en retard : personne ne se bat derrière un menu. */
    private fun closeServerMenu(player: EntityPlayerSP) {
        if (mc.currentScreen is GuiChest) player.closeScreen()
    }

    private fun updateOpponent(player: EntityPlayer) {
        val match = match ?: return
        val opponent = EntityUtils.findOpponent(player, match.opponent) ?: return
        match.opponent = opponent
        if (match.opponentName == null) match.opponentName = opponent.gameProfile?.name
        val fight = fight ?: return
        if (!fight.opponentFound) {
            fight.opponentFound = true
            guarded(fight) { fight.strategy.onOpponentFound() }
        }
    }

    private fun fightTick(fight: Fight, player: EntityPlayerSP, opponent: EntityPlayer, isEndOfTick: Boolean) {
        val match = fight.match
        guarded(fight) { fight.strategy.onTick(player, opponent, EntityUtils.getDistanceNoY(player, opponent)) }
        if (!match.bowSeen) match.bowSeen = isDrawingBow(player) || isDrawingBow(opponent)
        // La stratégie a pu tourner le joueur, pas le déplacer : la distance est toujours la même
        val distance = EntityUtils.getDistanceNoY(player, opponent)
        fight.antiDetection.onTick(distance)
        if (isEndOfTick) {
            fight.arrowWatch?.tick(player, opponent)
            if (fight.strategy.maySneak) fight.taunt.tick(player, opponent, distance)
            fight.flair.tick(player, opponent, distance, fight.strategy.areHandsFree)
        }
        match.endOfTick(distance)
    }

    private fun isDrawingBow(entity: EntityPlayer) = entity.isUsingItem && entity.itemInUse?.item is ItemBow

    private fun onEntityHurt(entityId: Int) {
        val match = match ?: return
        val player = mc.thePlayer ?: return
        val isOpponent = entityId == match.opponent?.entityId
        if (isOpponent) {
            hitDelay.onOpponentHurt(Clock.now())
            fight?.hitBlock?.onOpponentHurt()
            // Trop tard pour un coup d'épée : c'est la canne ou une flèche qui vient de toucher
            val isMine = entityId == attackedId && Clock.now() - attackedAt <= HIT_ANSWER_MS && !isHooking(player, entityId)
            fight?.hitSelect?.onOpponentHurt(Clock.now(), isMine)
        }
        when (entityId) {
            attackedId -> {
                attackedId = NOBODY
                // Trop tard pour un coup d'épée : c'est la canne ou une flèche qui vient de toucher
                if (Clock.now() - attackedAt > HIT_ANSWER_MS || isHooking(player, entityId)) return
                match.hitLanded(Clock.now())
                val fight = fight ?: return
                if (!fight.hitBlock.hasResetSprint) guarded(fight) { fight.strategy.onHitLanded() }
                fight.hitBlock.onHitLanded(player)
            }
            player.entityId -> {
                match.hitTaken(Clock.now())
                fight?.hitBlock?.onHurt()
            }
        }
    }

    /** L'hameçon du joueur est sur cet adversaire : c'est lui qui vient de toucher. */
    private fun isHooking(player: EntityPlayer, entityId: Int): Boolean {
        val target = mc.theWorld?.getEntityByID(entityId) ?: return false
        return player.fishEntity?.let { it.getDistanceToEntity(target) < HOOK_DISTANCE } == true
    }

    /** Une erreur dans une stratégie ne doit ni arrêter le jeu, ni remplir le journal. */
    private inline fun guarded(fight: Fight, action: () -> Unit) {
        try {
            action()
        } catch (e: Exception) {
            KiraLog.error("Erreur dans la stratégie ${fight.match.mode.displayName}", e)
            if (++fight.errors == MAX_STRATEGY_ERRORS) Tasks.client.post { stop("kira.stop.strategyError") }
        }
    }

    // --- Déroulement de la partie

    private fun onFlowChange(change: Change) {
        when (change) {
            is Change.Started -> onMatchStarted(change.opponent)
            is Change.OpponentNamed -> match?.opponentName = change.name
            is Change.Ended -> onMatchEnded(change.durationMs)
            is Change.Aborted -> closeMatch(null)
        }
    }

    private fun onMatchStarted(opponentName: String?) {
        match = Match(settings.mode, Clock.now()).also { it.opponentName = opponentName }
        attackedId = NOBODY
        if (!isRunning) return
        queue.onMatchStarted()
        rotation.onMatchStarted(settings.mode)
        Celebration.cancel()
        if (settings.sendStartMessage) messages.say(settings.startMessages, settings.startMessageDelay)
        beginFight()
    }

    private fun onOutcome(winner: String, loser: String?) {
        val match = match ?: return
        if (match.won != null) return
        val me = mc.thePlayer?.gameProfile?.name ?: return
        // Sous un pseudo d'emprunt (/nick), seul le nom de l'adversaire est reconnaissable
        val won = when {
            winner.equals(me, ignoreCase = true) || loser.equals(match.opponentName, ignoreCase = true) -> true
            loser.equals(me, ignoreCase = true) || winner.equals(match.opponentName, ignoreCase = true) -> false
            else -> return
        }
        match.won = won
        flow.onResult()
        if (isRunning && won) Celebration.start(sneaks = settings.winSneak, turns = settings.winSpin)
    }

    private fun onTitle(text: String) {
        ChatParser.winnerInTitle(text)?.let { onOutcome(it, null) }
    }

    private fun onMatchEnded(durationMs: Long?) {
        val match = closeMatch(durationMs) ?: return
        if (!isRunning) return
        val reason = autoStop.onMatchEnded(match.won, settings)
        if (reason == null && reconnector.isRestartPending) return reconnector.restartConnection()
        if (settings.sendAutoGG) messages.say(settings.ggMessages, settings.ggDelay)
        if (reason != null) return leaveAndStop(reason)

        LobbyMovement.start(match.mode.lobbyWalk)
        val delay = if (match.won == false) settings.requeueDelayAfterLossMs else settings.requeueDelayMs
        val pause = maxOf(delay, Celebration.remainingMs())
        // Le joueur a choisi un autre mode pendant le combat
        if (match.mode != settings.mode) return queue.requestNewMode(pause)
        val switch = rotation.onMatchEnded(settings, match.won)
        if (switch != null) return changeMode(switch, pause)
        queue.request(pause, byCommand = settings.requeue == RequeueMode.FAST)
    }

    /** Termine le duel en cours : arrête le combat, prévient la stratégie et enregistre le résultat. */
    private fun closeMatch(durationMs: Long?): Match? {
        val match = match ?: return null
        val fight = fight
        this.match = null
        this.fight = null
        if (fight != null) {
            guarded(fight) { fight.strategy.onEnd(match.won) }
            Controls.stopAll()
            fight.learn()
            Learning.bow.save()
            DuelRecorder.finish(match.won)
        }
        match.won?.let { won -> record(match, won, byBot = fight != null, durationMs = durationMs) }
        return match
    }

    private fun record(match: Match, won: Boolean, byBot: Boolean, durationMs: Long?) {
        if (!byBot && !settings.trackOwnGames) return
        val mode = if (byBot) match.mode.displayName else flow.summaryTitle?.let(::modeInTitle) ?: "Duel"
        val duration = durationMs ?: (Clock.now() - match.startedAt)
        Stats.record(GameRecord(System.currentTimeMillis(), mode, won, duration, match.opponentName, byBot, match.kit?.displayName))
    }

    /** « Classic Duel » donne « Classic ». */
    private fun modeInTitle(title: String): String {
        val name = title.split(" ").filterNot { it.startsWith("duel", ignoreCase = true) }.joinToString(" ")
        return BotMode.byName(name)?.displayName ?: name.ifEmpty { "Duel" }
    }

    /** Le joueur a changé de monde ou de serveur. */
    private fun leaveRoom() {
        flow.onWorldChange()?.let(::onFlowChange)
        lobbyReturn.onWorldChange()
        messages.forget()
        kitPicker.onRoomLeft()
        attackedId = NOBODY
        if (isRunning) Controls.stopAll()
    }

    // --- Entre deux parties

    private fun waitTick() {
        if (phase == Phase.PLAYING) return
        val reason = autoStop.onWaiting(settings)
        if (reason != null) return leaveAndStop(reason)
        val switch = rotation.onWaiting(settings)
        if (switch != null) return changeMode(switch, RandomUtils.randomIntInRange(300, 500))
        queue.onWaiting()
    }

    private fun strollInRoom() {
        if (phase == Phase.WAITING && !kitPicker.isBusy) LobbyMovement.start(mode.lobbyWalk)
    }

    /** Prend un kit au hasard, ou un de ceux que le joueur a cochés. Sans kit coché, le bot joue avec celui que le joueur a pris. */
    private fun pickKit() {
        if (mode != BotMode.BLITZ) return
        if (settings.randomBlitzKit) return kitPicker.start { settings.randomKits.shuffled() }
        val kits = settings.playedKits
        if (kits.isNotEmpty()) kitPicker.start { KitChoice(Stats.recentGames(), Stats.sessionStart).order(kits) }
    }

    private fun onServerMessage(line: ChatEvent) {
        when (line) {
            is ChatEvent.Joined -> {
                queue.onRoomJoined()
                if (phase == Phase.WAITING) {
                    strollInRoom()
                    pickKit()
                }
            }
            is ChatEvent.QueueRefused -> queue.onRefused()
            is ChatEvent.LobbyNeedsConfirmation -> if (phase != Phase.PLAYING) {
                Tasks.session.after(RandomUtils.randomIntInRange(100, 300)) { Chat.send("/l") }
            }
            is ChatEvent.SentToLobby -> {
                Controls.stopAll()
                queue.retryLater()
            }
            is ChatEvent.ProxyRestart -> if (reconnector.onServerRestart(line.address) && phase != Phase.PLAYING) {
                reconnector.restartConnection()
            }
            else -> {}
        }
    }

    private fun changeMode(switch: ModeRotation.Switch, delayMs: Int) {
        Kira.changeMode(switch.mode)
        val reason = when (switch.reason) {
            ModeRotation.Reason.GAMES_PLAYED -> "à son tour"
            ModeRotation.Reason.BEST_CHANCES -> "où Kira a le plus de chances de gagner"
            ModeRotation.Reason.RETRY -> "pour voir si Kira y gagne plus maintenant"
            ModeRotation.Reason.NO_OPPONENT -> "faute d'adversaire depuis deux minutes"
        }
        KiraLog.info("Mode suivant : ${switch.mode.displayName}, $reason")
        queue.requestNewMode(delayMs)
    }

    /** Retourne au lobby, puis quitte le serveur et arrête le bot. */
    private fun leaveAndStop(reason: AutoStop.Reason) {
        val key = when (reason) {
            AutoStop.Reason.GAMES -> "kira.stop.games"
            AutoStop.Reason.MINUTES -> "kira.stop.minutes"
            AutoStop.Reason.LOSING_STREAK -> "kira.stop.losses"
        }
        stop(key)
        val afterMessage = if (settings.sendAutoGG) settings.ggDelay else 0
        Tasks.client.after(afterMessage + RandomUtils.randomIntInRange(900, 1700)) { Chat.send("/l duels") }
        Tasks.client.after(afterMessage + RandomUtils.randomIntInRange(4000, 6000)) { if (!isRunning) Reconnector.quit() }
    }
}
