package best.spaghetcodes.kira.utils

import net.minecraft.entity.Entity
import net.minecraft.util.Vec3

object Extensions {

    fun Vec3.scale(factor: Double): Vec3 = Vec3(xCoord * factor, yCoord * factor, zCoord * factor)

    /** Tourne vers la gauche de [degrees] degrés, vu de dessus. `Vec3.rotateYaw` attend des radians. */
    fun Vec3.rotateLeft(degrees: Double): Vec3 = rotateYaw(Math.toRadians(degrees).toFloat())

    /** Déplacement pendant le dernier tick : motionX et motionZ ne sont pas fiables pour les autres joueurs. */
    fun Entity.getVelocity(): Vec3 = Vec3(posX - prevPosX, posY - prevPosY, posZ - prevPosZ)
}
