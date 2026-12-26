package best.spaghetcodes.kira.gui.render

import java.awt.image.BufferedImage
import kotlin.math.ceil
import kotlin.math.floor

/** Dessine une [DrawList] sans carte graphique, avec les mêmes règles qu'OpenGL : sert aux tests et aux aperçus. */
class SoftwareRenderer(private val atlas: Atlas) {

    fun draw(list: DrawList, image: BufferedImage) {
        for (batch in list.batches) {
            for (quad in batch.firstQuad until batch.firstQuad + batch.quadCount) {
                val v = quad * 4
                triangle(list, image, batch.clip, v, v + 1, v + 2)
                triangle(list, image, batch.clip, v, v + 2, v + 3)
            }
        }
    }

    private fun triangle(list: DrawList, image: BufferedImage, clip: PixelRect, a: Int, b: Int, c: Int) {
        val p = list.vertices
        fun x(i: Int) = p[i * 4]
        fun y(i: Int) = p[i * 4 + 1]
        val area = (x(b) - x(a)) * (y(c) - y(a)) - (x(c) - x(a)) * (y(b) - y(a))
        if (area == 0f) return

        val left = maxOf(clip.left, floor(minOf(x(a), x(b), x(c))).toInt(), 0)
        val right = minOf(clip.right, ceil(maxOf(x(a), x(b), x(c))).toInt(), image.width)
        val top = maxOf(clip.top, floor(minOf(y(a), y(b), y(c))).toInt(), 0)
        val bottom = minOf(clip.bottom, ceil(maxOf(y(a), y(b), y(c))).toInt(), image.height)
        for (py in top until bottom) for (px in left until right) {
            val cx = px + 0.5f
            val cy = py + 0.5f
            val wa = ((x(b) - cx) * (y(c) - cy) - (x(c) - cx) * (y(b) - cy)) / area
            val wb = ((x(c) - cx) * (y(a) - cy) - (x(a) - cx) * (y(c) - cy)) / area
            val wc = 1 - wa - wb
            if (!isInside(wa, x(b), y(b), x(c), y(c), area) || !isInside(wb, x(c), y(c), x(a), y(a), area) ||
                !isInside(wc, x(a), y(a), x(b), y(b), area)
            ) continue
            val u = wa * p[a * 4 + 2] + wb * p[b * 4 + 2] + wc * p[c * 4 + 2]
            val v = wa * p[a * 4 + 3] + wb * p[b * 4 + 3] + wc * p[c * 4 + 3]
            val texel = sample(u * atlas.size - 0.5f, v * atlas.size - 0.5f)
            val color = FloatArray(4) { channel ->
                val shift = 24 - 8 * channel
                fun at(i: Int) = (list.colors[i] ushr shift and 0xFF) / 255f
                texel[channel] * (wa * at(a) + wb * at(b) + wc * at(c))
            }
            blend(image, px, py, color)
        }
    }

    /** Un pixel pile sur le bord commun à deux triangles n'appartient qu'à un seul des deux. */
    private fun isInside(weight: Float, x0: Float, y0: Float, x1: Float, y1: Float, area: Float): Boolean {
        if (weight > 1e-6f) return true
        if (weight < -1e-6f) return false
        val dx = if (area > 0) x1 - x0 else x0 - x1
        val dy = if (area > 0) y1 - y0 else y0 - y1
        return dy < 0 || (dy == 0f && dx > 0)
    }

    private fun sample(u: Float, v: Float): FloatArray {
        val x = floor(u).toInt()
        val y = floor(v).toInt()
        val fx = u - x
        val fy = v - y
        val result = FloatArray(4)
        for (dy in 0..1) for (dx in 0..1) {
            val weight = (if (dx == 0) 1 - fx else fx) * (if (dy == 0) 1 - fy else fy)
            if (weight < 1e-4f) continue
            val pixel = atlas.pixels[(y + dy).coerceIn(0, atlas.size - 1) * atlas.size + (x + dx).coerceIn(0, atlas.size - 1)]
            for (channel in 0..3) result[channel] += weight * (pixel ushr (24 - 8 * channel) and 0xFF) / 255f
        }
        return result
    }

    private fun blend(image: BufferedImage, x: Int, y: Int, color: FloatArray) {
        val alpha = color[0]
        if (alpha <= 0f) return
        val below = image.getRGB(x, y)
        var result = 0xFF
        for (channel in 1..3) {
            val old = (below ushr (24 - 8 * channel) and 0xFF) / 255f
            result = (result shl 8) or ((color[channel] * alpha + old * (1 - alpha)) * 255 + 0.5f).toInt().coerceIn(0, 255)
        }
        image.setRGB(x, y, result)
    }
}
