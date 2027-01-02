package best.spaghetcodes.kira.gui.settings

import best.spaghetcodes.kira.bot.player.CadenceCurve
import best.spaghetcodes.kira.bot.player.CadenceSettings
import best.spaghetcodes.kira.core.HitBlockMode
import best.spaghetcodes.kira.core.RequeueMode
import best.spaghetcodes.kira.core.Settings
import best.spaghetcodes.kira.gui.render.Icon
import best.spaghetcodes.kira.gui.settings.Setting.Choice
import best.spaghetcodes.kira.gui.settings.Setting.ClickPreview
import best.spaghetcodes.kira.gui.settings.Setting.Companion.decimalSlider
import best.spaghetcodes.kira.gui.settings.Setting.Companion.slider
import best.spaghetcodes.kira.gui.settings.Setting.HudPosition
import best.spaghetcodes.kira.gui.settings.Setting.Messages
import best.spaghetcodes.kira.gui.settings.Setting.Range
import best.spaghetcodes.kira.gui.settings.Setting.Switch

/** Réglages réunis dans un même encadré. Le titre est le texte `kira.section.<id>`. */
class SettingsSection(val id: String, val icon: Icon, vararg settings: Setting) {
    val settings: List<Setting> = settings.toList()
}

/** Tous les réglages du menu, page par page : où ils sont, comment ils se règlent et quand ils servent. */
object SettingsCatalog {

    val combat = listOf(
        SettingsSection(
            "clicks", Icon.CLICK,
            Switch(Settings::kiraHit),
            Range("clicksPerSecond", Settings::minCPS, Settings::maxCPS, ValueScale.steps(1..25), ValueUnit.CLICKS) { it.kiraHit },
            Switch(Settings::progressiveClicks) { it.kiraHit },
            slider(Settings::clickStartCPS, ValueScale.steps(1..CadenceCurve.ENGINE_MAX_CPS), ValueUnit.CLICKS, ::accelerates),
            slider(
                Settings::clickAccelMs, ValueScale.steps(CadenceSettings.MIN_ACCEL_MS..CadenceSettings.MAX_ACCEL_MS, 50),
                ValueUnit.MILLISECONDS, ::accelerates
            ),
            slider(
                Settings::clickDecelMs, ValueScale.steps(CadenceSettings.MIN_DECEL_MS..CadenceSettings.MAX_DECEL_MS, 100),
                ValueUnit.MILLISECONDS, ::accelerates
            ),
            ClickPreview(::accelerates),
            slider(Settings::maxDistanceAttack, ValueScale.steps(3..6), ValueUnit.BLOCKS) { it.kiraHit },
            slider(Settings::wTapChance, ValueScale.steps(0..100, 5), ValueUnit.PERCENT) { it.kiraHit }
        ),
        SettingsSection(
            "aim", Icon.CROSSHAIR,
            slider(Settings::lookSpeedHorizontal, ValueScale.steps(1..50), ValueUnit.DEGREES),
            slider(Settings::lookSpeedVertical, ValueScale.steps(1..50), ValueUnit.DEGREES),
            decimalSlider(Settings::lookRand, ValueScale.steps(0f, 2f, 0.05f), ValueUnit.DECIMAL_DEGREES),
            slider(Settings::maxDistanceLook, ValueScale.steps(10..200, 5), ValueUnit.BLOCKS)
        ),
        SettingsSection(
            "hitBlock", Icon.SHIELD,
            Switch(Settings::hitBlock),
            Choice(
                "hitBlockMode", listOf("chance", "hits", "prediction"),
                { it.blockMode.ordinal }, { s, i -> s.hitBlockMode = i }
            ) { it.hitBlock },
            slider(Settings::hitBlockChance, ValueScale.steps(0..100, 5), ValueUnit.PERCENT) {
                it.hitBlock && it.blockMode == HitBlockMode.CHANCE
            },
            Range("hitsBeforeBlock", Settings::hitBlockMinHits, Settings::hitBlockMaxHits, ValueScale.steps(1..10), ValueUnit.HITS) {
                it.hitBlock && it.blockMode == HitBlockMode.HITS
            }
        ),
        SettingsSection(
            "attitude", Icon.FIST,
            Switch(Settings::recoilJump), Switch(Settings::idleGuard), Switch(Settings::rodDefence)
        ),
        SettingsSection(
            "style", Icon.CROWN,
            Switch(Settings::greeting), Switch(Settings::airPunch), Switch(Settings::jumpSpin), Switch(Settings::bowSpin),
            Switch(Settings::rideDonkey), Switch(Settings::tauntSneak), Switch(Settings::winSneak), Switch(Settings::winSpin)
        ),
        SettingsSection("boxing", Icon.BOXING_GLOVE, Switch(Settings::boxingFish))
    )

    val automation = listOf(
        SettingsSection(
            "requeue", Icon.REPEAT,
            Choice(
                "requeueMode", listOf("fast", "paper"),
                { it.requeue.ordinal }, { s, i -> s.requeue = RequeueMode.values()[i] }
            ),
            slider(Settings::requeueDelayMs, ValueScale.steps(0..10_000, 250), ValueUnit.MILLISECONDS),
            slider(Settings::requeueDelayAfterLossMs, ValueScale.steps(0..10_000, 250), ValueUnit.MILLISECONDS),
            slider(Settings::rqNoGame, ValueScale.steps(15..120, 5), ValueUnit.SECONDS)
        ),
        SettingsSection(
            "rotation", Icon.ARROW_RIGHT,
            Choice(
                "rotationStyle", listOf("smart", "order"),
                { if (it.smartRotation) 0 else 1 }, { s, i -> s.smartRotation = i == 0 }
            ),
            slider(
                Settings::modeRotationGames, ValueScale.of(1, 2, 3, 4, 5, 6, 8, 10, 15, 20, 30, 50, 100, 200, 500, 1000), ValueUnit.GAMES
            ) { !it.smartRotation }
        ),
        SettingsSection(
            "autoStop", Icon.POWER,
            slider(
                Settings::disconnectAfterGames,
                ValueScale.of(0, 5, 10, 20, 30, 50, 75, 100, 150, 200, 300, 500, 1000, 2000, 5000, 10_000), ValueUnit.GAMES_OR_NEVER
            ),
            slider(
                Settings::disconnectAfterMinutes,
                ValueScale.of(0, 15, 30, 45, 60, 90, 120, 150, 180, 240, 300, 360, 420, 500), ValueUnit.MINUTES_OR_NEVER
            ),
            Switch(Settings::antiBug)
        ),
        SettingsSection(
            "messages", Icon.CHAT,
            Switch(Settings::sendStartMessage),
            Messages("startMessage", Settings::startMessages) { it.sendStartMessage },
            slider(Settings::startMessageDelay, ValueScale.steps(50..3000, 50), ValueUnit.MILLISECONDS) { it.sendStartMessage },
            Switch(Settings::sendAutoGG),
            Messages("ggMessage", Settings::ggMessages) { it.sendAutoGG },
            slider(Settings::ggDelay, ValueScale.steps(50..3000, 50), ValueUnit.MILLISECONDS) { it.sendAutoGG }
        ),
        SettingsSection(
            "waiting", Icon.HOURGLASS,
            Switch(Settings::lobbyOnStop),
            Switch(Settings::lobbyMovement),
            Switch(Settings::antiDetection)
        )
    )

    val display = listOf(
        SettingsSection(
            "hud", Icon.CHART,
            Switch(Settings::showStatsOverlay),
            Switch(Settings::hudDetails) { it.showStatsOverlay },
            decimalSlider(Settings::hudScale, ValueScale.steps(0.5f, 2f, 0.1f), ValueUnit.SCALE) { it.showStatsOverlay },
            HudPosition { it.showStatsOverlay }
        ),
        SettingsSection("sword", Icon.SWORD, Switch(Settings::oldSword)),
        SettingsSection(
            "camera", Icon.CAMERA,
            Switch(Settings::cinematicCamera),
            decimalSlider(Settings::cameraDistance, ValueScale.steps(0.6f, 1.6f, 0.1f), ValueUnit.SCALE) { it.cinematicCamera }
        ),
        SettingsSection(
            "menu", Icon.MONITOR,
            Choice(
                "interfaceScale", listOf("small", "normal", "large"),
                { it.interfaceScale.coerceIn(-1, 1) + 1 }, { s, i -> s.interfaceScale = i - 1 }
            ),
            Switch(Settings::interfaceAnimations)
        ),
        SettingsSection(
            "tracking", Icon.PULSE,
            Switch(Settings::trackOwnGames),
            Switch(Settings::recordDuels),
            Switch(Settings::remoteMonitoringEnabled)
        )
    )

    /** Montré en haut de la page « Apprentissage ». */
    val learning = Switch(Settings::enableTuner)

    val sections = combat + automation + display

    val all: List<Setting> = sections.flatMap { it.settings } + learning

    fun fit(settings: Settings) = all.forEach { it.fit(settings) }

    private fun accelerates(settings: Settings) = settings.kiraHit && settings.progressiveClicks
}
