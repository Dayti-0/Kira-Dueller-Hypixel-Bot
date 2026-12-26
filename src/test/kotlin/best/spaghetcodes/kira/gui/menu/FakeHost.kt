package best.spaghetcodes.kira.gui.menu

import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.bot.Phase
import best.spaghetcodes.kira.bot.bots.playbook
import best.spaghetcodes.kira.bot.player.ArrowFlight
import best.spaghetcodes.kira.bot.tuning.ArrowShot
import best.spaghetcodes.kira.bot.tuning.BowCalibration
import best.spaghetcodes.kira.bot.tuning.Tuner
import best.spaghetcodes.kira.core.DefaultSettings
import best.spaghetcodes.kira.core.HealthCheck
import best.spaghetcodes.kira.core.HealthCheck.State
import best.spaghetcodes.kira.utils.tr
import java.io.File
import java.util.Random

/** Remplace le jeu et le bot derrière le menu. */
class FakeHost(private val folder: File) : MenuHost {

    class CountedSettings : DefaultSettings() {
        var saves = 0
        override fun save() {
            saves++
        }
    }

    override val settings = CountedSettings()
    var isRunning = false
    var runningMs = 3_912_000L
    var isClosed = false
    val calls = ArrayList<String>()

    override val status: BotStatus
        get() = if (isRunning) {
            BotStatus(true, Phase.PLAYING, settings.mode, OPPONENT, runningMs)
        } else {
            BotStatus(false, Phase.LOBBY, settings.mode, null, runningMs)
        }

    override val toggleKey = "SEMICOLON"

    /** Les plus longs de ceux que [best.spaghetcodes.kira.core.Diagnostics] peut donner. */
    override val healthChecks: List<HealthCheck>
        get() = listOf(
            HealthCheck(State.OK, tr("kira.check.versions"), tr("kira.check.versions.detail", "2.0.0", "1.8.9", "11.15.1.2318")),
            HealthCheck(State.WARNING, tr("kira.check.gameKeys"), tr("kira.check.gameKeys.missing", "Sprinter, S'accroupir")),
            HealthCheck(State.WARNING, tr("kira.check.shortcuts"), tr("kira.check.shortcuts.conflict", "MAJ DROITE", "Menu de Kira")),
            HealthCheck(State.INFO, tr("kira.check.server"), tr("kira.check.server.other")),
            HealthCheck(State.WARNING, tr("kira.check.files"), tr("kira.check.files.blocked")),
            HealthCheck(State.WARNING, tr("kira.check.errors"), tr("kira.check.errors.some", 12)),
            HealthCheck(State.INFO, tr("kira.check.memory"), tr("kira.check.memory.detail", 1812, 4096))
        )

    override val bowAim by lazy { BowCalibration(File(folder, "bow_aim.json")) }

    /** Tire [count] flèches qui passent toutes trop bas, de plus en plus avec la distance. */
    fun shootArrows(count: Int) {
        repeat(count) { i ->
            val distance = 8.0 + i * 7 % 30
            val shot = ArrowShot(distance, bowAim.at(distance), velocityX = 0.2, velocityZ = 0.0)
            val height = ArrowFlight.BODY_CENTER + shot.correction.height - distance / 100
            bowAim.record(shot, ArrowFlight(0.0, 0.0, 0.0, 0.0, 0.0, 3.0), ArrowFlight.Pass(10.0, 0.1, height, 0.0), isHit = i % 3 != 0)
        }
    }

    private val tuners = HashMap<BotMode, Tuner>()

    override fun tuner(mode: BotMode): Tuner =
        tuners.getOrPut(mode) { Tuner(mode.playbook.params, File(folder, mode.playbook.params.fileName), Random(5)) }

    /** Fait jouer [games] parties à l'apprentissage, gagnées ou perdues au hasard. */
    fun train(mode: BotMode, games: Int) {
        val random = Random(3)
        repeat(games) {
            val won = random.nextInt(100) < 58
            tuner(mode).newTrial().finish(won, if (won) 0.9 else 0.2)
        }
    }

    override fun toggleBot() {
        isRunning = !isRunning
    }

    override fun chooseMode(mode: BotMode) {
        settings.mode = mode
    }

    override fun openHudEditor() {
        calls += "hudEditor"
    }

    override fun openFolder() {
        calls += "folder"
    }

    override fun copyReport() {
        calls += "report"
    }

    override fun close() {
        isClosed = true
    }

    companion object {
        /** Un pseudo aussi long que Minecraft le permet. */
        const val OPPONENT = "xXx_LongName_xXx"
    }
}
