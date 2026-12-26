package best.spaghetcodes.kira.gametest

import com.mojang.authlib.GameProfile
import net.minecraft.entity.player.EntityPlayerMP
import net.minecraft.item.ItemBow
import net.minecraft.network.EnumPacketDirection
import net.minecraft.network.NetHandlerPlayServer
import net.minecraft.network.NetworkManager
import net.minecraft.network.Packet
import net.minecraft.network.play.server.S12PacketEntityVelocity
import net.minecraft.server.MinecraftServer
import net.minecraft.server.management.ItemInWorldManager
import net.minecraft.util.DamageSource
import net.minecraft.util.MathHelper
import net.minecraft.util.Vec3
import net.minecraft.world.WorldServer
import java.util.Random
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sign

/**
 * L'adversaire : un vrai joueur du point de vue du serveur, mais sans personne derrière. Il voit l'autre
 * avec un léger retard, court, tourne autour, frappe à trois blocs, et tire s'il a un arc en main.
 */
class Rival(room: WorldServer) : EntityPlayerMP(
    MinecraftServer.getServer(), room, GameProfile(UUID.randomUUID(), NAME), ItemInWorldManager(room)
) {
    /** Le joueur à combattre, ou null pour rester immobile. */
    var target: EntityPlayerMP? = null

    private val random = Random()
    private val seen = ArrayDeque<Vec3>()
    private var knockback: Vec3? = null
    private var attackIn = 0
    private var strafeFor = 0
    private var restFor = 0

    /** Un coup en courant repousse plus loin, mais une seule fois : il faut lâcher la course puis la reprendre. */
    private var hasLostSprint = false

    init {
        Connection()
    }

    /** Ce que le jeu enverrait à l'ordinateur de l'adversaire. Seul le recul des coups compte : c'est lui qui l'applique. */
    private inner class Connection : NetHandlerPlayServer(
        MinecraftServer.getServer(), NetworkManager(EnumPacketDirection.SERVERBOUND), this@Rival
    ) {
        override fun sendPacket(packetIn: Packet<*>?) {
            if (packetIn is S12PacketEntityVelocity && packetIn.entityID == entityId) {
                knockback = Vec3(packetIn.motionX / SPEED_UNIT, packetIn.motionY / SPEED_UNIT, packetIn.motionZ / SPEED_UNIT)
            }
        }
    }

    override fun onUpdate() {
        super.onUpdate()
        knockback?.let {
            motionX = it.xCoord
            motionY = it.yCoord
            motionZ = it.zCoord
        }
        knockback = null
        val target = target
        if (target == null) rest() else fight(target)
        onUpdateEntity()
    }

    /** Le jeu d'origine ignore les coups sans dégâts entre joueurs. Les serveurs comme Hypixel, non : la canne repousse. */
    override fun attackEntityFrom(source: DamageSource, amount: Float): Boolean =
        super.attackEntityFrom(source, if (amount == 0f) HARMLESS_DAMAGE else amount)

    private fun rest() {
        moveForward = 0f
        moveStrafing = 0f
        setJumping(false)
        isSprinting = false
        if (isUsingItem) clearItemInUse()
    }

    private fun fight(target: EntityPlayerMP) {
        seen.addLast(target.positionVector)
        if (seen.size > REACTION_TICKS) seen.removeFirst()
        val point = seen.first()
        val distance = hypot(point.xCoord - posX, point.zCoord - posZ)
        look(point, point.yCoord + target.eyeHeight - 0.4 - (posY + eyeHeight), distance)
        move(distance)
        if (heldItem?.item is ItemBow) shoot(point, distance) else strike(target)
    }

    private fun look(point: Vec3, height: Double, distance: Double) {
        val yaw = Math.toDegrees(atan2(point.zCoord - posZ, point.xCoord - posX)).toFloat() - 90f
        rotationYaw += MathHelper.wrapAngleTo180_float(yaw - rotationYaw).coerceIn(-TURN_SPEED, TURN_SPEED)
        rotationPitch = -Math.toDegrees(atan2(height, distance)).toFloat()
        rotationYawHead = rotationYaw
    }

    private fun move(distance: Double) {
        if (--strafeFor <= 0) {
            strafeFor = 8 + random.nextInt(20)
            moveStrafing = (random.nextInt(3) - 1).toFloat()
        }
        // moveStrafing et moveForward faiblissent à chaque tick : on les remet à fond
        moveStrafing = sign(moveStrafing)
        if (restFor > 0) restFor--
        val hasBow = heldItem?.item is ItemBow
        moveForward = if (restFor > 0 || hasBow && distance < 18) 0f else 1f
        if (isUsingItem) {
            moveForward *= 0.2f
            moveStrafing *= 0.2f
        }
        isSprinting = moveForward > 0 && !isUsingItem && !hasLostSprint
        if (moveForward == 0f) hasLostSprint = false
        setJumping(isCollidedHorizontally || hasBow && random.nextInt(12) == 0)
    }

    private fun strike(target: EntityPlayerMP) {
        if (--attackIn > 0 || reachTo(target) > REACH || !canEntityBeSeen(target)) return
        attackIn = 2 + random.nextInt(2)
        swingItem()
        val wasSprinting = isSprinting
        attackTargetEntityWithCurrentItem(target)
        if (!wasSprinting) return
        hasLostSprint = true
        if (random.nextBoolean()) restFor = 2
    }

    private fun reachTo(target: EntityPlayerMP): Double {
        val box = target.entityBoundingBox
        val x = posX.coerceIn(box.minX, box.maxX) - posX
        val y = (posY + eyeHeight).coerceIn(box.minY, box.maxY) - (posY + eyeHeight)
        val z = posZ.coerceIn(box.minZ, box.maxZ) - posZ
        return Vec3(x, y, z).lengthVector()
    }

    private fun shoot(point: Vec3, distance: Double) {
        if (!isUsingItem) {
            if (--attackIn <= 0) setItemInUse(heldItem, heldItem.maxItemUseDuration)
            return
        }
        if (itemInUseDuration < FULL_DRAW_TICKS) return
        val moved = seen.last().subtract(seen.first())
        val flight = distance / ARROW_SPEED
        val lead = Vec3(moved.xCoord, 0.0, moved.zCoord)
        val ticks = (flight + REACTION_TICKS) / (seen.size - 1).coerceAtLeast(1)
        val aim = point.addVector(lead.xCoord * ticks, 0.0, lead.zCoord * ticks)
        val reach = hypot(aim.xCoord - posX, aim.zCoord - posZ)
        look(aim, ARROW_DROP * flight * flight - 0.5 + aim.yCoord - posY, reach)
        stopUsingItem()
        attackIn = 10 + random.nextInt(25)
    }

    companion object {
        const val NAME = "Rival"

        private const val SPEED_UNIT = 8000.0
        private const val HARMLESS_DAMAGE = 0.0001f
        private const val REACTION_TICKS = 3
        private const val TURN_SPEED = 25f
        private const val REACH = 3.0
        private const val FULL_DRAW_TICKS = 21
        private const val ARROW_SPEED = 2.85
        private const val ARROW_DROP = 0.025
    }
}
