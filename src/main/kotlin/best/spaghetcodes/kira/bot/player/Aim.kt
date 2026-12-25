package best.spaghetcodes.kira.bot.player

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.utils.EntityUtils
import best.spaghetcodes.kira.utils.Extensions.getVelocity
import best.spaghetcodes.kira.utils.RandomUtils
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Items
import net.minecraft.item.ItemBow
import net.minecraft.potion.Potion
import net.minecraft.util.AxisAlignedBB
import net.minecraft.util.MathHelper
import kotlin.math.abs
import kotlin.math.atan2

/** Oriente le regard vers l'adversaire, en tournant progressivement. */
object Aim {

    private var tracking = false

    /** Vise le point où sera l'adversaire quand le projectile arrivera. */
    var leadsTarget = false

    /** Regarde à l'horizontale pour jeter une potion à ses pieds. */
    var isSplashing = false
        set(value) {
            field = value
            splashPitch = null
        }

    /** Tourne le dos à l'adversaire et garde ce cap. */
    var isFleeing = false
        set(value) {
            field = value
            fleeRotation = null
        }

    /** Correction verticale apprise pour l'arc, en degrés. */
    var bowPitchBias = 0f

    private var splashPitch: Float? = null
    private var fleeRotation: FloatArray? = null

    fun start() {
        tracking = true
    }

    fun stop() {
        tracking = false
    }

    /** Remet la visée à zéro entre deux parties. */
    fun reset() {
        tracking = false
        leadsTarget = false
        isSplashing = false
        isFleeing = false
        bowPitchBias = 0f
    }

    /** Appelé à chaque demi-tick. */
    fun tick(player: EntityPlayer, target: EntityPlayer?) {
        if (!tracking || target == null) return
        val settings = Kira.settings
        val distance = EntityUtils.getDistanceNoY(player, target)
        if (distance > settings.maxDistanceLook) return

        if (isFleeing) leadsTarget = false
        val wanted = wantedRotation(player, target)

        val noise = settings.lookRand.toDouble()
        val yaw = ((wanted[0] - player.rotationYaw) + RandomUtils.randomDoubleInRange(-noise, noise)).toFloat()
        var pitch = ((wanted[1] - player.rotationPitch) + RandomUtils.randomDoubleInRange(-noise, noise)).toFloat()
        if (Mouse.isRightDown && player.heldItem?.item is ItemBow) pitch -= bowDrop(distance) + bowPitchBias

        val slowdown = when {
            distance <= 10f -> 1.0f
            distance <= 20f -> 0.6f
            distance <= 30f -> 0.4f
            else -> 0.2f
        }
        val maxYaw = settings.lookSpeedHorizontal * slowdown
        val maxPitch = settings.lookSpeedVertical * slowdown
        player.rotationYaw += yaw.coerceIn(-maxYaw, maxYaw)
        player.rotationPitch += pitch.coerceIn(-maxPitch, maxPitch)
    }

    private fun wantedRotation(player: EntityPlayer, target: EntityPlayer): FloatArray {
        var rotation = rotationTo(player, target)
        if (isFleeing) {
            rotation = fleeRotation ?: rotation.also {
                it[0] += 180 + RandomUtils.randomDoubleInRange(-5.0, 5.0).toFloat()
                fleeRotation = it
            }
        }
        if (isSplashing) {
            rotation[1] = splashPitch ?: RandomUtils.randomDoubleInRange(-2.0, 2.0).toFloat().also { splashPitch = it }
        }
        return rotation
    }

    /**
     * Yaw et pitch à prendre pour regarder [target].
     *
     * Quand le viseur est déjà à moins de 6° et que l'adversaire n'est pas à portée d'échange
     * (2,5 à 4 blocs), renvoie l'orientation actuelle : inutile de trembler autour de la cible.
     */
    fun rotationTo(player: EntityPlayer, target: EntityPlayer): FloatArray {
        val point = if (leadsTarget) leadPoint(player, target) else hitboxPoint(player, target)

        val dx = point[0] - player.posX
        val dy = point[1] - (player.posY + player.getEyeHeight())
        val dz = point[2] - player.posZ
        val distance = MathHelper.sqrt_double(dx * dx + dz * dz).toDouble()
        val yaw = (atan2(dz, dx) * 180.0 / Math.PI).toFloat() - 90.0f
        val pitch = (-(atan2(dy, distance) * 180.0 / Math.PI)).toFloat()

        val onTarget = EntityUtils.crossHairDistance(yaw, pitch, player) <= 6 && distance !in 2.5..4.0
        if (onTarget && !leadsTarget && !isSplashing) return floatArrayOf(player.rotationYaw, player.rotationPitch)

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

    /** Position prévue de l'adversaire, plus haute quand il est loin pour compenser la chute du projectile. */
    private fun leadPoint(player: EntityPlayer, target: EntityPlayer): DoubleArray {
        val distance = EntityUtils.getDistanceNoY(player, target)
        val flightTicks = when {
            distance <= 8f -> distance.toDouble()
            distance <= 15f -> 15.0
            else -> 20.0
        } * if (player.isPotionActive(Potion.moveSpeed)) 1.3 else 1.0
        val height = when {
            distance <= 8f -> if (player.heldItem?.item == Items.ender_pearl) 0.0f else target.eyeHeight / 2f
            distance <= 15f -> target.eyeHeight
            distance <= 25f -> target.eyeHeight * 1.45f
            else -> target.eyeHeight * 1.7f
        }
        val velocity = target.getVelocity()
        return doubleArrayOf(
            target.posX + velocity.xCoord * flightTicks,
            target.posY + height,
            target.posZ + velocity.zCoord * flightTicks
        )
    }

    /** Degrés à ajouter vers le haut pour une flèche tirée à pleine charge. */
    private fun bowDrop(distance: Float): Float = BOW_DROP.firstOrNull { distance < it.first }?.second ?: 5.6f

    private val BOW_DROP = arrayOf(
        30f to 0.0f, 32f to 0.4f, 35f to 0.8f, 38f to 1.2f, 40f to 1.6f, 45f to 2.0f, 50f to 2.5f,
        55f to 3.1f, 60f to 3.7f, 65f to 4.4f, 70f to 5.0f, 75f to 5.3f, 80f to 5.5f
    )
}
