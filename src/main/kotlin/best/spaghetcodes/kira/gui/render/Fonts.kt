package best.spaghetcodes.kira.gui.render

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.round

/** Les polices du mod, lues au premier affichage. */
enum class FontFace(file: String) {
    REGULAR("inter-regular"),
    MEDIUM("inter-medium"),
    SEMIBOLD("inter-semibold"),
    ICONS("icons");

    val font: TrueTypeFont by lazy { TrueTypeFont(readAsset("fonts/$file.ttf")) }
}

/** Fichier rangé dans assets/kira. */
internal fun readAsset(path: String): ByteArray {
    val stream = requireNotNull(FontFace::class.java.getResourceAsStream("/assets/kira/$path")) { "$path est absent du mod" }
    return stream.use { it.readBytes() }
}

/**
 * Une police à une taille précise, en pixels de l'écran. Garde les lettres déjà dessinées.
 *
 * Chaque lettre existe en quatre versions, décalées d'un quart de pixel : les espaces entre les
 * lettres restent réguliers même à petite taille.
 */
internal class SizedFont(private val font: TrueTypeFont, val size: Float, private val atlas: Atlas) {

    private val common = arrayOfNulls<Sprite>(COMMON_CHARS * SHIFTS)
    private val others = HashMap<Int, Sprite>()
    private var generation = atlas.generation

    /** Étire à peine les petites lettres, pour que le haut des minuscules tombe entre deux pixels. */
    private val stretch: Float = (font.xHeight * size).let { x -> if (size < SHARPEN_BELOW) round(x) / x else 1f }

    val capHeight: Float = font.capHeight * size * stretch

    fun width(text: String, from: Int = 0, to: Int = text.length): Float {
        var width = 0f
        var previous = -1
        for (i in from until to) {
            val glyph = font.glyph(text[i])
            if (previous >= 0) width += font.kerning(previous, glyph)
            width += font.advance(glyph)
            previous = glyph
        }
        return width * size
    }

    /** Appelle [draw] pour chaque lettre, avec la position en pixels de son coin en haut à gauche. */
    inline fun forEachGlyph(text: String, x: Float, baseline: Int, draw: (Sprite, Int, Int) -> Unit) {
        var at = x
        var previous = -1
        for (char in text) {
            val glyph = font.glyph(char)
            if (previous >= 0) at += font.kerning(previous, glyph) * size
            val pixel = floor(at)
            val sprite = sprite(char, ((at - pixel) * SHIFTS).toInt())
            if (sprite.width > 0) draw(sprite, pixel.toInt() + sprite.left, baseline + sprite.top)
            at += font.advance(glyph) * size
            previous = glyph
        }
    }

    fun sprite(char: Char, shift: Int): Sprite {
        if (generation != atlas.generation) {
            common.fill(null)
            others.clear()
            generation = atlas.generation
        }
        val key = char.code * SHIFTS + shift
        if (char.code >= COMMON_CHARS) return others.getOrPut(key) { rasterize(font.glyph(char), shift) }
        return common[key] ?: rasterize(font.glyph(char), shift).also { common[key] = it }
    }

    private fun rasterize(glyph: Int, shift: Int): Sprite {
        val bounds = Bounds().also { font.draw(glyph, it) }
        if (bounds.isEmpty) return Sprite.EMPTY
        val offset = shift.toFloat() / SHIFTS
        val left = floor(bounds.minX * size + offset).toInt()
        val right = ceil(bounds.maxX * size + offset).toInt() + 1
        val top = floor(-bounds.maxY * size * stretch).toInt()
        val bottom = ceil(-bounds.minY * size * stretch).toInt() + 1
        val raster = Rasterizer(
            right - left, bottom - top,
            scaleX = size, scaleY = -size * stretch, originX = offset - left, originY = -top.toFloat()
        )
        font.draw(glyph, raster)
        return atlas.addMask(right - left, bottom - top, left, top, raster.coverage())
    }

    private class Bounds : Pen {
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE

        val isEmpty: Boolean
            get() = maxX < minX

        override fun moveTo(x: Float, y: Float) {
            minX = minOf(minX, x)
            maxX = maxOf(maxX, x)
            minY = minOf(minY, y)
            maxY = maxOf(maxY, y)
        }

        override fun lineTo(x: Float, y: Float) = moveTo(x, y)

        // Un point de contrôle est toujours au-delà de la courbe : le cadre est au pire un peu trop grand
        override fun curveTo(controlX: Float, controlY: Float, x: Float, y: Float) {
            moveTo(controlX, controlY)
            moveTo(x, y)
        }
    }

    companion object {
        const val SHIFTS = 4
        private const val COMMON_CHARS = 0x180
        private const val SHARPEN_BELOW = 30f
    }
}
