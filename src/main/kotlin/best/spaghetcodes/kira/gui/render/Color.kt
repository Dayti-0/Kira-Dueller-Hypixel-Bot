package best.spaghetcodes.kira.gui.render

/** Une couleur est un entier 0xAARRGGBB. */

/** La même couleur, dont l'opacité est multipliée par [factor]. */
fun Int.fade(factor: Float): Int {
    val alpha = ((this ushr 24) * factor + 0.5f).toInt().coerceIn(0, 255)
    return (alpha shl 24) or (this and 0xFFFFFF)
}

/** Couleur intermédiaire : [from] quand [amount] vaut 0, [to] quand il vaut 1. */
fun mix(from: Int, to: Int, amount: Float): Int {
    if (amount <= 0f || from == to) return from
    if (amount >= 1f) return to
    fun channel(shift: Int): Int {
        val a = from ushr shift and 0xFF
        val b = to ushr shift and 0xFF
        return (a + (b - a) * amount + 0.5f).toInt() shl shift
    }
    return channel(24) or channel(16) or channel(8) or channel(0)
}
