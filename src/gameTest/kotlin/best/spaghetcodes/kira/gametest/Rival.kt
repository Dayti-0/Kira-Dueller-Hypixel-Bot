package best.spaghetcodes.kira.gametest

import best.spaghetcodes.kira.gametest.Fighter.Point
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
import net.minecraft.util.Vec3
import net.minecraft.world.WorldServer
import java.util.Random
import java.util.UUID

/**
 * L'adversaire : un vrai joueur du point de vue du serveur, mais sans personne derrière. [Fighter] décide
 * de ses gestes, et il tire s'il a un arc en main.
 */
class Rival(room: WorldServer) : EntityPlayerMP(
    MinecraftServer.getServer(), room, GameProfile(UUID.randomUUID(), NAME), ItemInWorldManager(room)
) {
    /** Le joueur à combattre, ou null pour rester immobile. */
    var target: EntityPlayerMP? = null

    private val random = Random()
    private val fighter = Fighter(random)
    private var drawIn = 0

    private var motion = Vec3(0.0, 0.0, 0.0)
    private var knockback: Vec3? = null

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
        // Un vrai joueur calcule ses déplacements lui-même : ce que le serveur change sans lui dire n'a pas d'effet
        val current = knockback ?: motion
        knockback = null
        motionX = current.xCoord
        motionY = current.yCoord
        motionZ = current.zCoord
        val target = target
        if (target == null) rest() else fight(target)
        onUpdateEntity()
        // Le serveur ne connaît pas la vitesse d'un joueur : le recul d'un coup part toujours de zéro
        motion = Vec3(motionX, motionY, motionZ)
        motionX = 0.0
        motionZ = 0.0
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
        val hasBow = heldItem?.item is ItemBow
        val me = Point(posX, posY, posZ)
        fighter.tick(me, Point(target.posX, target.posY, target.posZ), keepsAway = hasBow, isSlowed = isUsingItem)
        if (hasBow) shoot(me)

        rotationYaw = fighter.yaw
        rotationYawHead = fighter.yaw
        rotationPitch = fighter.pitch
        val pace = if (isUsingItem) USING_ITEM_PACE else 1f
        moveForward = fighter.forward * pace
        moveStrafing = fighter.strafe * pace
        isSprinting = fighter.isSprinting
        setJumping(isCollidedHorizontally || hasBow && random.nextInt(12) == 0)

        if (hasBow || !fighter.isStriking || !canEntityBeSeen(target)) return
        swingItem()
        val wasSprinting = isSprinting
        attackTargetEntityWithCurrentItem(target)
        if (!wasSprinting) return
        if (!isSprinting) return fighter.onSprintHit()
        // Le coup n'a pas compté, mais le jeu de l'attaquant ne le sait pas et le freine quand même
        motionX *= SPRINT_HIT_SLOWDOWN
        motionZ *= SPRINT_HIT_SLOWDOWN
    }

    private fun shoot(me: Point) {
        if (!isUsingItem) {
            if (--drawIn <= 0) setItemInUse(heldItem, heldItem.maxItemUseDuration)
            return
        }
        if (itemInUseDuration < FULL_DRAW_TICKS) return
        val flight = fighter.distance / ARROW_SPEED
        fighter.aimArrow(me, flight, ARROW_DROP * flight * flight)
        rotationYaw = fighter.yaw
        rotationPitch = fighter.pitch
        stopUsingItem()
        drawIn = 10 + random.nextInt(25)
    }

    companion object {
        const val NAME = "Rival"

        private const val SPEED_UNIT = 8000.0
        private const val HARMLESS_DAMAGE = 0.0001f
        private const val USING_ITEM_PACE = 0.2f
        private const val SPRINT_HIT_SLOWDOWN = 0.6
        private const val FULL_DRAW_TICKS = 21
        private const val ARROW_SPEED = 2.85
        private const val ARROW_DROP = 0.025
    }
}
