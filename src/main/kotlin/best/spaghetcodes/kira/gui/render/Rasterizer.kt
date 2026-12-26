package best.spaghetcodes.kira.gui.render

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Remplit un contour et calcule la part exacte de chaque pixel qu'il couvre : c'est ce qui donne des
 * bords nets et lisses.
 *
 * Chaque segment ajoute à sa ligne de pixels la surface qu'il laisse à sa droite. Une somme de gauche
 * à droite donne alors directement l'opacité, sans trier ni suréchantillonner quoi que ce soit.
 *
 * Les points reçus sont multipliés par [scaleX] et [scaleY], puis décalés de [originX] et [originY].
 */
class Rasterizer(
    private val width: Int,
    private val height: Int,
    private val scaleX: Float = 1f,
    private val scaleY: Float = 1f,
    private val originX: Float = 0f,
    private val originY: Float = 0f
) : Pen {

    private val areas = FloatArray(width * height + 2)
    private var x = 0f
    private var y = 0f

    override fun moveTo(x: Float, y: Float) {
        this.x = x * scaleX + originX
        this.y = y * scaleY + originY
    }

    override fun lineTo(x: Float, y: Float) = segmentTo(x * scaleX + originX, y * scaleY + originY)

    override fun curveTo(controlX: Float, controlY: Float, x: Float, y: Float) {
        val x0 = this.x
        val y0 = this.y
        val cx = controlX * scaleX + originX
        val cy = controlY * scaleY + originY
        val x1 = x * scaleX + originX
        val y1 = y * scaleY + originY
        // Assez de segments pour que l'écart avec la vraie courbe reste invisible
        val bend = hypot(x0 - 2 * cx + x1, y0 - 2 * cy + y1)
        val steps = ceil(sqrt(bend / (4 * FLATNESS))).toInt().coerceIn(1, 32)
        for (step in 1..steps) {
            val t = step.toFloat() / steps
            val s = 1 - t
            segmentTo(s * s * x0 + 2 * s * t * cx + t * t * x1, s * s * y0 + 2 * s * t * cy + t * t * y1)
        }
    }

    /** Opacité de chaque pixel, de 0 à 255, ligne par ligne. */
    fun coverage(): ByteArray {
        val result = ByteArray(width * height)
        var sum = 0f
        for (i in result.indices) {
            sum += areas[i]
            result[i] = (minOf(abs(sum), 1f) * 255f + 0.5f).toInt().toByte()
        }
        return result
    }

    private fun segmentTo(toX: Float, toY: Float) {
        val fromX = x
        val fromY = y
        x = toX
        y = toY
        if (fromY == toY) return
        if (fromY < toY) addEdge(fromX, fromY, toX, toY, 1f) else addEdge(toX, toY, fromX, fromY, -1f)
    }

    private fun addEdge(topX: Float, topY: Float, bottomX: Float, bottomY: Float, direction: Float) {
        val slope = (bottomX - topX) / (bottomY - topY)
        var left = if (topY < 0) topX - topY * slope else topX
        for (row in maxOf(0, topY.toInt()) until minOf(height, ceil(bottomY).toInt())) {
            val dy = minOf(row + 1f, bottomY) - maxOf(row.toFloat(), topY)
            val right = left + slope * dy
            addToRow(row * width, minOf(left, right).coerceIn(0f, width.toFloat()), maxOf(left, right).coerceIn(0f, width.toFloat()), dy * direction)
            left = right
        }
    }

    /** Répartit [area] entre les pixels traversés, de [from] à [to]. */
    private fun addToRow(row: Int, from: Float, to: Float, area: Float) {
        val first = floor(from).toInt()
        val end = ceil(to).toInt()
        if (end <= first + 1) {
            val middle = (from + to) / 2 - first
            areas[row + first] += area * (1 - middle)
            areas[row + first + 1] += area * middle
            return
        }
        val perPixel = 1 / (to - from)
        val inFirst = 1 - (from - first)
        val inLast = to - (end - 1)
        val firstShare = 0.5f * perPixel * inFirst * inFirst
        val lastShare = 0.5f * perPixel * inLast * inLast
        areas[row + first] += area * firstShare
        if (end == first + 2) {
            areas[row + first + 1] += area * (1 - firstShare - lastShare)
        } else {
            val secondSum = perPixel * (inFirst + 0.5f)
            areas[row + first + 1] += area * (secondSum - firstShare)
            for (pixel in first + 2 until end - 1) areas[row + pixel] += area * perPixel
            val sumBeforeLast = secondSum + (end - first - 3) * perPixel
            areas[row + end - 1] += area * (1 - sumBeforeLast - lastShare)
        }
        areas[row + end] += area * lastShare
    }

    private companion object {
        /** Écart maximal, en pixels, entre une courbe et les segments qui la remplacent. */
        const val FLATNESS = 0.08f
    }
}
