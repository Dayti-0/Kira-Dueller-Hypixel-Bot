package best.spaghetcodes.kira.core

import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.utils.Background
import gg.essential.vigilance.Vigilant
import gg.essential.vigilance.data.Property
import gg.essential.vigilance.data.PropertyType.DECIMAL_SLIDER
import gg.essential.vigilance.data.PropertyType.NUMBER
import gg.essential.vigilance.data.PropertyType.SWITCH
import gg.essential.vigilance.data.PropertyType.TEXT
import java.io.File

/**
 * Les réglages, enregistrés dans kira.toml.
 *
 * Attention : la catégorie et le nom de chaque propriété forment sa clé dans le fichier. Les changer
 * ferait perdre la valeur choisie par le joueur. Les libellés et les bornes de l'interface sont
 * dans SettingsCatalog.
 */
class Config(file: File) : Vigilant(file), Settings {

    private val defaults = DefaultSettings()

    // --- Bot

    @Property(NUMBER, name = "Current Bot", category = GENERAL)
    override var currentBot = defaults.currentBot

    @Property(SWITCH, name = "Tuner", category = GENERAL)
    override var enableTuner = defaults.enableTuner

    @Property(SWITCH, name = "Lobby Movement", category = GENERAL)
    override var lobbyMovement = defaults.lobbyMovement

    @Property(SWITCH, name = "Win Sneak", category = GENERAL)
    override var winSneak = defaults.winSneak

    @Property(SWITCH, name = "Anti Detection", category = MISC)
    override var antiDetection = defaults.antiDetection

    @Property(SWITCH, name = "Boxing Fish", category = MISC)
    override var boxingFish = defaults.boxingFish

    // --- Clics et visée

    @Property(SWITCH, name = "Kira Hit", category = COMBAT)
    override var kiraHit = defaults.kiraHit

    @Property(NUMBER, name = "Min CPS", category = COMBAT)
    override var minCPS = defaults.minCPS

    @Property(NUMBER, name = "Max CPS", category = COMBAT)
    override var maxCPS = defaults.maxCPS

    @Property(NUMBER, name = "Horizontal Look Speed", category = COMBAT)
    override var lookSpeedHorizontal = defaults.lookSpeedHorizontal

    @Property(NUMBER, name = "Vertical Look Speed", category = COMBAT)
    override var lookSpeedVertical = defaults.lookSpeedVertical

    @Property(DECIMAL_SLIDER, name = "Look Randomization", category = COMBAT)
    override var lookRand = defaults.lookRand

    @Property(NUMBER, name = "Max Look Distance", category = COMBAT)
    override var maxDistanceLook = defaults.maxDistanceLook

    @Property(NUMBER, name = "Max Attack Distance", category = COMBAT)
    override var maxDistanceAttack = defaults.maxDistanceAttack

    // --- Hit & Block

    @Property(SWITCH, name = "Hit & Block", category = COMBAT)
    override var hitBlock = defaults.hitBlock

    @Property(NUMBER, name = "Hit & Block Mode", category = COMBAT)
    override var hitBlockMode = defaults.hitBlockMode

    @Property(NUMBER, name = "Hit & Block Chance", category = COMBAT)
    override var hitBlockChance = defaults.hitBlockChance

    @Property(NUMBER, name = "Hit & Block Min Hits", category = COMBAT)
    override var hitBlockMinHits = defaults.hitBlockMinHits

    @Property(NUMBER, name = "Hit & Block Max Hits", category = COMBAT)
    override var hitBlockMaxHits = defaults.hitBlockMaxHits

    @Property(DECIMAL_SLIDER, name = "H&B Trade Distance", category = COMBAT)
    override var hitBlockTradeDistance = defaults.hitBlockTradeDistance

    @Property(NUMBER, name = "H&B Block Duration (ticks)", category = COMBAT)
    override var hitBlockDurationTicks = defaults.hitBlockDurationTicks

    @Property(NUMBER, name = "H&B Combo Ticks", category = COMBAT)
    override var hitBlockComboTicks = defaults.hitBlockComboTicks

    @Property(NUMBER, name = "H&B Recent Self Hit (ticks)", category = COMBAT)
    override var recentHitSelfTicks = defaults.recentHitSelfTicks

    @Property(NUMBER, name = "H&B Recent Target Hit (ticks)", category = COMBAT)
    override var recentHitTargetTicks = defaults.recentHitTargetTicks

    // --- Enchaînement des parties

    @Property(TEXT, name = "Requeue Mode", category = REQUEUE)
    override var requeueMode = defaults.requeueMode

    @Property(NUMBER, name = "Requeue Delay", category = REQUEUE)
    override var requeueDelayMs = defaults.requeueDelayMs

    @Property(NUMBER, name = "Requeue Delay After Loss", category = REQUEUE)
    override var requeueDelayAfterLossMs = defaults.requeueDelayAfterLossMs

    @Property(NUMBER, name = "Requeue After No Game", category = REQUEUE)
    override var rqNoGame = defaults.rqNoGame

    @Property(SWITCH, name = "Mode Rotation", category = GENERAL)
    override var enableModeRotation = defaults.enableModeRotation

    @Property(NUMBER, name = "Games Per Mode", category = GENERAL)
    override var modeRotationGames = defaults.modeRotationGames

    @Property(TEXT, name = "Rotation Modes", category = GENERAL)
    override var rotationModes = ""

    // La version 1 n'avait que trois places, chacune avec le numéro d'un mode
    @Property(NUMBER, name = "Rotation Mode 1", category = GENERAL)
    private var oldRotationMode1 = BotMode.CLASSIC.ordinal

    @Property(NUMBER, name = "Rotation Mode 2", category = GENERAL)
    private var oldRotationMode2 = BotMode.CLASSIC_V2.ordinal

    @Property(NUMBER, name = "Rotation Mode 3", category = GENERAL)
    private var oldRotationMode3 = BotMode.OP.ordinal

    // --- Arrêt automatique

    @Property(NUMBER, name = "Disconnect After X Games", category = GENERAL)
    override var disconnectAfterGames = defaults.disconnectAfterGames

    @Property(NUMBER, name = "Disconnect After X Minutes", category = GENERAL)
    override var disconnectAfterMinutes = defaults.disconnectAfterMinutes

    @Property(SWITCH, name = "Anti Bug", category = GENERAL)
    override var antiBug = defaults.antiBug

    // --- Messages

    @Property(SWITCH, name = "Game Start Message", category = AUTO_GG)
    override var sendStartMessage = defaults.sendStartMessage

    @Property(TEXT, name = "Start Message", category = AUTO_GG)
    override var startMessage = defaults.startMessage

    @Property(NUMBER, name = "Start Message Delay", category = AUTO_GG)
    override var startMessageDelay = defaults.startMessageDelay

    @Property(SWITCH, name = "Enable AutoGG", category = AUTO_GG)
    override var sendAutoGG = defaults.sendAutoGG

    @Property(TEXT, name = "AutoGG Message", category = AUTO_GG)
    override var ggMessage = defaults.ggMessage

    @Property(NUMBER, name = "AutoGG Delay", category = AUTO_GG)
    override var ggDelay = defaults.ggDelay

    @Property(SWITCH, name = "Disable Chat Messages", category = GENERAL)
    override var disableChatMessages = defaults.disableChatMessages

    // --- Affichage

    @Property(SWITCH, name = "Show Stats Overlay", category = GENERAL)
    override var showStatsOverlay = defaults.showStatsOverlay

    @Property(DECIMAL_SLIDER, name = "Overlay X", category = DISPLAY)
    override var hudX = defaults.hudX

    @Property(DECIMAL_SLIDER, name = "Overlay Y", category = DISPLAY)
    override var hudY = defaults.hudY

    @Property(DECIMAL_SLIDER, name = "Overlay Scale", category = DISPLAY)
    override var hudScale = defaults.hudScale

    @Property(SWITCH, name = "Overlay Details", category = DISPLAY)
    override var hudDetails = defaults.hudDetails

    @Property(SWITCH, name = "Mode Camera", category = GENERAL)
    override var cinematicCamera = defaults.cinematicCamera

    @Property(NUMBER, name = "Interface Scale", category = DISPLAY)
    override var interfaceScale = defaults.interfaceScale

    @Property(SWITCH, name = "Interface Animations", category = DISPLAY)
    override var interfaceAnimations = defaults.interfaceAnimations

    // --- Suivi et outils externes

    @Property(SWITCH, name = "Track Own Games", category = GENERAL)
    override var trackOwnGames = defaults.trackOwnGames

    @Property(SWITCH, name = "Remote Monitoring", category = GENERAL)
    override var remoteMonitoringEnabled = defaults.remoteMonitoringEnabled

    init {
        initialize()
        if (rotationModes.isEmpty()) {
            rotation = listOf(oldRotationMode1, oldRotationMode2, oldRotationMode3).mapNotNull(BotMode::byIndex)
            markDirty()
        }
    }

    /** Enregistre en arrière-plan. */
    override fun save() {
        markDirty()
        Background.run(::writeData)
    }

    private companion object {
        const val GENERAL = "General"
        const val COMBAT = "Combat"
        const val REQUEUE = "Auto Requeue"
        const val AUTO_GG = "AutoGG"
        const val MISC = "Misc"
        const val DISPLAY = "Display"
    }
}
