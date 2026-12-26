package best.spaghetcodes.kira.gui.render

import java.nio.ByteBuffer

/** Reçoit un contour : des points reliés par des droites et des courbes à un point de contrôle. */
interface Pen {
    fun moveTo(x: Float, y: Float)
    fun lineTo(x: Float, y: Float)
    fun curveTo(controlX: Float, controlY: Float, x: Float, y: Float)
}

/**
 * Lit une police TrueType, sans passer par celles du système ni par AWT, qui ne s'entend pas avec la
 * fenêtre du jeu sur Mac.
 *
 * Seul ce que produit `tools/fonts/build_fonts.py` est pris en charge : contours simples, table
 * cmap 4 et table kern. Toutes les mesures sont des fractions de la taille du texte.
 */
class TrueTypeFont(bytes: ByteArray) {

    private val data = ByteBuffer.wrap(bytes)
    private val tables = HashMap<String, Int>()

    private val unit: Float
    private val hasLongOffsets: Boolean
    private val metricCount: Int
    private val glyphOutlines: Int
    private val glyphOffsets: Int
    private val glyphMetrics: Int

    /** Les lettres les plus courantes sont dans un tableau, bien plus rapide à lire. */
    private val commonGlyphs = IntArray(COMMON_CHARS)
    private val otherGlyphs = HashMap<Char, Int>()

    /** Paires triées : glyphe de gauche dans les 16 bits du haut, celui de droite dans ceux du bas. */
    private val kernPairs: IntArray
    private val kernValues: ShortArray

    /** Hauteur d'une majuscule, et d'un « x ». */
    val capHeight: Float
    val xHeight: Float

    init {
        for (i in 0 until u16(4)) {
            val entry = 12 + i * 16
            tables[String(bytes, entry, 4, Charsets.US_ASCII)] = data.getInt(entry + 8)
        }
        val head = table("head")
        unit = 1f / u16(head + 18)
        hasLongOffsets = u16(head + 50) == 1
        metricCount = u16(table("hhea") + 34)
        glyphOutlines = table("glyf")
        glyphOffsets = table("loca")
        glyphMetrics = table("hmtx")

        val os2 = tables["OS/2"]?.takeIf { u16(it) >= 2 }
        xHeight = if (os2 == null) 0.5f else s16(os2 + 86) * unit
        capHeight = if (os2 == null) 0.7f else s16(os2 + 88) * unit

        readCharacters(table("cmap"))

        val kern = tables["kern"]
        val pairCount = if (kern == null) 0 else u16(kern + 10)
        val firstPair = (kern ?: 0) + 18
        kernPairs = IntArray(pairCount) { data.getInt(firstPair + it * 6) }
        kernValues = ShortArray(pairCount) { data.getShort(firstPair + it * 6 + 4) }
    }

    /** Numéro du dessin d'un caractère. 0 est le carré affiché quand il n'existe pas. */
    fun glyph(char: Char): Int = if (char.code < COMMON_CHARS) commonGlyphs[char.code] else otherGlyphs[char] ?: 0

    /** Place que prend un glyphe sur la ligne. */
    fun advance(glyph: Int): Float = u16(glyphMetrics + minOf(glyph, metricCount - 1) * 4) * unit

    /** Correction d'espace entre deux glyphes, comme « A » et « V » qui s'emboîtent. */
    fun kerning(left: Int, right: Int): Float {
        val index = kernPairs.binarySearch((left shl 16) or right)
        return if (index < 0) 0f else kernValues[index] * unit
    }

    /** Dessine le contour d'un glyphe : l'axe y monte, et 0 est la ligne d'écriture. */
    fun draw(glyph: Int, pen: Pen) {
        val start = glyphOutlines + offset(glyph)
        if (glyphOutlines + offset(glyph + 1) == start) return
        val contourCount = s16(start)
        check(contourCount >= 0) { "Glyphe composé : police non préparée par build_fonts.py" }

        val ends = start + 10
        val pointCount = u16(ends + (contourCount - 1) * 2) + 1
        val instructions = ends + contourCount * 2
        var at = instructions + 2 + u16(instructions)

        val flags = ByteArray(pointCount)
        var i = 0
        while (i < pointCount) {
            val flag = data.get(at++)
            flags[i++] = flag
            if (flag.has(REPEAT)) repeat(u8(at++)) { flags[i++] = flag }
        }
        val xs = FloatArray(pointCount)
        at = readCoordinates(at, flags, X_SHORT, X_SAME, xs)
        val ys = FloatArray(pointCount)
        readCoordinates(at, flags, Y_SHORT, Y_SAME, ys)

        var first = 0
        for (contour in 0 until contourCount) {
            val last = u16(ends + contour * 2)
            drawContour(flags, xs, ys, first, last, pen)
            first = last + 1
        }
    }

    /** Entre deux points de contrôle qui se suivent, la courbe passe par leur milieu. */
    private fun drawContour(flags: ByteArray, xs: FloatArray, ys: FloatArray, first: Int, last: Int, pen: Pen) {
        val count = last - first + 1
        if (count < 2) return
        fun at(i: Int) = first + i % count
        val start = (0 until count).firstOrNull { flags[at(it)].has(ON_CURVE) }
        val from = start ?: 0
        val startX = if (start != null) xs[at(from)] else (xs[at(0)] + xs[at(count - 1)]) / 2
        val startY = if (start != null) ys[at(from)] else (ys[at(0)] + ys[at(count - 1)]) / 2

        pen.moveTo(startX, startY)
        var control = -1
        for (step in (if (start != null) 1 else 0) until count) {
            val point = at(from + step)
            val isOnCurve = flags[point].has(ON_CURVE)
            when {
                control < 0 -> if (isOnCurve) pen.lineTo(xs[point], ys[point])
                isOnCurve -> pen.curveTo(xs[control], ys[control], xs[point], ys[point])
                else -> pen.curveTo(
                    xs[control], ys[control], (xs[control] + xs[point]) / 2, (ys[control] + ys[point]) / 2
                )
            }
            control = if (isOnCurve) -1 else point
        }
        if (control < 0) pen.lineTo(startX, startY) else pen.curveTo(xs[control], ys[control], startX, startY)
    }

    private fun readCoordinates(from: Int, flags: ByteArray, short: Int, same: Int, into: FloatArray): Int {
        var at = from
        var value = 0
        for (i in flags.indices) {
            if (flags[i].has(short)) {
                val delta = u8(at++)
                value += if (flags[i].has(same)) delta else -delta
            } else if (!flags[i].has(same)) {
                value += s16(at)
                at += 2
            }
            into[i] = value * unit
        }
        return at
    }

    private fun readCharacters(cmap: Int) {
        val table = (0 until u16(cmap + 2)).map { cmap + data.getInt(cmap + 4 + it * 8 + 4) }.first { u16(it) == 4 }
        val segments = u16(table + 6) / 2
        val ends = table + 14
        val starts = ends + segments * 2 + 2
        val deltas = starts + segments * 2
        val ranges = deltas + segments * 2
        for (segment in 0 until segments) {
            val start = u16(starts + segment * 2)
            val range = u16(ranges + segment * 2)
            for (code in start..minOf(u16(ends + segment * 2), 0xFFFE)) {
                val raw = if (range == 0) code else u16(ranges + segment * 2 + range + (code - start) * 2)
                val glyph = if (raw == 0 && range != 0) 0 else (raw + u16(deltas + segment * 2)) and 0xFFFF
                if (code < COMMON_CHARS) commonGlyphs[code] = glyph else if (glyph != 0) otherGlyphs[code.toChar()] = glyph
            }
        }
    }

    private fun table(name: String): Int = requireNotNull(tables[name]) { "Table $name absente de la police" }

    private fun offset(glyph: Int): Int =
        if (hasLongOffsets) data.getInt(glyphOffsets + glyph * 4) else u16(glyphOffsets + glyph * 2) * 2

    private fun u8(at: Int): Int = data.get(at).toInt() and 0xFF
    private fun u16(at: Int): Int = data.getShort(at).toInt() and 0xFFFF
    private fun s16(at: Int): Int = data.getShort(at).toInt()

    private fun Byte.has(bit: Int): Boolean = toInt() and bit != 0

    private companion object {
        const val COMMON_CHARS = 0x180

        const val ON_CURVE = 1
        const val X_SHORT = 2
        const val Y_SHORT = 4
        const val REPEAT = 8
        const val X_SAME = 16
        const val Y_SAME = 32
    }
}
