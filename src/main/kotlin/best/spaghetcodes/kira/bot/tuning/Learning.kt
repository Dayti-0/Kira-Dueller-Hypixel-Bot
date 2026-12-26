package best.spaghetcodes.kira.bot.tuning

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.bot.bots.playbook
import java.io.File
import java.util.EnumMap

/** L'apprentissage de tous les modes et de la visée : un fichier chacun dans config/Kira/Tuner, lu au premier besoin. */
object Learning {

    private val tuners = EnumMap<BotMode, Tuner>(BotMode::class.java)

    /** La visée à l'arc, commune à tous les modes. */
    val bow by lazy { BowCalibration(File(Kira.tunerDir, "bow_aim.json")) }

    fun of(mode: BotMode): Tuner = tuners.getOrPut(mode) {
        val space = mode.playbook.params
        Tuner(space, File(Kira.tunerDir, space.fileName))
    }
}
