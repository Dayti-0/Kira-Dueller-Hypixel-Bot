package best.spaghetcodes.kira.gui.settings

import best.spaghetcodes.kira.core.DefaultSettings
import best.spaghetcodes.kira.core.Settings
import best.spaghetcodes.kira.utils.Format
import best.spaghetcodes.kira.utils.tr
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.reflect.KMutableProperty1

/**
 * Un réglage tel que le menu le montre.
 *
 * Son nom et son explication sont les textes `kira.setting.<id>` et `kira.setting.<id>.info`.
 */
sealed class Setting(val id: String, private val condition: (Settings) -> Boolean) {

    /** Les réglages qui n'ont aucun effet pour l'instant sont cachés. */
    fun isVisible(settings: Settings): Boolean = condition(settings)

    abstract fun isDefault(settings: Settings): Boolean

    abstract fun reset(settings: Settings)

    /** Ramène dans ses limites une valeur écrite à la main dans kira.toml. */
    open fun fit(settings: Settings) {}

    /** La valeur, telle qu'elle est écrite dans le rapport de diagnostic. */
    abstract fun describe(settings: Settings): String

    class Switch(
        val property: KMutableProperty1<Settings, Boolean>,
        condition: (Settings) -> Boolean = { true }
    ) : Setting(property.name, condition) {
        override fun isDefault(settings: Settings) = property.get(settings) == property.get(DEFAULTS)
        override fun reset(settings: Settings) = property.set(settings, property.get(DEFAULTS))
        override fun describe(settings: Settings) = property.get(settings).toString()
    }

    class Slider internal constructor(
        id: String,
        val scale: ValueScale,
        val unit: ValueUnit,
        private val get: (Settings) -> Float,
        private val set: (Settings, Float) -> Unit,
        condition: (Settings) -> Boolean
    ) : Setting(id, condition) {
        fun value(settings: Settings): Float = get(settings)
        fun change(settings: Settings, value: Float) = set(settings, value)
        override fun isDefault(settings: Settings) = abs(get(settings) - get(DEFAULTS)) < 1e-4f
        override fun reset(settings: Settings) = set(settings, get(DEFAULTS))
        override fun fit(settings: Settings) = set(settings, scale.fit(get(settings)))
        override fun describe(settings: Settings) = get(settings).toString()
    }

    /** Deux réglages, le minimum et le maximum, sur un seul curseur. */
    class Range(
        id: String,
        val low: KMutableProperty1<Settings, Int>,
        val high: KMutableProperty1<Settings, Int>,
        val scale: ValueScale,
        val unit: ValueUnit,
        condition: (Settings) -> Boolean = { true }
    ) : Setting(id, condition) {
        override fun isDefault(settings: Settings) =
            low.get(settings) == low.get(DEFAULTS) && high.get(settings) == high.get(DEFAULTS)

        override fun reset(settings: Settings) {
            low.set(settings, low.get(DEFAULTS))
            high.set(settings, high.get(DEFAULTS))
        }

        override fun fit(settings: Settings) = listOf(low, high).forEach {
            it.set(settings, scale.fit(it.get(settings).toFloat()).roundToInt())
        }

        override fun describe(settings: Settings) = "${low.get(settings)}..${high.get(settings)}"
    }

    /** Une option parmi quelques-unes, dont les textes sont `kira.setting.<id>.<option>`. */
    class Choice(
        id: String,
        val options: List<String>,
        val get: (Settings) -> Int,
        val set: (Settings, Int) -> Unit,
        condition: (Settings) -> Boolean = { true }
    ) : Setting(id, condition) {
        override fun isDefault(settings: Settings) = get(settings) == get(DEFAULTS)
        override fun reset(settings: Settings) = set(settings, get(DEFAULTS))
        override fun describe(settings: Settings) = options.getOrElse(get(settings)) { "?" }
    }

    class Text(
        val property: KMutableProperty1<Settings, String>,
        condition: (Settings) -> Boolean = { true }
    ) : Setting(property.name, condition) {
        override fun isDefault(settings: Settings) = property.get(settings) == property.get(DEFAULTS)
        override fun reset(settings: Settings) = property.set(settings, property.get(DEFAULTS))
        override fun describe(settings: Settings) = "« ${property.get(settings)} »"
    }

    /** L'ordre des modes de la rotation. */
    class RotationOrder(condition: (Settings) -> Boolean) : Setting("rotationModes", condition) {
        override fun isDefault(settings: Settings) = settings.rotation == DEFAULTS.rotation
        override fun reset(settings: Settings) {
            settings.rotation = DEFAULTS.rotation
        }

        override fun describe(settings: Settings) = settings.rotationModes
    }

    /** Bouton qui ouvre l'éditeur de position de l'affichage en jeu. */
    class HudPosition(condition: (Settings) -> Boolean) : Setting("hudPosition", condition) {
        override fun isDefault(settings: Settings) = settings.hudX == DEFAULTS.hudX && settings.hudY == DEFAULTS.hudY
        override fun reset(settings: Settings) {
            settings.hudX = DEFAULTS.hudX
            settings.hudY = DEFAULTS.hudY
        }

        override fun describe(settings: Settings) = "${settings.hudX}, ${settings.hudY}"
    }

    /** Aperçu de la cadence des clics : rien à régler, il montre l'effet des réglages voisins. */
    class ClickPreview(condition: (Settings) -> Boolean) : Setting("clickPreview", condition) {
        override fun isDefault(settings: Settings) = true
        override fun reset(settings: Settings) {}
        override fun describe(settings: Settings) = ""
    }

    companion object {
        private val DEFAULTS: Settings = DefaultSettings()

        fun slider(
            property: KMutableProperty1<Settings, Int>, scale: ValueScale, unit: ValueUnit,
            condition: (Settings) -> Boolean = { true }
        ) = Slider(
            property.name, scale, unit, { property.get(it).toFloat() }, { s, v -> property.set(s, v.roundToInt()) }, condition
        )

        fun decimalSlider(
            property: KMutableProperty1<Settings, Float>, scale: ValueScale, unit: ValueUnit,
            condition: (Settings) -> Boolean = { true }
        ) = Slider(property.name, scale, unit, property::get, property::set, condition)
    }
}

/**
 * Les valeurs que peut prendre un curseur, réparties sur toute sa longueur.
 *
 * Une valeur tapée au clavier peut tomber entre deux crans, mais jamais hors des bornes.
 */
class ValueScale private constructor(private val stops: FloatArray) {

    val min: Float get() = stops.first()
    val max: Float get() = stops.last()

    fun fit(value: Float): Float = value.coerceIn(min, max)

    /** Place de [value] sur le curseur, de 0 à 1. */
    fun position(value: Float): Float {
        if (value <= min) return 0f
        if (value >= max) return 1f
        val next = stops.indexOfFirst { it >= value }
        val from = stops[next - 1]
        return (next - 1 + (value - from) / (stops[next] - from)) / stops.lastIndex
    }

    /** Valeur du cran le plus proche de [position]. */
    fun value(position: Float): Float = stops[(position * stops.lastIndex).roundToInt().coerceIn(stops.indices)]

    companion object {
        fun steps(min: Float, max: Float, step: Float): ValueScale {
            val count = ((max - min) / step).roundToInt()
            return ValueScale(FloatArray(count + 1) { i -> round((min + i * step) * 1000) / 1000 })
        }

        fun steps(range: IntRange, step: Int = 1) = steps(range.first.toFloat(), range.last.toFloat(), step.toFloat())

        /** Crans choisis un par un, pour une plage trop large pour un curseur régulier. */
        fun of(vararg stops: Int) = ValueScale(FloatArray(stops.size) { stops[it].toFloat() })
    }
}

/**
 * Ce que mesure une valeur. Le texte est `kira.unit.<nom>`, et `kira.unit.<nom>.one` au singulier.
 *
 * @property divisor ce qui sépare la valeur enregistrée de celle montrée au joueur
 */
enum class ValueUnit(
    private val decimals: Int = 0,
    val divisor: Float = 1f,
    private val hasSingular: Boolean = false,
    private val isZeroNever: Boolean = false
) {
    CLICKS,
    BLOCKS(hasSingular = true),
    DECIMAL_BLOCKS(decimals = 1, hasSingular = true),
    DEGREES,
    DECIMAL_DEGREES(decimals = 2),
    PERCENT,
    SCALE(divisor = 0.01f),
    HITS(hasSingular = true),
    TICKS(hasSingular = true),
    GAMES(hasSingular = true),
    GAMES_OR_NEVER(hasSingular = true, isZeroNever = true),
    MINUTES_OR_NEVER(isZeroNever = true),
    SECONDS,

    /** Enregistré en millisecondes, montré en secondes. */
    MILLISECONDS(decimals = 2, divisor = 1000f);

    private val key = "kira.unit.${name.lowercase()}"

    /** [value] seul, comme on le tape dans le champ du réglage. */
    fun number(value: Float): String = Format.number(value / divisor, decimals)

    fun format(value: Float): String = when {
        isZeroNever && value == 0f -> tr("kira.unit.never")
        hasSingular && value == divisor -> tr("$key.one", number(value))
        else -> tr(key, number(value))
    }

    fun format(low: Float, high: Float): String =
        if (number(low) == number(high)) format(low) else tr(key, "${number(low)} – ${number(high)}")
}
