package best.spaghetcodes.kira.utils

import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.utils.Extensions.getVelocity
import best.spaghetcodes.kira.utils.Extensions.rotateLeft
import best.spaghetcodes.kira.utils.Extensions.scale
import net.minecraft.block.Block
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.util.AxisAlignedBB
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

    /** Vrai s'il n'y a que du vide à [distance] blocs devant le joueur. */
    fun isVoidAhead(player: EntityPlayer, distance: Float): Boolean = isVoidTowards(player, EntityUtils.get2dLookVec(player), distance)

    /** Vrai s'il y a du vide derrière le joueur, à moins de [distance] blocs. */
    fun isVoidBehind(player: EntityPlayer, distance: Int): Boolean {
        val back = EntityUtils.get2dLookVec(player).rotateLeft(180.0)
        return (1..distance).any { isVoidTowards(player, back, it.toFloat()) }
    }

    /** Vrai si le joueur est en l'air sans rien sous ses pieds : il tombe de la plateforme. */
    fun isFallingOff(player: EntityPlayer): Boolean =
        !player.onGround && FEET_OFFSETS.none { (x, z) -> !isVoid(player.posX + x, player.posY, player.posZ + z) }

    /** Vrai s'il y a la place de sauter sur [distance] blocs dans cette direction : ni mur, ni vide. */
    fun hasRoom(player: EntityPlayer, direction: Vec3, distance: Int): Boolean {
        val path = player.entityBoundingBox.addCoord(direction.xCoord * distance, 0.0, direction.zCoord * distance)
        val aboveStep = AxisAlignedBB(path.minX, path.minY + 1.0, path.minZ, path.maxX, path.maxY, path.maxZ)
        return mc.theWorld.getCollidingBoundingBoxes(player, aboveStep).isEmpty() &&
            (1..distance).none { isVoidTowards(player, direction, it.toFloat()) }
    }

    private fun isVoidTowards(player: EntityPlayer, direction: Vec3, distance: Float): Boolean =
        isVoid(player.posX + direction.xCoord * distance, player.posY, player.posZ + direction.zCoord * distance)

    /** Regarde plusieurs blocs plus bas : en plein saut, le sol est loin sous les pieds. */
    private fun isVoid(x: Double, y: Double, z: Double): Boolean =
        (0 until VOID_DEPTH).all { block(BlockPos(x, y - 0.2 - it, z)) == Blocks.air }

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

    /** Un saut monte à 1,25 bloc, et certaines plateformes ont des marches. */
    private const val VOID_DEPTH = 4

    private val FEET_OFFSETS = listOf(0.3 to 0.0, 0.0 to 0.3, -0.3 to 0.0, 0.0 to -0.3)
}
