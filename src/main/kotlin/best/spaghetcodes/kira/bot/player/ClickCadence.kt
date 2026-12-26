package best.spaghetcodes.kira.bot.player

import best.spaghetcodes.kira.core.Settings
import best.spaghetcodes.kira.utils.RandomUtils
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Réglages de la montée en cadence.
 * [accelMs] : temps pour passer de [startCps] à la cible. [decelMs] : temps pour perdre tout l'élan.
 */
data class CadenceSettings(
    val minCps: Int,
    val maxCps: Int,
    val startCps: Int,
    val accelMs: Int,
    val decelMs: Int
) {
    /** Valeurs remises dans des bornes sûres (le fichier de config peut être modifié à la main). */
    fun sanitized(): CadenceSettings {
        val lo = minCps.coerceIn(1, CadenceCurve.ENGINE_MAX_CPS)
        return CadenceSettings(
            minCps = lo,
            maxCps = maxCps.coerceIn(lo, CadenceCurve.ENGINE_MAX_CPS),
            startCps = startCps.coerceIn(1, lo),
            accelMs = accelMs.coerceIn(MIN_ACCEL_MS, MAX_ACCEL_MS),
            decelMs = decelMs.coerceIn(MIN_DECEL_MS, MAX_DECEL_MS)
        )
    }

    companion object {
        const val MIN_ACCEL_MS = 50
        const val MAX_ACCEL_MS = 1000
        const val MIN_DECEL_MS = 100
        const val MAX_DECEL_MS = 3000

        fun of(settings: Settings): CadenceSettings {
            val target = settings.clicksPerSecond
            return CadenceSettings(
                target.first, target.last, settings.clickStartCPS, settings.clickAccelMs, settings.clickDecelMs
            ).sanitized()
        }
    }
}

/** Courbe de cadence, partagée par le clicker et par l'aperçu du menu. */
object CadenceCurve {

    /** Le jeu traite les attaques à 20 ticks par seconde : au plus un clic par tick. */
    const val ENGINE_MAX_CPS = 20

    private const val EASE_POWER = 1.5

    /**
     * Cadence pour un élan de 0 (froid) à 1 (lancé) : départ franc puis arrivée en douceur.
     * L'exposant 1,5 donne pour 5 -> 17 CPS en 250 ms : 5 / 8,4 / 11,4 / 14,0 / 15,9 / 17.
     */
    fun cpsAt(momentum: Double, startCps: Double, targetCps: Double): Double {
        val m = momentum.coerceIn(0.0, 1.0)
        val start = min(startCps, targetCps)
        return start + (targetCps - start) * (1.0 - (1.0 - m).pow(EASE_POWER))
    }

    fun momentumAfterEngaged(momentum: Double, elapsedMs: Double, settings: CadenceSettings): Double =
        min(1.0, momentum + elapsedMs / settings.accelMs)

    fun momentumAfterIdle(momentum: Double, elapsedMs: Double, settings: CadenceSettings): Double =
        max(0.0, momentum - elapsedMs / settings.decelMs)

    /** Aperçu du menu : une attaque depuis l'arrêt pendant [attackMs], puis une pause. */
    fun previewCps(timeMs: Double, attackMs: Int, targetCps: Int, settings: CadenceSettings): Double {
        val risen = momentumAfterEngaged(0.0, min(timeMs, attackMs.toDouble()), settings)
        val momentum = momentumAfterIdle(risen, max(0.0, timeMs - attackMs), settings)
        return cpsAt(momentum, settings.startCps.toDouble(), targetCps.toDouble())
    }
}

/**
 * Décide, une fois par tick, s'il faut cliquer.
 *
 * Deux grandeurs évoluent avec le temps réellement écoulé (horloge monotone) :
 * - l'élan, qui monte pendant l'attaque et redescend sinon ; il donne la cadence via [CadenceCurve] ;
 * - la phase, intégrale de la cadence : un clic part quand elle atteint 1. Le reste est reporté, donc la
 *   cadence moyenne est juste malgré l'arrondi au tick, mais ce report reste toujours inférieur à un clic.
 *
 * Ne dépend pas de Minecraft, ne bloque pas et ne crée aucun thread.
 */
class ClickCadence(
    private val randomInt: (Int, Int) -> Int = RandomUtils::randomIntInRange,
    private val randomDouble: (Double, Double) -> Double = RandomUtils::randomDoubleInRange
) {

    enum class Phase { IDLE, FIRST_ATTACK, RESUMED, SUSTAINED }

    var phase = Phase.IDLE
        private set
    var momentum = 0.0
        private set
    var currentCps = 0.0
        private set

    private var lastUpdateNs: Long? = null
    private var lastClickNs: Long? = null
    private var progress = 0.0
    private var threshold = 1.0
    private var targetCps = 0

    fun reset() {
        phase = Phase.IDLE
        momentum = 0.0
        currentCps = 0.0
        lastUpdateNs = null
        lastClickNs = null
        progress = 0.0
        threshold = 1.0
        targetCps = 0
    }

    /** @return true s'il faut cliquer pendant ce tick */
    fun update(nowNs: Long, engaged: Boolean, rawSettings: CadenceSettings): Boolean {
        val settings = rawSettings.sanitized()
        targetCps = if (targetCps == 0) {
            randomInt(settings.minCps, settings.maxCps)
        } else {
            targetCps.coerceIn(settings.minCps, settings.maxCps)
        }

        val elapsedMs = lastUpdateNs?.let { max(0L, nowNs - it) / NS_PER_MS } ?: 0.0
        lastUpdateNs = nowNs

        val wasEngaged = phase != Phase.IDLE
        // Au-delà de quelques ticks, le jeu était figé ou le bot éteint : ce temps compte comme une pause
        val activeMs = if (wasEngaged) min(elapsedMs, MAX_STEP_MS) else 0.0
        val idleMs = elapsedMs - activeMs
        val stalled = wasEngaged && idleMs > 0.0

        val before = momentum
        if (activeMs > 0.0) momentum = CadenceCurve.momentumAfterEngaged(momentum, activeMs, settings)
        if (idleMs > 0.0) momentum = CadenceCurve.momentumAfterIdle(momentum, idleMs, settings)
        // Trapèze : moyenne de la cadence entre le tick précédent et celui-ci
        val meanCps = (cps(before, settings) + cps(momentum, settings)) / 2.0
        progress += meanCps * elapsedMs / 1000.0

        if (!engaged) {
            // Pendant une pause, on mémorise au plus un clic à venir : jamais de rattrapage
            progress = min(progress, threshold)
            phase = Phase.IDLE
            currentCps = 0.0
            return false
        }

        if (!wasEngaged || stalled) {
            phase = if (momentum <= 0.0) Phase.FIRST_ATTACK else Phase.RESUMED
            // Première attaque : immédiate. Reprise : seulement si le délai depuis le dernier clic est passé
            progress = if (phase == Phase.FIRST_ATTACK) threshold else min(progress, threshold)
        }
        currentCps = cps(momentum, settings)

        val sinceClickMs = lastClickNs?.let { (nowNs - it) / NS_PER_MS } ?: Double.MAX_VALUE
        if (progress + EPSILON < threshold || sinceClickMs < MIN_CLICK_GAP_MS) return false

        progress = (progress - threshold).coerceIn(0.0, MAX_CARRY)
        lastClickNs = nowNs
        threshold = 1.0 + randomDouble(-INTERVAL_JITTER, INTERVAL_JITTER)
        // Même dérive douce que le clicker historique : la cible bouge de 1 CPS au plus par clic
        targetCps = (targetCps + randomInt(-1, 1)).coerceIn(settings.minCps, settings.maxCps)
        if (momentum >= 1.0) phase = Phase.SUSTAINED
        return true
    }

    private fun cps(momentum: Double, settings: CadenceSettings): Double =
        CadenceCurve.cpsAt(momentum, settings.startCps.toDouble(), targetCps.toDouble())

    private companion object {
        const val NS_PER_MS = 1_000_000.0
        const val EPSILON = 1e-9

        /** Deux ticks : assez pour les variations normales d'affichage. */
        const val MAX_STEP_MS = 100.0

        /** Après un gel, le jeu enchaîne plusieurs ticks d'un coup : un seul d'entre eux peut cliquer. */
        const val MIN_CLICK_GAP_MS = 25.0

        const val MAX_CARRY = 0.95
        const val INTERVAL_JITTER = 0.15
    }
}
