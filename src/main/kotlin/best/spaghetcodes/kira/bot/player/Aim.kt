package best.spaghetcodes.kira.bot.player

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.bot.tuning.ArrowShot
import best.spaghetcodes.kira.bot.tuning.BowCorrection
import best.spaghetcodes.kira.bot.tuning.Learning
import best.spaghetcodes.kira.utils.EntityUtils
import best.spaghetcodes.kira.utils.Extensions.getVelocity
import best.spaghetcodes.kira.utils.RandomUtils
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.util.AxisAlignedBB
import net.minecraft.util.MathHelper
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.hypot

/** Oriente le regard vers l'adversaire, en tournant progressivement. */
object Aim {

    private var tracking = false

    /** Projectile qui va partir : le regard vise là où sera l'adversaire quand il arrivera. */
    var projectile: Projectile? = null
        set(value) {
            if (value === field) return
            field = value
            error = Float.MAX_VALUE
        }

    /** Angle qui sépare encore le regard du point visé, en degrés. */
    var error = Float.MAX_VALUE
        private set

    /** Durée du vol de [projectile] jusqu'à l'adversaire, en millisecondes. */
    var flightMs = 0
        private set

    private var arrowAim: ArrowShot? = null

    /** De quoi la dernière flèche tirée a été visée : un nouvel objet pour chaque flèche. */
    var lastArrow: ArrowShot? = null
        private set

    private val feetHeight = AverageHeight()

    /** Hauteur du regard imposée, en degrés (0 à l'horizontale, 90 vers le sol), le temps de jeter une potion. */
    var heldPitch: Float? = null

    /** Cap imposé, comme l'angle de Minecraft : le temps de courir ailleurs que vers l'adversaire. */
    var heldYaw: Float? = null

    /** Tourne le dos à l'adversaire et garde ce cap. */
    var isFleeing = false
        set(value) {
            field = value
            fleeRotation = null
        }

    private var fleeRotation: FloatArray? = null

    fun start() {
        tracking = true
    }

    fun stop() {
        tracking = false
    }

    /** À appeler quand le bot lâche la corde : cette flèche-là servira à corriger les suivantes. */
    fun arrowShot() {
        lastArrow = arrowAim
    }

    /** Remet la visée à zéro entre deux parties. */
    fun reset() {
        tracking = false
        projectile = null
        arrowAim = null
        lastArrow = null
        feetHeight.clear()
        heldPitch = null
        heldYaw = null
        isFleeing = false
    }

    /** Appelé à chaque demi-tick. */
    fun tick(player: EntityPlayer, target: EntityPlayer?) {
        if (!tracking || target == null) return
        feetHeight.add(target.posY)
        val settings = Kira.settings
        val distance = EntityUtils.getDistanceNoY(player, target)
        if (distance > settings.maxDistanceLook) return

        val wanted = wantedRotation(player, target)

        val noise = settings.lookRand.toDouble()
        val yaw = ((wanted[0] - player.rotationYaw) + RandomUtils.randomDoubleInRange(-noise, noise)).toFloat()
        val pitch = ((wanted[1] - player.rotationPitch) + RandomUtils.randomDoubleInRange(-noise, noise)).toFloat()

        val slowdown = when {
            distance <= 10f || abs(yaw) > LARGE_TURN -> 1.0f
            distance <= 20f -> 0.6f
            distance <= 30f -> 0.4f
            else -> 0.2f
        }
        val maxYaw = settings.lookSpeedHorizontal * slowdown
        val maxPitch = settings.lookSpeedVertical * slowdown
        player.rotationYaw += yaw.coerceIn(-maxYaw, maxYaw)
        player.rotationPitch += pitch.coerceIn(-maxPitch, maxPitch)
        error = hypot(wanted[0] - player.rotationYaw, wanted[1] - player.rotationPitch)
    }

    private fun wantedRotation(player: EntityPlayer, target: EntityPlayer): FloatArray {
        val lead = projectile.takeUnless { isFleeing }?.let { leadRotation(player, target, it) }
        var rotation = lead ?: rotationTo(player, target)
        if (isFleeing) {
            rotation = fleeRotation ?: rotation.also {
                it[0] += 180 + RandomUtils.randomDoubleInRange(-5.0, 5.0).toFloat()
                fleeRotation = it
            }
        }
        heldPitch?.let { rotation[1] = it }
        heldYaw?.let { rotation[0] = player.rotationYaw + MathHelper.wrapAngleTo180_float(it - player.rotationYaw) }
        return rotation
    }

    /**
     * Yaw et pitch à prendre pour regarder [target].
     *
     * Quand le viseur est déjà à moins de 6° et que l'adversaire n'est pas à portée d'échange
     * (2,5 à 4 blocs), renvoie l'orientation actuelle : inutile de trembler autour de la cible.
     */
    fun rotationTo(player: EntityPlayer, target: EntityPlayer): FloatArray {
        val point = hitboxPoint(player, target)

        val dx = point[0] - player.posX
        val dy = point[1] - (player.posY + player.getEyeHeight())
        val dz = point[2] - player.posZ
        val distance = MathHelper.sqrt_double(dx * dx + dz * dz).toDouble()
        val yaw = (atan2(dz, dx) * 180.0 / Math.PI).toFloat() - 90.0f
        val pitch = (-(atan2(dy, distance) * 180.0 / Math.PI)).toFloat()

        val onTarget = EntityUtils.crossHairDistance(yaw, pitch, player) <= 6 && distance !in 2.5..4.0
        if (onTarget && heldPitch == null) return floatArrayOf(player.rotationYaw, player.rotationPitch)

        return floatArrayOf(
            player.rotationYaw + MathHelper.wrapAngleTo180_float(yaw - player.rotationYaw),
            player.rotationPitch + MathHelper.wrapAngleTo180_float(pitch - player.rotationPitch)
        )
    }

    /** Le point du contour de la hitbox le plus proche, à une hauteur qui dépend de la différence de niveau. */
    private fun hitboxPoint(player: EntityPlayer, target: EntityPlayer): DoubleArray {
        val headHeight = target.posY + target.eyeHeight
        val y = when {
            !player.onGround -> headHeight
            abs(target.posY - player.posY) > player.eyeHeight -> target.posY + target.eyeHeight / 2f
            player.posY - target.posY > 0.3 -> headHeight
            else -> player.posY + player.eyeHeight
        }
        val (x, z) = nearestOnOutline(target.entityBoundingBox, player.posX, player.posZ)
        return doubleArrayOf(x, y, z)
    }

    private fun nearestOnOutline(box: AxisAlignedBB, x: Double, z: Double): Pair<Double, Double> {
        val nearX = x.coerceIn(box.minX, box.maxX)
        val nearZ = z.coerceIn(box.minZ, box.maxZ)
        if (nearX != x || nearZ != z) return nearX to nearZ

        // Les deux joueurs se chevauchent : on vise le côté le plus proche
        val sideX = if (x - box.minX < box.maxX - x) box.minX else box.maxX
        val sideZ = if (z - box.minZ < box.maxZ - z) box.minZ else box.maxZ
        return if (abs(x - sideX) < abs(z - sideZ)) sideX to z else x to sideZ
    }

    /**
     * Orientation pour que [projectile] rencontre [target], d'après sa vitesse actuelle. Null s'il
     * est hors de portée.
     */
    private fun leadRotation(player: EntityPlayer, target: EntityPlayer, projectile: Projectile): FloatArray? {
        val velocity = target.getVelocity()
        val hitHeight = if (projectile.isArrow) feetHeight.average + ArrowFlight.BODY_CENTER else target.posY + HIT_HEIGHT
        val height = hitHeight - (player.posY + player.getEyeHeight() - LAUNCH_DROP)
        var correction = BowCorrection.NONE
        var ticks = 0.0
        var distance = 0.0
        var rotation: FloatArray? = null
        // La durée du vol dépend du point visé, et le point visé de la durée du vol
        repeat(3) {
            val lead = ticks + SIGHT_DELAY_TICKS + correction.lead
            val dx = target.posX + velocity.xCoord * lead - player.posX
            val dz = target.posZ + velocity.zCoord * lead - player.posZ
            distance = hypot(dx, dz)
            if (projectile.isArrow && Kira.settings.enableTuner) correction = Learning.bow.at(distance)
            val shot = projectile.aimAt(distance, height + correction.height) ?: return null
            ticks = shot.ticks
            flightMs = (ticks * 50).toInt()
            val offset = asin((LAUNCH_SIDE / distance).coerceAtMost(1.0))
            val yaw = Math.toDegrees(atan2(dz, dx) - offset).toFloat() - 90.0f
            rotation = floatArrayOf(
                player.rotationYaw + MathHelper.wrapAngleTo180_float(yaw - player.rotationYaw), shot.pitch
            )
        }
        if (projectile.isArrow) arrowAim = ArrowShot(distance, correction, velocity.xCoord, velocity.zCoord)
        return rotation
    }

    /**
     * Hauteur moyenne des pieds de l'adversaire sur la durée d'un saut. Impossible de savoir où il en sera de
     * son saut quand la flèche arrivera : viser au milieu le touche presque toujours.
     */
    private class AverageHeight {
        private val heights = DoubleArray(JUMP_HALF_TICKS)
        private var count = 0

        val average: Double
            get() = heights.take(count).average()

        fun add(y: Double) {
            if (count < heights.size) {
                heights[count++] = y
            } else {
                heights.copyInto(heights, 0, 1)
                heights[heights.lastIndex] = y
            }
        }

        fun clear() {
            count = 0
        }

        private companion object {
            /** Un saut sur place dure douze ticks. */
            const val JUMP_HALF_TICKS = 24
        }
    }

    /** Au-delà, il ne s'agit plus de suivre l'adversaire mais de se retourner : autant le faire vite. */
    private const val LARGE_TURN = 30f

    /** L'adversaire est affiché en retard : trois ticks pour lisser ses déplacements, et un de latence. */
    private const val SIGHT_DELAY_TICKS = 4.0

    /** Hauteur visée avec la canne ou une perle. */
    private const val HIT_HEIGHT = 0.7

    /** Un projectile part 10 cm sous les yeux, et 16 cm à droite. */
    private const val LAUNCH_DROP = 0.1
    private const val LAUNCH_SIDE = 0.16
}
