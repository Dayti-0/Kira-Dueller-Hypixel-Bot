package best.spaghetcodes.kira.bot.player

import net.minecraft.entity.Entity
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
        move()
        ticks++
        return pass
    }

    private fun move() {
        x += motionX
        y += motionY
        z += motionZ
        motionX *= DRAG
        motionY = motionY * DRAG - GRAVITY
        motionZ *= DRAG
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

        /**
         * Le vol d'une flèche sur le serveur, au moment présent.
         *
         * Ce n'est pas tout à fait celui que montre le jeu. Le serveur annonce le départ de la flèche, puis aussitôt
         * sa place un tick plus tard : le jeu l'y avance, mais lui garde sa vitesse de départ. À l'écran, elle vole
         * donc trop haut, d'un demi-bloc à 30 blocs. Ici, le vol est refait depuis [shooter], celui qui a tiré.
         */
        fun of(arrow: EntityArrow, shooter: Entity?): ArrowFlight = of(
            arrow.posX, arrow.posY, arrow.posZ, arrow.motionX, arrow.motionY, arrow.motionZ, arrow.ticksExisted,
            shooter?.posX, shooter?.posZ
        )

        internal fun of(
            shownX: Double, shownY: Double, shownZ: Double, shownMotionX: Double, shownMotionY: Double, shownMotionZ: Double,
            shownTicks: Int, shooterX: Double?, shooterZ: Double?
        ): ArrowFlight {
            var x = shownX
            var y = shownY
            var z = shownZ
            var motionX = shownMotionX
            var motionY = shownMotionY
            var motionZ = shownMotionZ
            repeat(shownTicks) {
                motionX /= DRAG
                motionY = (motionY + GRAVITY) / DRAG
                motionZ /= DRAG
                x -= motionX
                y -= motionY
                z -= motionZ
            }
            // Partie un tick devant le tireur : le jeu l'avait avancée
            val speed = hypot(motionX, motionZ)
            val wasMoved = shooterX == null || shooterZ == null ||
                (x - shooterX) * motionX + (z - shooterZ) * motionZ > speed * speed / 2
            if (wasMoved) {
                x -= motionX
                y -= motionY
                z -= motionZ
            }
            val flight = ArrowFlight(x, y, z, motionX, motionY, motionZ)
            repeat(if (wasMoved) shownTicks + 1 else shownTicks) { flight.move() }
            return flight
        }
    }
}
