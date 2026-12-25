package best.spaghetcodes.kira.utils

import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.utils.Extensions.getVelocity
import best.spaghetcodes.kira.utils.Extensions.rotateLeft
import best.spaghetcodes.kira.utils.Extensions.scale
import net.minecraft.block.Block
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.util.BlockPos
import net.minecraft.util.Vec3

object WorldUtils {

    /** Centre de l'arène dans les modes où la carte est posée à l'origine. */
    val CENTER = Vec3(0.0, 0.0, 0.0)

    /** Bloc situé [distance] blocs devant le joueur. [height] vaut 0 pour les pieds, 1 un bloc plus haut. */
    fun blockInFront(player: EntityPlayer, distance: Float, height: Float = 0f): Block {
        val look = player.lookVec
        return blockAt(player, look.xCoord * distance, height, look.zCoord * distance)
    }

    /** Bloc que le joueur atteindra dans [ticks] ticks à sa vitesse actuelle. */
    fun blockInPath(player: EntityPlayer, ticks: Int, height: Float = 0f): Block {
        val velocity = player.getVelocity()
        return blockAt(player, velocity.xCoord * ticks, height, velocity.zCoord * ticks)
    }

    fun isPathClear(player: EntityPlayer, distance: Float): Boolean =
        blockInFront(player, distance, 0.5f) == Blocks.air

    /** Vrai s'il y a du vide derrière le joueur, à moins de [distance] blocs. */
    fun airInBack(player: EntityPlayer, distance: Float): Boolean {
        val back = EntityUtils.get2dLookVec(player).rotateLeft(180.0)
        val feet = player.position
        val y = feet.y - if (player.onGround) 0.2 else 1.4
        return (1..distance.toInt()).any { step ->
            block(BlockPos(feet.x + back.xCoord * step, y, feet.z + back.zCoord * step)) == Blocks.air
        }
    }

    /** Vrai si le joueur est en l'air sans rien sous lui sur quatre blocs : il tombe de la plateforme. */
    fun entityOffEdge(player: EntityPlayer): Boolean {
        if (player.onGround) return false
        val below = player.positionVector.addVector(0.0, -4.0, 0.0)
        return FEET_OFFSETS.none { (x, z) -> block(BlockPos(below.addVector(x, 0.0, z))) != Blocks.air }
    }

    /** Vrai si aller à gauche rapproche de [point], faux si c'est à droite. */
    fun leftOrRightToPoint(player: EntityPlayer, point: Vec3): Boolean {
        val look = EntityUtils.get2dLookVec(player)
        val left = player.positionVector.add(look.rotateLeft(90.0).scale(2.0))
        val right = player.positionVector.add(look.rotateLeft(-90.0).scale(2.0))
        return left.distanceTo(point) < right.distanceTo(point)
    }

    private fun blockAt(player: EntityPlayer, dx: Double, height: Float, dz: Double): Block =
        block(player.position.add(dx, -0.2 + height, dz))

    private fun block(pos: BlockPos): Block = mc.theWorld.getBlockState(pos).block

    private val FEET_OFFSETS = listOf(0.2 to 0.0, 0.0 to 0.2, -0.2 to 0.0, 0.2 to -0.2)
}
