package best.spaghetcodes.kira.core

import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.utils.Background
import best.spaghetcodes.kira.utils.SafeFiles
import java.io.File
import java.io.IOException
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/**
 * Les réglages, enregistrés dans kira.toml.
 *
 * Changer une section ou une clé ferait perdre la valeur choisie par le joueur : ce sont celles de la
 * version 1. Les libellés et les bornes affichés par le menu sont dans SettingsCatalog.
 */
class Config(private val file: File) : Settings {

    private val defaults = DefaultSettings()
    private val toml = read()

    /** Ce que contient le fichier, pour ne l'écrire que si quelque chose a changé. */
    @Volatile
    private var savedText: String? = null

    // --- Bot
    override var currentBot by saved(GENERAL, "current_bot", defaults.currentBot)
    override var enableTuner by saved(GENERAL, "tuner", defaults.enableTuner)
    override var lobbyMovement by saved(GENERAL, "lobby_movement", defaults.lobbyMovement)
    override var winSneak by saved(GENERAL, "win_sneak", defaults.winSneak)
    override var tauntSneak by saved(GENERAL, "taunt_sneak", defaults.tauntSneak)
    override var antiDetection by saved(MISC, "anti_detection", defaults.antiDetection)
    override var boxingFish by saved(MISC, "boxing_fish", defaults.boxingFish)

    // --- Clics et visée
    override var kiraHit by saved(COMBAT, "kira_hit", defaults.kiraHit)
    override var minCPS by saved(COMBAT, "min_cps", defaults.minCPS)
    override var maxCPS by saved(COMBAT, "max_cps", defaults.maxCPS)
    override var progressiveClicks by saved(COMBAT, "progressive_clicks", defaults.progressiveClicks)
    override var clickStartCPS by saved(COMBAT, "click_start_cps", defaults.clickStartCPS)
    override var clickAccelMs by saved(COMBAT, "click_acceleration", defaults.clickAccelMs)
    override var clickDecelMs by saved(COMBAT, "click_deceleration", defaults.clickDecelMs)
    override var lookSpeedHorizontal by saved(COMBAT, "horizontal_look_speed", defaults.lookSpeedHorizontal)
    override var lookSpeedVertical by saved(COMBAT, "vertical_look_speed", defaults.lookSpeedVertical)
    override var lookRand by saved(COMBAT, "look_randomization", defaults.lookRand)
    override var maxDistanceLook by saved(COMBAT, "max_look_distance", defaults.maxDistanceLook)
    override var maxDistanceAttack by saved(COMBAT, "max_attack_distance", defaults.maxDistanceAttack)

    // --- Hit & Block
    override var hitBlock by saved(COMBAT, "hit_&_block", defaults.hitBlock)
    override var hitBlockMode by saved(COMBAT, "hit_&_block_mode", defaults.hitBlockMode)
    override var hitBlockChance by saved(COMBAT, "hit_&_block_chance", defaults.hitBlockChance)
    override var hitBlockMinHits by saved(COMBAT, "hit_&_block_min_hits", defaults.hitBlockMinHits)
    override var hitBlockMaxHits by saved(COMBAT, "hit_&_block_max_hits", defaults.hitBlockMaxHits)
    override var hitBlockTradeDistance by saved(COMBAT, "h&b_trade_distance", defaults.hitBlockTradeDistance)
    override var hitBlockDurationTicks by saved(COMBAT, "h&b_block_duration_(ticks)", defaults.hitBlockDurationTicks)
    override var hitBlockComboTicks by saved(COMBAT, "h&b_combo_ticks", defaults.hitBlockComboTicks)
    override var recentHitSelfTicks by saved(COMBAT, "h&b_recent_self_hit_(ticks)", defaults.recentHitSelfTicks)
    override var recentHitTargetTicks by saved(COMBAT, "h&b_recent_target_hit_(ticks)", defaults.recentHitTargetTicks)

    // --- Enchaînement des parties
    override var requeueMode by saved(REQUEUE, "requeue_mode", defaults.requeueMode)
    override var requeueDelayMs by saved(REQUEUE, "requeue_delay", defaults.requeueDelayMs)
    override var requeueDelayAfterLossMs by saved(REQUEUE, "requeue_delay_after_loss", defaults.requeueDelayAfterLossMs)
    override var rqNoGame by saved(REQUEUE, "requeue_after_no_game", defaults.rqNoGame)
    override var enableModeRotation by saved(GENERAL, "mode_rotation", defaults.enableModeRotation)
    override var modeRotationGames by saved(GENERAL, "games_per_mode", defaults.modeRotationGames)
    override var rotationModes by saved(GENERAL, "rotation_modes", oldRotation() ?: defaults.rotationModes)

    // --- Arrêt automatique
    override var disconnectAfterGames by saved(GENERAL, "disconnect_after_x_games", defaults.disconnectAfterGames)
    override var disconnectAfterMinutes by saved(GENERAL, "disconnect_after_x_minutes", defaults.disconnectAfterMinutes)
    override var antiBug by saved(GENERAL, "anti_bug", defaults.antiBug)

    // --- Messages
    override var sendStartMessage by saved(AUTO_GG, "game_start_message", defaults.sendStartMessage)
    override var startMessage by saved(AUTO_GG, "start_message", defaults.startMessage)
    override var startMessageDelay by saved(AUTO_GG, "start_message_delay", defaults.startMessageDelay)
    override var sendAutoGG by saved(AUTO_GG, "enable_autogg", defaults.sendAutoGG)
    override var ggMessage by saved(AUTO_GG, "autogg_message", defaults.ggMessage)
    override var ggDelay by saved(AUTO_GG, "autogg_delay", defaults.ggDelay)
    override var disableChatMessages by saved(GENERAL, "disable_chat_messages", defaults.disableChatMessages)

    // --- Affichage
    override var showStatsOverlay by saved(GENERAL, "show_stats_overlay", defaults.showStatsOverlay)
    override var hudX by saved(DISPLAY, "overlay_x", defaults.hudX)
    override var hudY by saved(DISPLAY, "overlay_y", defaults.hudY)
    override var hudScale by saved(DISPLAY, "overlay_scale", defaults.hudScale)
    override var hudDetails by saved(DISPLAY, "overlay_details", defaults.hudDetails)
    override var oldSword by saved(DISPLAY, "old_sword", defaults.oldSword)
    override var cinematicCamera by saved(GENERAL, "mode_camera", defaults.cinematicCamera)
    override var interfaceScale by saved(DISPLAY, "interface_scale", defaults.interfaceScale)
    override var interfaceAnimations by saved(DISPLAY, "interface_animations", defaults.interfaceAnimations)

    // --- Suivi et outils externes
    override var trackOwnGames by saved(GENERAL, "track_own_games", defaults.trackOwnGames)
    override var remoteMonitoringEnabled by saved(GENERAL, "remote_monitoring", defaults.remoteMonitoringEnabled)

    init {
        save()
    }

    /** Enregistre en arrière-plan. */
    override fun save() {
        val text = toml.toString()
        if (text == savedText) return
        savedText = text
        Background.run {
            try {
                SafeFiles.write(file, text)
            } catch (e: IOException) {
                savedText = null
                throw e
            }
        }
    }

    private fun read(): TomlFile {
        if (!file.exists()) return TomlFile.parse("")
        val content = try {
            TomlFile.parse(file.readText())
        } catch (e: IOException) {
            KiraLog.error("Lecture de ${file.name} impossible", e)
            null
        }
        if (content == null || content.isDamaged) SafeFiles.setAside(file)
        return content ?: TomlFile.parse("")
    }

    /** La version 1 n'avait que trois places dans la rotation, chacune avec le numéro d'un mode. */
    private fun oldRotation(): String? {
        val modes = (1..3).mapNotNull { place ->
            (toml[GENERAL, "rotation_mode_$place"] as? Number)?.let { BotMode.byIndex(it.toInt()) }
        }
        return modes.distinct().joinToString(",") { it.displayName }.ifEmpty { null }
    }

    private fun <T : Any> saved(section: String, key: String, default: T): ReadWriteProperty<Any?, T> =
        SavedValue(section, key, default)

    /** Un réglage gardé dans [toml]. S'il y manque ou n'a pas le bon type, prend la valeur [default]. */
    private inner class SavedValue<T : Any>(
        private val section: String, private val key: String, default: T
    ) : ReadWriteProperty<Any?, T> {

        private var value: T = convert(toml[section, key], default) ?: default.also { toml[section, key] = it }

        override fun getValue(thisRef: Any?, property: KProperty<*>): T = value

        override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
            if (value == this.value) return
            this.value = value
            toml[section, key] = value
        }
    }

    private companion object {
        const val GENERAL = "general"
        const val COMBAT = "combat"
        const val REQUEUE = "auto_requeue"
        const val AUTO_GG = "autogg"
        const val MISC = "misc"
        const val DISPLAY = "display"

        /** [raw] dans le type de [example], ou null si ce n'est pas possible. */
        @Suppress("UNCHECKED_CAST")
        fun <T : Any> convert(raw: Any?, example: T): T? = when (example) {
            is Int -> (raw as? Number)?.toInt()
            is Float -> (raw as? Number)?.toFloat()
            else -> raw?.takeIf { it.javaClass == example.javaClass }
        } as T?
    }
}
