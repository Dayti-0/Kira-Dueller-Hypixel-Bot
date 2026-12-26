package best.spaghetcodes.kira.gui.render

/** Rectangle en pixels de l'écran : [left] et [top] compris, [right] et [bottom] exclus. */
data class PixelRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {

    val isEmpty: Boolean
        get() = right <= left || bottom <= top

    fun intersect(other: PixelRect) = PixelRect(
        maxOf(left, other.left), maxOf(top, other.top), minOf(right, other.right), minOf(bottom, other.bottom)
    )
}

/**
 * Tout ce qu'il y a à afficher dans une image : des quadrilatères, chacun avec sa part de l'[Atlas] et
 * ses couleurs. Les coordonnées sont en pixels de l'écran, depuis le coin en haut à gauche.
 *
 * Remplie par [Canvas], puis dessinée par la carte graphique ([GlRenderer]) ou, dans les tests, par le
 * processeur.
 */
class DrawList {

    /** Quadrilatères qui se suivent et qui ne dépassent pas de [clip]. */
    class Batch(val clip: PixelRect, val firstQuad: Int) {
        var quadCount = 0
            internal set
    }

    /** x, y, u, v de chaque sommet. */
    var vertices = FloatArray(1024 * FLOATS_PER_VERTEX)
        private set

    /** Couleur ARGB de chaque sommet. */
    var colors = IntArray(1024)
        private set

    val batches = ArrayList<Batch>()

    var quadCount = 0
        private set

    private val clips = ArrayList<PixelRect>()

    val clip: PixelRect
        get() = clips.last()

    fun begin(width: Int, height: Int) {
        quadCount = 0
        batches.clear()
        clips.clear()
        clips += PixelRect(0, 0, width, height)
        startBatch()
    }

    /** Ne dessine plus rien en dehors de [area], jusqu'à [popClip]. */
    fun pushClip(area: PixelRect) {
        clips += clip.intersect(area)
        startBatch()
    }

    fun popClip() {
        clips.removeAt(clips.lastIndex)
        startBatch()
    }

    /** Rectangle droit. [top] et [bottom] sont les couleurs du haut et du bas. */
    fun rect(x0: Float, y0: Float, x1: Float, y1: Float, u0: Float, v0: Float, u1: Float, v1: Float, top: Int, bottom: Int) {
        val area = clip
        if (x1 <= area.left || x0 >= area.right || y1 <= area.top || y0 >= area.bottom) return
        if ((top or bottom) ushr 24 == 0) return
        reserve()
        vertex(x0, y0, u0, v0, top)
        vertex(x0, y1, u0, v1, bottom)
        vertex(x1, y1, u1, v1, bottom)
        vertex(x1, y0, u1, v0, top)
        endQuad()
    }

    /** Quadrilatère quelconque d'une seule texture ([u], [v]), une couleur par sommet. */
    fun quad(
        x0: Float, y0: Float, c0: Int, x1: Float, y1: Float, c1: Int,
        x2: Float, y2: Float, c2: Int, x3: Float, y3: Float, c3: Int, u: Float, v: Float
    ) {
        reserve()
        vertex(x0, y0, u, v, c0)
        vertex(x1, y1, u, v, c1)
        vertex(x2, y2, u, v, c2)
        vertex(x3, y3, u, v, c3)
        endQuad()
    }

    private var nextVertex = 0

    private fun reserve() {
        nextVertex = quadCount * 4
        if (nextVertex + 4 <= colors.size) return
        colors = colors.copyOf(colors.size * 2)
        vertices = vertices.copyOf(vertices.size * 2)
    }

    private fun vertex(x: Float, y: Float, u: Float, v: Float, color: Int) {
        val at = nextVertex * FLOATS_PER_VERTEX
        vertices[at] = x
        vertices[at + 1] = y
        vertices[at + 2] = u
        vertices[at + 3] = v
        colors[nextVertex++] = color
    }

    private fun endQuad() {
        quadCount++
        batches.last().quadCount++
    }

    private fun startBatch() {
        // Le précédent n'a rien dessiné : il ne sert à rien
        if (batches.isNotEmpty() && batches.last().quadCount == 0) batches.removeAt(batches.lastIndex)
        batches += Batch(clip, quadCount)
    }

    companion object {
        const val FLOATS_PER_VERTEX = 4
    }
}
