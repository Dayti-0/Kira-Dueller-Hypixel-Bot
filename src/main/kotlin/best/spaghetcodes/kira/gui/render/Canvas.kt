package best.spaghetcodes.kira.gui.render

import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class TextStyle(val face: FontFace, val size: Float)

enum class Align { LEFT, CENTER, RIGHT }

/**
 * Dessine les formes et les textes de l'interface.
 *
 * Tout est donné dans une unité indépendante de la taille de l'écran ([scale] pixels chacune), et
 * calé sur les vrais pixels : les bords et les lettres restent nets, quelle que soit l'échelle de
 * l'interface de Minecraft.
 */
open class Canvas(private val atlas: Atlas) {

    val list = DrawList()

    var scale = 1f
        private set
    var width = 0f
        private set
    var height = 0f
        private set

    /** Opacité de tout ce qui est dessiné ensuite. */
    var opacity = 1f

    private val fonts = HashMap<Long, SizedFont>()

    open fun begin(pixelWidth: Int, pixelHeight: Int, scale: Float) {
        atlas.beginFrame()
        list.begin(pixelWidth, pixelHeight)
        this.scale = scale
        width = pixelWidth / scale
        height = pixelHeight / scale
        opacity = 1f
    }

    // --- Formes

    fun rect(box: Box, color: Int, bottomColor: Int = color) {
        val area = pixels(box)
        fill(area.left, area.top, area.right, area.bottom, color.fade(opacity), bottomColor.fade(opacity))
    }

    fun roundRect(box: Box, radius: Float, color: Int, bottomColor: Int = color) {
        val area = pixels(box)
        val r = pixelRadius(area, radius)
        if (r == 0) return rect(box, color, bottomColor)
        val corner = atlas.sprite(Corner(r, r)) { cornerSprite(r, r) }
        val top = color.fade(opacity)
        val bottom = bottomColor.fade(opacity)
        val upper = mix(top, bottom, r.toFloat() / (area.bottom - area.top))
        val lower = mix(top, bottom, 1 - r.toFloat() / (area.bottom - area.top))
        corners(area, r, corner, top, upper, lower, bottom)
        fill(area.left + r, area.top, area.right - r, area.top + r, top, upper)
        fill(area.left, area.top + r, area.right, area.bottom - r, upper, lower)
        fill(area.left + r, area.bottom - r, area.right - r, area.bottom, lower, bottom)
    }

    fun outline(box: Box, radius: Float, color: Int, thickness: Float = 1f) {
        val area = pixels(box)
        val r = pixelRadius(area, radius)
        val t = (thickness * scale).roundToInt().coerceAtLeast(1)
        val c = color.fade(opacity)
        if (r > 0) corners(area, r, atlas.sprite(Corner(r, t)) { cornerSprite(r, t) }, c, c, c, c)
        fill(area.left + r, area.top, area.right - r, area.top + t, c)
        fill(area.left + r, area.bottom - t, area.right - r, area.bottom, c)
        fill(area.left, area.top + maxOf(r, t), area.left + t, area.bottom - maxOf(r, t), c)
        fill(area.right - t, area.top + maxOf(r, t), area.right, area.bottom - maxOf(r, t), c)
    }

    fun circle(centerX: Float, centerY: Float, radius: Float, color: Int) =
        roundRect(Box(centerX - radius, centerY - radius, radius * 2, radius * 2), radius, color)

    /** Halo flou autour de [box], qui s'étend de [spread] : une ombre ou une lueur selon la couleur. */
    fun glow(box: Box, radius: Float, spread: Float, color: Int) {
        val area = pixels(box)
        val blur = (spread * scale).roundToInt().coerceAtLeast(1)
        val r = pixelRadius(area, radius)
        val tile = r + 2 * blur
        val sprite = atlas.sprite(Shadow(r, blur)) { shadowSprite(r, blur, tile) }
        if (sprite.width == 0) return

        val outer = PixelRect(area.left - blur, area.top - blur, area.right + blur, area.bottom + blur)
        val w = minOf(tile, (outer.right - outer.left) / 2)
        val h = minOf(tile, (outer.bottom - outer.top) / 2)
        val c = color.fade(opacity)
        val u0 = u(sprite.x)
        val v0 = v(sprite.y)
        val u1 = u(sprite.x + w)
        val v1 = v(sprite.y + h)
        // Au milieu de chaque côté, le dégradé ne change plus : une seule ligne de l'image suffit
        val um = (sprite.x + w - 0.5f) / atlas.size
        val vm = (sprite.y + h - 0.5f) / atlas.size
        val xs = floatArrayOf(outer.left.toFloat(), (outer.left + w).toFloat(), (outer.right - w).toFloat(), outer.right.toFloat())
        val ys = floatArrayOf(outer.top.toFloat(), (outer.top + h).toFloat(), (outer.bottom - h).toFloat(), outer.bottom.toFloat())
        val us = floatArrayOf(u0, u1, um, um, u1, u0)
        val vs = floatArrayOf(v0, v1, vm, vm, v1, v0)
        for (row in 0..2) for (column in 0..2) {
            list.rect(
                xs[column], ys[row], xs[column + 1], ys[row + 1],
                us[column * 2], vs[row * 2], us[column * 2 + 1], vs[row * 2 + 1], c, c
            )
        }
    }

    /** Ligne brisée qui passe par tous les points. */
    fun line(xs: FloatArray, ys: FloatArray, thickness: Float, color: Int) {
        if (xs.size < 2) return
        val c = color.fade(opacity)
        val none = c and 0xFFFFFF
        val u = whiteU()
        val v = whiteV()
        val half = thickness * scale / 2
        val inner = (half - 0.5f).coerceAtLeast(0f)
        val outer = half + 0.5f
        val px = FloatArray(xs.size) { xs[it] * scale }
        val py = FloatArray(ys.size) { ys[it] * scale }

        // Direction perpendiculaire en chaque point, moyenne entre les deux segments qui s'y rejoignent
        val nx = FloatArray(px.size)
        val ny = FloatArray(px.size)
        for (i in 0 until px.size - 1) {
            val dx = px[i + 1] - px[i]
            val dy = py[i + 1] - py[i]
            val length = hypot(dx, dy).coerceAtLeast(1e-3f)
            nx[i] += -dy / length
            ny[i] += dx / length
            nx[i + 1] += -dy / length
            ny[i + 1] += dx / length
        }
        for (i in px.indices) {
            val square = (nx[i] * nx[i] + ny[i] * ny[i]).coerceAtLeast(0.5f)
            val factor = if (i == 0 || i == px.size - 1) 1 / sqrt(square) else 2 / square
            nx[i] *= factor
            ny[i] *= factor
        }
        for (i in 0 until px.size - 1) {
            val j = i + 1
            fun strip(a: Float, colorA: Int, b: Float, colorB: Int) = list.quad(
                px[i] + nx[i] * a, py[i] + ny[i] * a, colorA, px[i] + nx[i] * b, py[i] + ny[i] * b, colorB,
                px[j] + nx[j] * b, py[j] + ny[j] * b, colorB, px[j] + nx[j] * a, py[j] + ny[j] * a, colorA, u, v
            )
            strip(-outer, none, -inner, c)
            strip(-inner, c, inner, c)
            strip(inner, c, outer, none)
        }
    }

    /** Remplit l'espace sous la ligne qui passe par les points, avec un dégradé qui va du haut au bas de [plot]. */
    fun areaBelow(xs: FloatArray, ys: FloatArray, plot: Box, color: Int, bottomColor: Int) {
        val bottom = bottomColor.fade(opacity)
        val base = plot.bottom * scale
        val tops = IntArray(ys.size) { mix(color, bottomColor, (ys[it] - plot.y) / plot.height).fade(opacity) }
        for (i in 0 until xs.size - 1) list.quad(
            xs[i] * scale, ys[i] * scale, tops[i], xs[i] * scale, base, bottom,
            xs[i + 1] * scale, base, bottom, xs[i + 1] * scale, ys[i + 1] * scale, tops[i + 1], whiteU(), whiteV()
        )
    }

    /**
     * Remplit l'espace entre deux lignes qui passent par les mêmes [xs].
     *
     * Une colonne par pixel : des bords en biais ne seraient pas arrondis pareil par toutes les cartes graphiques.
     */
    fun areaBetween(xs: FloatArray, tops: FloatArray, bottoms: FloatArray, color: Int) {
        if (xs.size < 2) return
        val c = color.fade(opacity)
        var i = 0
        for (column in (xs.first() * scale).roundToInt() until (xs.last() * scale).roundToInt()) {
            val x = (column + 0.5f) / scale
            while (i < xs.size - 2 && xs[i + 1] < x) i++
            val share = ((x - xs[i]) / (xs[i + 1] - xs[i])).coerceIn(0f, 1f)
            fun edge(ys: FloatArray) = ((ys[i] + (ys[i + 1] - ys[i]) * share) * scale).roundToInt()
            fill(column, edge(tops), column + 1, edge(bottoms), c)
        }
    }

    /** Image PNG de assets/kira, redimensionnée une fois pour toutes à la taille affichée. */
    fun image(path: String, box: Box) {
        val area = pixels(box)
        val w = area.right - area.left
        val h = area.bottom - area.top
        if (w <= 0 || h <= 0) return
        val sprite = atlas.sprite(Picture(path, w, h)) { pictureSprite(path, w, h) }
        place(sprite, area.left, area.top, 0xFFFFFFFF.toInt().fade(opacity))
    }

    /** Rien de ce que dessine [content] ne dépasse de [box]. */
    inline fun clip(box: Box, content: () -> Unit) {
        list.pushClip(pixels(box))
        content()
        list.popClip()
    }

    // --- Textes

    fun textWidth(text: String, style: TextStyle): Float = sized(style).width(text) / scale

    /**
     * Écrit [text] sur une ligne, centré en hauteur sur [centerY]. [x] est le bord gauche, le milieu ou
     * le bord droit selon [align]. S'il dépasse [maxWidth], la fin est remplacée par « … ».
     */
    open fun text(
        text: String, x: Float, centerY: Float, style: TextStyle, color: Int,
        align: Align = Align.LEFT, maxWidth: Float = Float.MAX_VALUE
    ) {
        val font = sized(style)
        var shown = text
        var width = font.width(text)
        if (width > maxWidth * scale + 0.5f) {
            shown = shorten(text, style, maxWidth)
            width = font.width(shown)
        }
        val start = when (align) {
            Align.LEFT -> x * scale
            Align.CENTER -> x * scale - width / 2
            Align.RIGHT -> x * scale - width
        }
        val baseline = (centerY * scale + font.capHeight / 2).roundToInt()
        val c = color.fade(opacity)
        font.forEachGlyph(shown, start, baseline) { sprite, left, top -> place(sprite, left, top, c) }
    }

    /** Dessine une icône centrée sur ce point. */
    fun icon(icon: Icon, centerX: Float, centerY: Float, size: Float, color: Int) {
        val font = sized(TextStyle(FontFace.ICONS, size))
        val half = font.size / 2
        val left = (centerX * scale - half).roundToInt()
        val baseline = (centerY * scale + half).roundToInt()
        val sprite = font.sprite(icon.char, 0)
        place(sprite, left + sprite.left, baseline + sprite.top, color.fade(opacity))
    }

    /** Début de [text] qui tient dans [maxWidth], suivi de « … ». */
    protected open fun shorten(text: String, style: TextStyle, maxWidth: Float): String {
        var end = text.length
        while (end > 0 && textWidth(text.substring(0, end).trimEnd() + "…", style) > maxWidth) end--
        return text.substring(0, end).trimEnd() + "…"
    }

    /** Coupe [text] en lignes qui tiennent dans [maxWidth]. */
    fun wrap(text: String, style: TextStyle, maxWidth: Float): List<String> {
        val lines = ArrayList<String>()
        for (paragraph in text.split("\n")) {
            var line = ""
            for (word in paragraph.split(" ")) {
                val longer = if (line.isEmpty()) word else "$line $word"
                if (line.isNotEmpty() && textWidth(longer, style) > maxWidth) {
                    lines += line
                    line = word
                } else {
                    line = longer
                }
            }
            lines += line
        }
        return lines
    }

    private fun sized(style: TextStyle): SizedFont {
        // Au demi-pixel près : inutile de garder des dizaines de tailles presque identiques
        val halfPixels = (style.size * scale * 2).roundToInt().coerceAtLeast(2)
        val key = (style.face.ordinal.toLong() shl 32) or halfPixels.toLong()
        return fonts.getOrPut(key) { SizedFont(style.face.font, halfPixels / 2f, atlas) }
    }

    // --- Pixels

    fun pixels(box: Box) = PixelRect(
        (box.x * scale).roundToInt(), (box.y * scale).roundToInt(),
        (box.right * scale).roundToInt(), (box.bottom * scale).roundToInt()
    )

    private fun pixelRadius(area: PixelRect, radius: Float): Int =
        (radius * scale).roundToInt().coerceIn(0, maxOf(0, minOf(area.right - area.left, area.bottom - area.top) / 2))

    private fun fill(left: Int, top: Int, right: Int, bottom: Int, color: Int, bottomColor: Int = color) {
        if (right <= left || bottom <= top) return
        val u = whiteU()
        val v = whiteV()
        list.rect(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat(), u, v, u, v, color, bottomColor)
    }

    private fun place(sprite: Sprite, left: Int, top: Int, color: Int) = list.rect(
        left.toFloat(), top.toFloat(), (left + sprite.width).toFloat(), (top + sprite.height).toFloat(),
        u(sprite.x), v(sprite.y), u(sprite.x + sprite.width), v(sprite.y + sprite.height), color, color
    )

    /** La même image, retournée, dans les quatre coins. */
    private fun corners(area: PixelRect, r: Int, sprite: Sprite, top: Int, upper: Int, lower: Int, bottom: Int) {
        if (sprite.width == 0) return
        val u0 = u(sprite.x)
        val u1 = u(sprite.x + r)
        val v0 = v(sprite.y)
        val v1 = v(sprite.y + r)
        val left = area.left.toFloat()
        val right = area.right.toFloat()
        val y0 = area.top.toFloat()
        val y1 = area.bottom.toFloat()
        list.rect(left, y0, left + r, y0 + r, u0, v0, u1, v1, top, upper)
        list.rect(right - r, y0, right, y0 + r, u1, v0, u0, v1, top, upper)
        list.rect(left, y1 - r, left + r, y1, u0, v1, u1, v0, lower, bottom)
        list.rect(right - r, y1 - r, right, y1, u1, v1, u0, v0, lower, bottom)
    }

    private fun u(x: Int): Float = x.toFloat() / atlas.size
    private fun v(y: Int): Float = y.toFloat() / atlas.size
    private fun whiteU(): Float = (atlas.white.x + 1f) / atlas.size
    private fun whiteV(): Float = (atlas.white.y + 1f) / atlas.size

    // --- Images créées à la demande

    private data class Corner(val radius: Int, val thickness: Int)
    private data class Shadow(val radius: Int, val blur: Int)
    private data class Picture(val path: String, val width: Int, val height: Int)

    /** Quart de disque en haut à gauche, ou d'anneau si [thickness] est plus petit que [radius]. */
    private fun Atlas.cornerSprite(radius: Int, thickness: Int): Sprite {
        val alpha = ByteArray(radius * radius)
        for (y in 0 until radius) for (x in 0 until radius) {
            val distance = hypot(radius - x - 0.5f, radius - y - 0.5f)
            val outside = (radius - distance + 0.5f).coerceIn(0f, 1f)
            val hole = if (thickness >= radius) 0f else (radius - thickness - distance + 0.5f).coerceIn(0f, 1f)
            alpha[y * radius + x] = ((outside - hole) * 255 + 0.5f).toInt().toByte()
        }
        return addMask(radius, radius, 0, 0, alpha)
    }

    /** Coin en haut à gauche d'un grand rectangle arrondi, flouté. */
    private fun Atlas.shadowSprite(radius: Int, blur: Int, tile: Int): Sprite {
        val size = tile + blur
        val shape = FloatArray(size * size)
        for (y in 0 until size) for (x in 0 until size) {
            val dx = (blur + radius - x - 0.5f).coerceAtLeast(0f)
            val dy = (blur + radius - y - 0.5f).coerceAtLeast(0f)
            shape[y * size + x] = if (radius == 0) {
                if (x >= blur && y >= blur) 1f else 0f
            } else {
                (radius - hypot(dx, dy) + 0.5f).coerceIn(0f, 1f)
            }
        }
        val weights = FloatArray(2 * blur + 1) { i ->
            val d = (i - blur) / (blur / 2f)
            exp(-d * d / 2)
        }
        val total = weights.sum()

        fun blurred(source: FloatArray, stepX: Int, stepY: Int) = FloatArray(size * size) { i ->
            var sum = 0f
            for (k in -blur..blur) {
                val x = i % size + k * stepX
                val y = i / size + k * stepY
                // Au-delà du bord droit ou du bas, la forme continue à l'identique
                if (x >= 0 && y >= 0) sum += weights[k + blur] * source[minOf(y, size - 1) * size + minOf(x, size - 1)]
            }
            sum / total
        }

        val soft = blurred(blurred(shape, 1, 0), 0, 1)
        return addMask(tile, tile, 0, 0, ByteArray(tile * tile) { i ->
            (soft[i / tile * size + i % tile] * 255 + 0.5f).toInt().toByte()
        })
    }

    private fun Atlas.pictureSprite(path: String, width: Int, height: Int): Sprite {
        val source = ImageIO.read(ByteArrayInputStream(readAsset(path)))
        val pixels = resize(source, width, height)
        return add(width, height, 0, 0) { pixels[it] }
    }

    /** Chaque pixel est la moyenne de ceux qu'il remplace, ce qui garde les détails d'une image réduite. */
    private fun resize(source: BufferedImage, width: Int, height: Int): IntArray {
        val argb = source.getRGB(0, 0, source.width, source.height, null, 0, source.width)
        val stepX = source.width.toFloat() / width
        val stepY = source.height.toFloat() / height
        return IntArray(width * height) { i ->
            val left = i % width * stepX
            val top = i / width * stepY
            var weightSum = 0f
            var alpha = 0f
            val color = FloatArray(3)
            for (y in top.toInt()..minOf((top + stepY).toInt(), source.height - 1)) {
                val rowShare = minOf(y + 1f, top + stepY) - maxOf(y.toFloat(), top)
                for (x in left.toInt()..minOf((left + stepX).toInt(), source.width - 1)) {
                    val weight = rowShare * (minOf(x + 1f, left + stepX) - maxOf(x.toFloat(), left))
                    if (weight <= 0f) continue
                    val pixel = argb[y * source.width + x]
                    val opaque = (pixel ushr 24) * weight
                    weightSum += weight
                    alpha += opaque
                    for (c in 0..2) color[c] += (pixel ushr (16 - 8 * c) and 0xFF) * opaque
                }
            }
            if (alpha <= 0f) return@IntArray 0
            var result = (alpha / weightSum + 0.5f).toInt() shl 24
            for (c in 0..2) result = result or ((color[c] / alpha + 0.5f).toInt() shl (16 - 8 * c))
            result
        }
    }
}
