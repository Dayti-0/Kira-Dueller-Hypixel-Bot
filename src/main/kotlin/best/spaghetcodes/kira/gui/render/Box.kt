package best.spaghetcodes.kira.gui.render

/** Rectangle de l'interface, dans la même unité que tout ce que dessine [Canvas]. */
data class Box(val x: Float, val y: Float, val width: Float, val height: Float) {

    val right: Float get() = x + width
    val bottom: Float get() = y + height
    val centerX: Float get() = x + width / 2
    val centerY: Float get() = y + height / 2

    fun contains(px: Float, py: Float): Boolean = px >= x && px < right && py >= y && py < bottom

    fun inset(horizontal: Float, vertical: Float = horizontal) =
        Box(x + horizontal, y + vertical, width - 2 * horizontal, height - 2 * vertical)

    fun moved(dx: Float, dy: Float) = Box(x + dx, y + dy, width, height)

    /** Partie de gauche, ou de droite, large de [size]. */
    fun left(size: Float) = Box(x, y, size, height)
    fun right(size: Float) = Box(right - size, y, size, height)

    /** Rectangle de cette taille, calé à droite et centré en hauteur. */
    fun rightCenter(width: Float, height: Float) = Box(right - width, centerY - height / 2, width, height)
}
