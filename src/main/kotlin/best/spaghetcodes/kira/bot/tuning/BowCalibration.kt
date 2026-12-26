package best.spaghetcodes.kira.bot.tuning

import best.spaghetcodes.kira.bot.player.ArrowFlight
import best.spaghetcodes.kira.utils.Background
import best.spaghetcodes.kira.utils.SafeFiles
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import java.io.File
import kotlin.math.exp

/** Ce qu'il faut ajouter à la visée calculée : [height] blocs plus haut, et [lead] ticks d'avance en plus. */
class BowCorrection(val height: Double, val lead: Double) {
    companion object {
        val NONE = BowCorrection(0.0, 0.0)
    }
}

/**
 * Ce qui a servi à viser une flèche.
 *
 * @property distance distance à laquelle elle devait rencontrer l'adversaire
 * @property velocityX déplacement de l'adversaire à chaque tick, comme [velocityZ]
 */
class ArrowShot(val distance: Double, val correction: BowCorrection, val velocityX: Double, val velocityZ: Double)

/**
 * Corrige la visée à l'arc d'après les flèches déjà tirées, quel que soit le mode.
 *
 * Chaque flèche dit de combien il aurait fallu viser plus haut et plus en avant. À une distance donnée, la
 * correction est la moyenne de ce qu'ont demandé les flèches tirées d'à peu près aussi loin, les plus
 * récentes comptant davantage. Tant qu'il y en a peu, elle reste proche de zéro : c'est la visée calculée
 * qui décide.
 */
class BowCalibration(private val file: File) {

    /** La correction qu'aurait demandée une flèche. [leadWeight] dit combien elle renseigne sur l'avance à prendre. */
    private class Sample(val distance: Double, val height: Double, val lead: Double, val leadWeight: Double, val isHit: Boolean)

    private val samples = ArrayDeque<Sample>()
    private var hasChanged = false

    /** Flèches suivies depuis le début. */
    var arrows = 0
        private set

    /** Part des dernières flèches qui ont touché, ou null sans flèche. */
    val hitRate: Float?
        get() = if (samples.isEmpty()) null else samples.count { it.isHit }.toFloat() / samples.size

    init {
        load()
    }

    fun at(distance: Double): BowCorrection {
        if (samples.isEmpty()) return BowCorrection.NONE
        var weights = PRIOR_ARROWS
        var height = 0.0
        var leadWeights = PRIOR_ARROWS * USUAL_SPEED * USUAL_SPEED
        var lead = 0.0
        var recency = 1.0
        for (i in samples.indices.reversed()) {
            val sample = samples[i]
            val gap = (sample.distance - distance) / SIMILAR_DISTANCE
            val weight = recency * exp(-gap * gap / 2)
            weights += weight
            height += weight * sample.height
            leadWeights += weight * sample.leadWeight
            lead += weight * sample.leadWeight * sample.lead
            recency *= MEMORY
        }
        return BowCorrection(height / weights, lead / leadWeights)
    }

    /** Retient où est passée une flèche. */
    fun record(shot: ArrowShot, flight: ArrowFlight, pass: ArrowFlight.Pass, isHit: Boolean) {
        val tooLow = (ArrowFlight.BODY_CENTER - pass.height).coerceIn(-MAX_MISS, MAX_MISS)

        // Seul un déplacement de côté renseigne sur l'avance à prendre
        val along = shot.velocityX * flight.directionX + shot.velocityZ * flight.directionZ
        val sideX = shot.velocityX - along * flight.directionX
        val sideZ = shot.velocityZ - along * flight.directionZ
        val weight = sideX * sideX + sideZ * sideZ
        val tooFarAhead = if (weight < MIN_WEIGHT) 0.0 else (pass.dx * sideX + pass.dz * sideZ) / weight

        samples += Sample(shot.distance, shot.correction.height + tooLow, shot.correction.lead - tooFarAhead, weight, isHit)
        while (samples.size > MAX_SAMPLES) samples.removeFirst()
        arrows++
        hasChanged = true
    }

    /** À appeler à la fin d'un combat. */
    fun save() {
        if (!hasChanged) return
        hasChanged = false
        val json = toJson()
        Background.run { SafeFiles.write(file, json) }
    }

    /** Oublie tout. L'ancien fichier est gardé à côté. */
    fun reset() {
        SafeFiles.keepCopy(file)
        samples.clear()
        arrows = 0
        hasChanged = true
        save()
    }

    private fun toJson(): String {
        val flights = JsonArray()
        for (sample in samples) {
            val line = JsonArray()
            listOf(sample.distance, sample.height, sample.lead, sample.leadWeight).forEach { line.add(JsonPrimitive(it)) }
            line.add(JsonPrimitive(sample.isHit))
            flights.add(line)
        }
        val root = JsonObject()
        root.addProperty("arrows", arrows)
        root.add("flights", flights)
        return Gson().toJson(root)
    }

    private fun load() {
        readJson(file) { root ->
            // Sans « flights », le fichier vient d'une version qui croyait ses flèches plus hautes qu'elles n'étaient
            val flights = root["flights"]?.asJsonArray ?: return@readJson
            val saved = flights.map { it.asJsonArray }.map {
                Sample(it[0].asDouble, it[1].asDouble, it[2].asDouble, it[3].asDouble, it[4].asBoolean)
            }
            arrows = root["arrows"].asInt
            samples += saved.takeLast(MAX_SAMPLES)
        }
    }

    private companion object {
        const val MAX_SAMPLES = 60

        /** Ce que pèse la visée calculée, en nombre de flèches, face à ce qui a été observé. */
        const val PRIOR_ARROWS = 3.0

        /** Poids gardé par une flèche à chaque nouvelle : la correction suit un changement de serveur ou de connexion. */
        const val MEMORY = 0.97

        /** Deux tirs dont la distance diffère de moins que ça demandent à peu près la même correction. */
        const val SIMILAR_DISTANCE = 6.0

        /** Au-delà, l'adversaire a sauté, est tombé ou a été projeté : ce n'est plus la visée qui est en cause. */
        const val MAX_MISS = 1.5

        /** Vitesse d'un joueur qui se décale, en blocs par tick. */
        const val USUAL_SPEED = 0.2

        /** Sous un millième de bloc par tick, l'adversaire ne se décale pas. */
        const val MIN_WEIGHT = 1e-6
    }
}
