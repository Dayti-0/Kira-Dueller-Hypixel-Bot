package best.spaghetcodes.kira.bot.player

import net.minecraft.entity.projectile.EntityArrow
import kotlin.math.hypot

/**
 * Le vol d'une flèche, refait tick par tick avec les règles du jeu.
 *
 * Le jeu efface une flèche dès qu'elle touche quelque chose à l'écran. Cette copie continue, et dit donc
 * où la flèche serait passée.
 */
class ArrowFlight(
    private var x: Double, private var y: Double, private var z: Double,
    private var motionX: Double, private var motionY: Double, private var motionZ: Double
) {
    constructor(arrow: EntityArrow) : this(arrow.posX, arrow.posY, arrow.posZ, arrow.motionX, arrow.motionY, arrow.motionZ)

    /**
     * La flèche au moment où elle passe à hauteur d'un joueur.
     *
     * @property ticks durée du vol jusque-là
     * @property dx écart entre le joueur et la flèche, comme [dz], perpendiculaire au tir
     * @property height hauteur de la flèche au-dessus des pieds du joueur
     */
    class Pass(val ticks: Double, val dx: Double, val height: Double, val dz: Double) {
        val side: Double
            get() = hypot(dx, dz)
    }

    private var ticks = 0

    /** Direction du tir, vue de dessus. Une flèche ne tourne pas en vol. */
    val directionX: Double
    val directionZ: Double

    init {
        val speed = hypot(motionX, motionZ).coerceAtLeast(1e-6)
        directionX = motionX / speed
        directionZ = motionZ / speed
    }

    /** Avance d'un tick. Renvoie le passage à hauteur des pieds donnés s'il a lieu pendant ce tick, sinon null. */
    fun step(feetX: Double, feetY: Double, feetZ: Double): Pass? {
        val speed = hypot(motionX, motionZ).coerceAtLeast(1e-6)
        val ahead = (feetX - x) * directionX + (feetZ - z) * directionZ
        val part = (ahead / speed).coerceAtLeast(0.0)
        val pass = if (part > 1.0) null else Pass(
            ticks + part, x + motionX * part - feetX, y + motionY * part - feetY, z + motionZ * part - feetZ
        )
        x += motionX
        y += motionY
        z += motionZ
        motionX *= DRAG
        motionY = motionY * DRAG - GRAVITY
        motionZ *= DRAG
        ticks++
        return pass
    }

    /** Où la flèche passerait si le joueur restait là. Null si elle n'arrive pas en [maxTicks] ticks. */
    fun passAt(feetX: Double, feetY: Double, feetZ: Double, maxTicks: Int): Pass? {
        val copy = ArrowFlight(x, y, z, motionX, motionY, motionZ)
        repeat(maxTicks) { copy.step(feetX, feetY, feetZ)?.let { return it } }
        return null
    }

    companion object {
        const val DRAG = 0.99
        const val GRAVITY = 0.05

        /** Une flèche touche de 30 cm sous les pieds à 30 cm au-dessus de la tête : voilà le milieu. */
        const val BODY_CENTER = 0.9
    }
}
