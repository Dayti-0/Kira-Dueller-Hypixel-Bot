package best.spaghetcodes.kira.bot.tuning

import kotlin.math.round
import kotlin.reflect.KProperty

/**
 * Un réglage de stratégie que l'apprentissage peut faire varier entre [min] et [max].
 *
 * [key] est aussi le nom du réglage dans le fichier d'apprentissage.
 */
data class ParamSpec(
    val key: String,
    val min: Double,
    val max: Double,
    val step: Double,
    val default: Double
) {
    /** Un réglage fixe a toujours la même valeur : l'apprentissage n'y touche pas. */
    val isFixed: Boolean
        get() = min == max

    /** Valeur la plus proche qui respecte le pas et les bornes. */
    fun fit(value: Double): Double {
        val stepped = if (step > 0.0) round(value / step) * step else value
        return stepped.coerceIn(min, max)
    }
}

/** Les réglages d'un mode, et le fichier où l'apprentissage garde ses résultats. */
class ParamSpace(val fileName: String, val specs: List<ParamSpec>) {

    private val byKey = specs.associateBy { it.key }

    init {
        require(byKey.size == specs.size) { "Réglage en double dans $fileName" }
    }

    operator fun get(key: String): ParamSpec? = byKey[key]

    fun defaults(): ParamValues = ParamValues(specs.associate { it.key to it.default })
}

/** Liste de réglages, écrite sur une ligne chacun : nom, minimum, maximum, pas, valeur de départ. */
class ParamList internal constructor() {
    internal val specs = ArrayList<ParamSpec>()

    fun param(key: String, min: Number, max: Number, step: Number, default: Number) {
        specs += ParamSpec(key, min.toDouble(), max.toDouble(), step.toDouble(), default.toDouble())
    }

    fun fixed(key: String, value: Number) = param(key, value, value, 0, value)
}

fun paramSpace(fileName: String, build: ParamList.() -> Unit): ParamSpace =
    ParamSpace(fileName, ParamList().apply(build).specs)

/**
 * Les valeurs retenues pour une partie.
 *
 * Une propriété déléguée lit la valeur qui porte son nom : `val rodCooldown by values.int`.
 */
class ParamValues(private val values: Map<String, Double>) {

    /** Les mêmes valeurs, sauf celles de [changes]. */
    operator fun plus(changes: Map<String, Double>) = ParamValues(values + changes)

    val float = Reader { it.toFloat() }
    val int = Reader { round(it).toInt() }
    val double = Reader { it }

    /** Deux réglages « minimum » et « maximum » appris séparément peuvent se croiser : la plage reste dans l'ordre. */
    fun ints(minKey: String, maxKey: String): IntRange {
        val a = round(get(minKey)).toInt()
        val b = round(get(maxKey)).toInt()
        return minOf(a, b)..maxOf(a, b)
    }

    fun floats(minKey: String, maxKey: String): ClosedFloatingPointRange<Float> {
        val a = get(minKey).toFloat()
        val b = get(maxKey).toFloat()
        return minOf(a, b)..maxOf(a, b)
    }

    operator fun get(key: String): Double = values[key] ?: throw IllegalArgumentException("Réglage inconnu : $key")

    inner class Reader<T>(private val convert: (Double) -> T) {
        operator fun provideDelegate(owner: Any?, property: KProperty<*>): Lazy<T> = lazyOf(convert(get(property.name)))
    }
}
