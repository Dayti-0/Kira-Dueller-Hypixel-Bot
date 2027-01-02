package best.spaghetcodes.kira.core

import best.spaghetcodes.kira.bot.BlitzKit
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
    var lobbyOnStop: Boolean
    var winSneak: Boolean
    var tauntSneak: Boolean
    var rodDefence: Boolean
    var recoilJump: Boolean
    var idleGuard: Boolean
    var bowSpin: Boolean
    var jumpSpin: Boolean
    var airPunch: Boolean
    var greeting: Boolean
    var winSpin: Boolean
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
    var wTapChance: Int

    // --- Hit & Block
    var hitBlock: Boolean
    var hitBlockMode: Int
    var hitBlockChance: Int
    var hitBlockMinHits: Int
    var hitBlockMaxHits: Int

    // --- Enchaînement des parties
    var requeueMode: String
    var requeueDelayMs: Int
    var requeueDelayAfterLossMs: Int
    var rqNoGame: Int
    var enableModeRotation: Boolean
    var smartRotation: Boolean
    var modeRotationGames: Int
    var rotationModes: String

    /** Noms des kits à jouer en Blitz, séparés par des virgules. Vide : le bot garde le kit que le joueur a pris. */
    var blitzKits: String

    /** Kit du Blitz au hasard, parmi [randomKits]. [blitzKits] garde alors sa valeur, pour le jour où le hasard est coupé. */
    var randomBlitzKit: Boolean

    /** Avec [randomBlitzKit] : le hasard teste chaque kit, puis préfère ceux qui gagnent et écarte ceux qui perdent toujours. */
    var smartBlitzKit: Boolean

    /** Noms des kits que le hasard ne doit pas donner, séparés par des virgules. */
    var excludedBlitzKits: String

    // --- Arrêt automatique
    var disconnectAfterGames: Int
    var disconnectAfterMinutes: Int
    var antiBug: Boolean

    // --- Messages
    var sendStartMessage: Boolean
    var startMessage: String

    /** Les messages de début ajoutés au premier, un par ligne. À part, pour qu'une ancienne version lise encore [startMessage]. */
    var moreStartMessages: String
    var startMessageDelay: Int
    var sendAutoGG: Boolean
    var ggMessage: String
    var moreGgMessages: String
    var ggDelay: Int

    /** N'est plus dans le menu, car le bot n'écrit plus de lui-même dans le chat. L'option « Anti-détection » en tient encore compte. */
    var disableChatMessages: Boolean

    // --- Affichage
    var showStatsOverlay: Boolean
    var hudX: Float
    var hudY: Float
    var hudScale: Float
    var hudDetails: Boolean
    var oldSword: Boolean
    var cinematicCamera: Boolean
    var cameraDistance: Float
    var interfaceScale: Int
    var interfaceAnimations: Boolean

    // --- Suivi et outils externes
    var trackOwnGames: Boolean
    var recordDuels: Boolean
    var remoteMonitoringEnabled: Boolean

    /** À appeler après un changement. */
    fun save() {}

    /** Le mode choisi (Classic si la valeur enregistrée n'existe pas). */
    var mode: BotMode
        get() = BotMode.byIndex(currentBot) ?: BotMode.CLASSIC
        set(value) {
            currentBot = value.ordinal
        }

    /** Les modes de la rotation, dans l'ordre de la page d'accueil et sans doublon. */
    var rotation: List<BotMode>
        get() = rotationModes.split(",").mapNotNull { BotMode.byName(it) }.distinct().sorted()
        set(value) {
            rotationModes = value.distinct().joinToString(",") { it.displayName }
        }

    /** Les kits à jouer en Blitz, dans l'ordre de la page d'accueil et sans doublon. */
    var playedKits: List<BlitzKit>
        get() = blitzKits.split(",").mapNotNull { BlitzKit.byName(it) }.distinct().sorted()
        set(value) {
            blitzKits = value.distinct().joinToString(",") { it.displayName }
        }

    /** Les kits que le hasard peut donner. Il y en a toujours au moins un : si tous sont exclus, aucun ne l'est. */
    var randomKits: List<BlitzKit>
        get() {
            val excluded = excludedBlitzKits.split(",").mapNotNull { BlitzKit.byName(it) }.toSet()
            return BlitzKit.values().filter { it !in excluded }.ifEmpty { BlitzKit.values().toList() }
        }
        set(value) {
            excludedBlitzKits = BlitzKit.values().filter { it !in value }.joinToString(",") { it.displayName }
        }

    /** Tous les messages de début, dans l'ordre du menu. Il y en a toujours au moins un, parfois vide. */
    var startMessages: List<String>
        get() = listOf(startMessage) + readLines(moreStartMessages)
        set(value) {
            startMessage = value.firstOrNull().orEmpty()
            moreStartMessages = writeLines(value.drop(1))
        }

    /** Comme [startMessages], pour la fin du combat. */
    var ggMessages: List<String>
        get() = listOf(ggMessage) + readLines(moreGgMessages)
        set(value) {
            ggMessage = value.firstOrNull().orEmpty()
            moreGgMessages = writeLines(value.drop(1))
        }

    /** Les modes choisis à l'accueil : un seul, ou plusieurs entre lesquels le bot change tout seul. */
    var playedModes: List<BotMode>
        get() = rotation.takeIf { enableModeRotation && it.isNotEmpty() } ?: listOf(mode)
        set(value) {
            enableModeRotation = value.size > 1
            if (enableModeRotation) rotation = value
        }

    /** Joue ce mode : seul, sauf s'il fait déjà partie de [playedModes]. */
    fun choose(mode: BotMode) {
        if (mode !in playedModes) playedModes = listOf(mode)
        this.mode = mode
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

    /** Chaque ligne finit par un retour, pour qu'une seule ligne vide ne se confonde pas avec aucune. */
    private fun writeLines(lines: List<String>): String = lines.joinToString("") { "$it\n" }

    private fun readLines(text: String): List<String> = if (text.isEmpty()) emptyList() else text.removeSuffix("\n").split("\n")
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
    override var lobbyOnStop = true
    override var winSneak = false
    override var tauntSneak = true
    override var rodDefence = true
    override var recoilJump = true
    override var idleGuard = false
    override var bowSpin = true
    override var jumpSpin = true
    override var airPunch = true
    override var greeting = true
    override var winSpin = true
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
    override var wTapChance = 100

    override var hitBlock = false
    override var hitBlockMode = 0
    override var hitBlockChance = 50
    override var hitBlockMinHits = 2
    override var hitBlockMaxHits = 4

    override var requeueMode = RequeueMode.FAST.name
    override var requeueDelayMs = 0
    override var requeueDelayAfterLossMs = 5000
    override var rqNoGame = 30
    override var enableModeRotation = false
    override var smartRotation = true
    override var modeRotationGames = 5
    override var rotationModes = "Classic,ClassicV2,OP"
    override var blitzKits = ""
    override var randomBlitzKit = false
    override var smartBlitzKit = false
    override var excludedBlitzKits = ""

    override var disconnectAfterGames = 0
    override var disconnectAfterMinutes = 0
    override var antiBug = false

    override var sendStartMessage = false
    override var startMessage = "gl"
    override var moreStartMessages = ""
    override var startMessageDelay = 100
    override var sendAutoGG = true
    override var ggMessage = "gg"
    override var moreGgMessages = ""
    override var ggDelay = 100
    override var disableChatMessages = false

    override var showStatsOverlay = true
    override var hudX = 0f
    override var hudY = 0f
    override var hudScale = 1f
    override var hudDetails = true
    override var oldSword = true
    override var cinematicCamera = false
    override var cameraDistance = 1f
    override var interfaceScale = 0
    override var interfaceAnimations = true

    override var trackOwnGames = true
    override var recordDuels = true
    override var remoteMonitoringEnabled = false
}
