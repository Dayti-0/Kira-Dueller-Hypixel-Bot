package best.spaghetcodes.kira.gui.render

/**
 * Une petite image rangée dans l'[Atlas].
 *
 * [left] et [top] sont le décalage entre le point où on la dessine et son coin en haut à gauche.
 */
class Sprite(val x: Int, val y: Int, val width: Int, val height: Int, val left: Int, val top: Int) {

    companion object {
        val EMPTY = Sprite(0, 0, 0, 0, 0, 0)
    }
}

/**
 * Une seule grande image où sont rangés, au fur et à mesure des besoins, les lettres, les icônes, les
 * coins arrondis et les ombres. L'interface entière s'affiche ainsi sans changer de texture.
 *
 * Quand elle est pleine, elle double de taille et tout y est redessiné au début de l'image suivante :
 * les grands écrans ont besoin de plus de place que les autres.
 */
class Atlas(initialSize: Int = 1024) {

    var size = initialSize
        private set

    private class Shelf(val y: Int, val height: Int) {
        var nextX = 0
    }

    /** Couleurs ARGB, ligne par ligne. */
    var pixels = IntArray(size * size)
        private set

    private val shelves = ArrayList<Shelf>()
    private val sprites = HashMap<Any, Sprite>()

    /** Quelque chose n'a pas trouvé de place : il manquera à l'image, jusqu'au prochain [beginFrame]. */
    var isFull = false
        private set

    /** Change quand tout a été oublié : les images gardées ailleurs ne sont plus valables. */
    var generation = 0
        private set

    /** Lignes modifiées depuis le dernier envoi à la carte graphique : `first` compris, `last` exclu. */
    var dirtyFrom = 0
        private set
    var dirtyTo = 0
        private set

    /** Un pixel blanc uni, pour les aplats de couleur. */
    var white = Sprite.EMPTY
        private set

    init {
        reset()
    }

    /** À appeler avant de dessiner une nouvelle image. */
    fun beginFrame() {
        if (!isFull) return
        if (size < MAX_SIZE) {
            size *= 2
            pixels = IntArray(size * size)
        }
        reset()
    }

    fun markUploaded() {
        dirtyFrom = 0
        dirtyTo = 0
    }

    /** L'image désignée par [key], créée par [make] la première fois. */
    fun sprite(key: Any, make: Atlas.() -> Sprite): Sprite = sprites.getOrPut(key) { make(this) }

    /** Range une image blanche dont [alpha] donne l'opacité, de 0 à 255. */
    fun addMask(width: Int, height: Int, left: Int, top: Int, alpha: ByteArray): Sprite =
        add(width, height, left, top) { i -> (alpha[i].toInt() and 0xFF shl 24) or 0xFFFFFF }

    fun add(width: Int, height: Int, left: Int, top: Int, color: (Int) -> Int): Sprite {
        val shelf = findShelf(width + GAP, height + GAP)
        if (shelf == null) {
            isFull = true
            return Sprite.EMPTY
        }
        val sprite = Sprite(shelf.nextX, shelf.y, width, height, left, top)
        shelf.nextX += width + GAP
        for (row in 0 until height) {
            val start = (sprite.y + row) * size + sprite.x
            for (column in 0 until width) pixels[start + column] = color(row * width + column)
        }
        markDirty(sprite.y, sprite.y + height)
        return sprite
    }

    private fun findShelf(width: Int, height: Int): Shelf? {
        if (width > size) return null
        val fitting = shelves
            .filter { it.height >= height && it.height <= height * MAX_WASTE + 4 && it.nextX + width <= size }
            .minByOrNull { it.height }
        if (fitting != null) return fitting
        val y = shelves.lastOrNull()?.let { it.y + it.height } ?: 0
        if (y + height > size) return null
        return Shelf(y, height).also { shelves += it }
    }

    private fun reset() {
        generation++
        isFull = false
        shelves.clear()
        sprites.clear()
        pixels.fill(0x00FFFFFF)
        markDirty(0, size)
        // Plus large que nécessaire : le lissage de la carte graphique ne doit pas lire à côté
        val square = add(4, 4, 0, 0) { -1 }
        white = Sprite(square.x + 1, square.y + 1, 2, 2, 0, 0)
    }

    private fun markDirty(from: Int, to: Int) {
        if (dirtyTo == dirtyFrom) {
            dirtyFrom = from
            dirtyTo = to
        } else {
            dirtyFrom = minOf(dirtyFrom, from)
            dirtyTo = maxOf(dirtyTo, to)
        }
    }

    private companion object {
        /** Un pixel vide entre deux images, pour la même raison. */
        const val GAP = 1
        const val MAX_WASTE = 1.25f

        /** Acceptée par toutes les cartes graphiques qui font tourner le jeu. */
        const val MAX_SIZE = 4096
    }
}
