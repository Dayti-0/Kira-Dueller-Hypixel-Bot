package best.spaghetcodes.kira.bot

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.bot.MatchFlow.Change
import best.spaghetcodes.kira.bot.bots.playbook
import best.spaghetcodes.kira.bot.chat.ChatEvent
import best.spaghetcodes.kira.bot.chat.ChatParser
import best.spaghetcodes.kira.bot.control.AntiDetection
import best.spaghetcodes.kira.bot.control.AutoStop
import best.spaghetcodes.kira.bot.control.Celebration
import best.spaghetcodes.kira.bot.control.HitBlock
import best.spaghetcodes.kira.bot.control.ModeRotation
import best.spaghetcodes.kira.bot.control.QueueController
import best.spaghetcodes.kira.bot.control.Reconnector
import best.spaghetcodes.kira.bot.control.Taunt
import best.spaghetcodes.kira.bot.features.ArrowWatch
import best.spaghetcodes.kira.bot.player.Aim
import best.spaghetcodes.kira.bot.player.Controls
import best.spaghetcodes.kira.bot.player.FireAvoidance
import best.spaghetcodes.kira.bot.player.Inventory
import best.spaghetcodes.kira.bot.player.Keys
import best.spaghetcodes.kira.bot.player.LobbyMovement
import best.spaghetcodes.kira.bot.player.Mouse
import best.spaghetcodes.kira.bot.player.StepJump
import best.spaghetcodes.kira.bot.tuning.Learning
import best.spaghetcodes.kira.core.KiraLog
import best.spaghetcodes.kira.core.RequeueMode
import best.spaghetcodes.kira.core.Settings
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.events.PacketBridge
import best.spaghetcodes.kira.stats.GameRecord
import best.spaghetcodes.kira.stats.Stats
import best.spaghetcodes.kira.utils.Chat
import best.spaghetcodes.kira.utils.Clock
import best.spaghetcodes.kira.utils.EntityUtils
import best.spaghetcodes.kira.utils.Format
import best.spaghetcodes.kira.utils.RandomUtils
import best.spaghetcodes.kira.utils.Tasks
import best.spaghetcodes.kira.utils.tr
import net.minecraft.client.entity.EntityPlayerSP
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

        val strategy = playbook.create(match, trial?.values ?: playbook.params.defaults())
        val hitBlock = HitBlock(match)
        val antiDetection = AntiDetection(match)
        val taunt = Taunt()
        val arrowWatch = if (Kira.settings.enableTuner) ArrowWatch(Learning.bow::record) else null
        var opponentFound = false
        var errors = 0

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
    private const val ACTION_BAR: Byte = 2

    private val flow = MatchFlow(Clock::now)
    private val queue = QueueController(Tasks.session, Clock::now, QueueGame)
    private val rotation = ModeRotation(Clock::now)
    private val autoStop = AutoStop(Clock::now)
    private val reconnector = Reconnector(onGiveUp = { stop(it) })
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

    /** Le duel en cours, que ce soit le bot ou le joueur qui le joue. */
    var match: Match? = null
        private set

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
        runningSince = Clock.now()
        Keys.enabled = true
        autoStop.onBotStarted()
        rotation.onBotStarted(settings)?.let(Kira::changeMode)
        KiraLog.info("Bot activé, mode ${settings.mode.displayName}")
        Chat.info("kira.msg.started", settings.mode.displayName, always = true)

        when (phase) {
            Phase.PLAYING -> beginFight()
            Phase.WAITING -> { LobbyMovement.start(mode.lobbyWalk); queue.request() }
            Phase.LOBBY -> queue.request()
        }
    }

    /** [reason] est la clé d'un texte affiché au joueur quand ce n'est pas lui qui a arrêté le bot. */
    fun stop(reason: String? = null) {
        if (!isRunning) return
        isRunning = false
        pastRunningMs += Clock.now() - runningSince
        fight?.let { ending ->
            guarded(ending) { ending.strategy.onEnd(null) }
            Learning.bow.save()
        }
        fight = null
        Tasks.session.clear()
        queue.cancel()
        reconnector.reset()
        Celebration.cancel()
        Controls.stopAll()
        Keys.enabled = false
        KiraLog.info("Bot arrêté" + if (reason == null) "" else " : ${tr(reason)}")
        Chat.info("kira.msg.stopped", always = true)
        if (reason != null) Chat.warn(reason, always = true)
    }

    /** Le joueur a choisi un autre mode. Un combat en cours se termine avec l'ancien. */
    fun onModeChosen() {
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
        val opponent = match?.opponent
        Mouse.tick(player, opponent, isEndOfTick)
        Aim.tick(player, opponent)
        if (isEndOfTick) LobbyMovement.tick(player)
        if (fight != null) {
            if (opponent != null) {
                fightTick(fight, player, opponent, isEndOfTick)
            } else {
                guarded(fight) { fight.strategy.onSearch(player) }
            }
            FireAvoidance.tick(player, opponent)
            StepJump.tick(player, opponent)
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
            else -> if (isRunning) onServerMessage(line)
        }
    }

    @SubscribeEvent
    fun onAttack(event: AttackEntityEvent) {
        if (event.entity !== mc.thePlayer) return
        attackedId = event.target.entityId
        attackedAt = Clock.now()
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
        if (isRunning) if (isLocal) stop("kira.msg.leftServer") else queue.retryLater()
    }

    private fun onDisconnected() {
        leaveRoom()
        if (isRunning) reconnector.onDisconnected()
    }

    // --- Combat

    private fun beginFight() {
        val match = match ?: return
        Controls.stopAll()
        val fight = Fight(match)
        this.fight = fight
        guarded(fight) { fight.strategy.onStart() }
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
            fight.taunt.tick(player, opponent, distance)
        }
        match.endOfTick(distance)
    }

    private fun isDrawingBow(entity: EntityPlayer) = entity.isUsingItem && entity.itemInUse?.item is ItemBow

    private fun onEntityHurt(entityId: Int) {
        val match = match ?: return
        val player = mc.thePlayer ?: return
        when (entityId) {
            attackedId -> {
                attackedId = NOBODY
                // Trop tard pour un coup d'épée : c'est la canne ou une flèche qui vient de toucher
                if (Clock.now() - attackedAt > HIT_ANSWER_MS) return
                match.hitLanded(Clock.now())
                val fight = fight ?: return
                guarded(fight) { fight.strategy.onHitLanded() }
                fight.hitBlock.onHitLanded(player)
            }
            player.entityId -> match.hitTaken(Clock.now())
        }
    }

    /** Une erreur dans une stratégie ne doit ni arrêter le jeu, ni remplir le journal. */
    private inline fun guarded(fight: Fight, action: () -> Unit) {
        try {
            action()
        } catch (e: Exception) {
            KiraLog.error("Erreur dans la stratégie ${fight.match.mode.displayName}", e)
            if (++fight.errors == MAX_STRATEGY_ERRORS) Tasks.client.post { stop("kira.msg.strategyError") }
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
        rotation.onMatchStarted()
        Celebration.cancel()
        if (settings.sendStartMessage) say(settings.startMessage, settings.startMessageDelay)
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
        if (isRunning && won && settings.winSneak) Celebration.start()
    }

    private fun onTitle(text: String) {
        ChatParser.winnerInTitle(text)?.let { onOutcome(it, null) }
    }

    private fun onMatchEnded(durationMs: Long?) {
        val match = closeMatch(durationMs) ?: return
        if (!isRunning) return
        val reason = autoStop.onMatchEnded(match.won, settings)
        if (reason == null && reconnector.isRestartPending) return reconnector.restartConnection()
        if (settings.sendAutoGG) say(settings.ggMessage, settings.ggDelay)
        if (reason != null) return leaveAndStop(reason)

        LobbyMovement.start(mode.lobbyWalk)
        val switch = rotation.onMatchEnded(settings)
        if (switch != null) return changeMode(switch, Celebration.remainingMs())
        val pause = if (match.won == false) settings.requeueDelayAfterLossMs else settings.requeueDelayMs
        queue.request(maxOf(pause, Celebration.remainingMs()), byCommand = settings.requeue == RequeueMode.FAST)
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
        }
        match.won?.let { won -> record(match, won, byBot = fight != null, durationMs = durationMs) }
        return match
    }

    private fun record(match: Match, won: Boolean, byBot: Boolean, durationMs: Long?) {
        if (!byBot && !settings.trackOwnGames) return
        val mode = if (byBot) match.mode.displayName else flow.summaryTitle?.let(::modeInTitle) ?: "Duel"
        val duration = durationMs ?: (Clock.now() - match.startedAt)
        Stats.record(GameRecord(System.currentTimeMillis(), mode, won, duration, match.opponentName, byBot))
        if (!byBot) return
        val session = Stats.session()
        Chat.info(
            if (won) "kira.msg.won" else "kira.msg.lost",
            session.wins, session.losses, Format.ratio(session.ratio)
        )
    }

    /** « Classic Duel » donne « Classic ». */
    private fun modeInTitle(title: String): String {
        val name = title.split(" ").filterNot { it.startsWith("duel", ignoreCase = true) }.joinToString(" ")
        return BotMode.byName(name)?.displayName ?: name.ifEmpty { "Duel" }
    }

    /** Le joueur a changé de monde ou de serveur. */
    private fun leaveRoom() {
        flow.onWorldChange()?.let(::onFlowChange)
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

    private fun onServerMessage(line: ChatEvent) {
        when (line) {
            is ChatEvent.Joined -> if (phase == Phase.WAITING) LobbyMovement.start(mode.lobbyWalk)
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
        val message = when (switch.reason) {
            ModeRotation.Reason.GAMES_PLAYED -> "kira.msg.rotation.games"
            ModeRotation.Reason.NO_OPPONENT -> "kira.msg.rotation.noOpponent"
        }
        KiraLog.info(tr(message, switch.mode.displayName))
        Chat.info(message, switch.mode.displayName)
        queue.requestNewMode(delayMs)
    }

    /** Retourne au lobby, puis quitte le serveur et arrête le bot. */
    private fun leaveAndStop(reason: AutoStop.Reason) {
        val message = when (reason) {
            AutoStop.Reason.GAMES -> "kira.msg.autoStop.games"
            AutoStop.Reason.MINUTES -> "kira.msg.autoStop.minutes"
            AutoStop.Reason.LOSING_STREAK -> "kira.msg.autoStop.losses"
        }
        stop(message)
        val afterMessage = if (settings.sendAutoGG) settings.ggDelay else 0
        Tasks.client.after(afterMessage + RandomUtils.randomIntInRange(900, 1700)) { Chat.send("/l duels") }
        Tasks.client.after(afterMessage + RandomUtils.randomIntInRange(4000, 6000)) { if (!isRunning) Reconnector.quit() }
    }

    /** Le message part même si le bot s'arrête entre-temps, comme après la dernière partie. */
    private fun say(message: String, delayMs: Int) {
        if (message.isBlank()) return
        Tasks.client.after(delayMs) { Chat.send("/ac $message") }
    }
}
