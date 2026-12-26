package best.spaghetcodes.kira.gui.render

/** Taille de l'interface, indépendante de l'option « Échelle de l'interface » de Minecraft. */
object ScreenScale {

    /** Écran le plus petit, en unités de l'interface, sur lequel le menu tient en entier. */
    private const val MIN_WIDTH = 854f
    private const val MIN_HEIGHT = 480f

    /** Hauteur, en unités de l'interface, que l'on cherche à garder du Full HD à la 4K. */
    private const val COMFORTABLE_HEIGHT = 864f

    /**
     * Nombre de pixels par unité, au quart près pour que les textes restent nets. [preference] est le
     * réglage « Taille du menu » : -1 pour petite, 0 pour normale, 1 pour grande.
     */
    fun of(pixelWidth: Int, pixelHeight: Int, preference: Int = 0): Float {
        val natural = maxOf(1f, Math.round(pixelHeight / COMFORTABLE_HEIGHT * 4) / 4f)
        val wanted = natural * when {
            preference < 0 -> 0.85f
            preference > 0 -> 1.2f
            else -> 1f
        }
        return minOf(wanted, pixelWidth / MIN_WIDTH, pixelHeight / MIN_HEIGHT)
    }
}
