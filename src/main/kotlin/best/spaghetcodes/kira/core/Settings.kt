package best.spaghetcodes.kira.core

import best.spaghetcodes.kira.bot.BotMode

/**
 * Tous les réglages du mod.
 *
 * Le reste du code ne connaît que cette interface : [Config] les enregistre dans kira.toml,
 * [DefaultSettings] donne les valeurs d'origine (et sert de réglages dans les tests).
 */
interface Settings {

    // --- Bot
    var currentBot: Int
    var enableTuner: Boolean
    var lobbyMovement: Boolean
    var winSneak: Boolean
    var tauntSneak: Boolean
    var antiDetection: Boolean
    var boxingFish: Boolean

    // --- Clics et visée
    var kiraHit: Boolean
    var minCPS: Int
    var maxCPS: Int
    var progressiveClicks: Boolean
    var clickStartCPS: Int
    var clickAccelMs: Int
    var clickDecelMs: Int
    var lookSpeedHorizontal: Int
    var lookSpeedVertical: Int
    var lookRand: Float
    var maxDistanceLook: Int
    var maxDistanceAttack: Int

    // --- Hit & Block
    var hitBlock: Boolean
    var hitBlockMode: Int
    var hitBlockChance: Int
    var hitBlockMinHits: Int
    var hitBlockMaxHits: Int
    var hitBlockTradeDistance: Float
    var hitBlockDurationTicks: Int
    var hitBlockComboTicks: Int
    var recentHitSelfTicks: Int
    var recentHitTargetTicks: Int

    // --- Enchaînement des parties
    var requeueMode: String
    var requeueDelayMs: Int
    var requeueDelayAfterLossMs: Int
    var rqNoGame: Int
    var enableModeRotation: Boolean
    var modeRotationGames: Int
    var rotationModes: String

    // --- Arrêt automatique
    var disconnectAfterGames: Int
    var disconnectAfterMinutes: Int
    var antiBug: Boolean

    // --- Messages
    var sendStartMessage: Boolean
    var startMessage: String
    var startMessageDelay: Int
    var sendAutoGG: Boolean
    var ggMessage: String
    var ggDelay: Int
    var disableChatMessages: Boolean

    // --- Affichage
    var showStatsOverlay: Boolean
    var hudX: Float
    var hudY: Float
    var hudScale: Float
    var hudDetails: Boolean
    var oldSword: Boolean
    var cinematicCamera: Boolean
    var interfaceScale: Int
    var interfaceAnimations: Boolean

    // --- Suivi et outils externes
    var trackOwnGames: Boolean
    var remoteMonitoringEnabled: Boolean

    /** À appeler après un changement. */
    fun save() {}

    /** Le mode choisi (Classic si la valeur enregistrée n'existe pas). */
    var mode: BotMode
        get() = BotMode.byIndex(currentBot) ?: BotMode.CLASSIC
        set(value) {
            currentBot = value.ordinal
        }

    /** Les modes de la rotation, dans l'ordre et sans doublon. */
    var rotation: List<BotMode>
        get() = rotationModes.split(",").mapNotNull { BotMode.byName(it) }.distinct()
        set(value) {
            rotationModes = value.distinct().joinToString(",") { it.displayName }
        }

    var requeue: RequeueMode
        get() = RequeueMode.fromConfig(requeueMode)
        set(value) {
            requeueMode = value.name
        }

    val blockMode: HitBlockMode
        get() = HitBlockMode.values().getOrElse(hitBlockMode) { HitBlockMode.CHANCE }

    /** Les réglages « minimum » et « maximum » peuvent se croiser : ces plages sont toujours dans l'ordre. */
    val clicksPerSecond: IntRange
        get() = ordered(minCPS.coerceAtLeast(1), maxCPS.coerceAtLeast(1))

    val hitsBeforeBlock: IntRange
        get() = ordered(hitBlockMinHits, hitBlockMaxHits)

    private fun ordered(a: Int, b: Int): IntRange = minOf(a, b)..maxOf(a, b)
}

/** Comment relancer une partie depuis la salle de fin. */
enum class RequeueMode {
    /** Envoie la commande /play. */
    FAST,

    /** Clique avec la feuille de papier donnée par Hypixel. */
    PAPER;

    companion object {
        fun fromConfig(value: String?): RequeueMode =
            values().firstOrNull { it.name.equals(value, ignoreCase = true) } ?: FAST
    }
}

/** Ce qui déclenche le « Hit & Block ». L'ordre est celui enregistré dans kira.toml. */
enum class HitBlockMode { CHANCE, HITS, PREDICTION }

/** Les valeurs d'origine. */
open class DefaultSettings : Settings {
    override var currentBot = 0
    override var enableTuner = true
    override var lobbyMovement = true
    override var winSneak = false
    override var tauntSneak = true
    override var antiDetection = false
    override var boxingFish = false

    override var kiraHit = true
    override var minCPS = 15
    override var maxCPS = 19
    override var progressiveClicks = true
    override var clickStartCPS = 5
    override var clickAccelMs = 250
    override var clickDecelMs = 600
    override var lookSpeedHorizontal = 14
    override var lookSpeedVertical = 5
    override var lookRand = 0.3f
    override var maxDistanceLook = 150
    override var maxDistanceAttack = 5

    override var hitBlock = false
    override var hitBlockMode = 0
    override var hitBlockChance = 50
    override var hitBlockMinHits = 2
    override var hitBlockMaxHits = 4
    override var hitBlockTradeDistance = 3.8f
    override var hitBlockDurationTicks = 3
    override var hitBlockComboTicks = 8
    override var recentHitSelfTicks = 8
    override var recentHitTargetTicks = 6

    override var requeueMode = RequeueMode.FAST.name
    override var requeueDelayMs = 0
    override var requeueDelayAfterLossMs = 5000
    override var rqNoGame = 30
    override var enableModeRotation = false
    override var modeRotationGames = 5
    override var rotationModes = "Classic,ClassicV2,OP"

    override var disconnectAfterGames = 0
    override var disconnectAfterMinutes = 0
    override var antiBug = false

    override var sendStartMessage = false
    override var startMessage = "gl"
    override var startMessageDelay = 100
    override var sendAutoGG = true
    override var ggMessage = "gg"
    override var ggDelay = 100
    override var disableChatMessages = false

    override var showStatsOverlay = true
    override var hudX = 0f
    override var hudY = 0f
    override var hudScale = 1f
    override var hudDetails = true
    override var oldSword = true
    override var cinematicCamera = false
    override var interfaceScale = 0
    override var interfaceAnimations = true

    override var trackOwnGames = true
    override var remoteMonitoringEnabled = false
}
