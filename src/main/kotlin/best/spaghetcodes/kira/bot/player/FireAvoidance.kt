package best.spaghetcodes.kira.bot.player

import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.utils.EntityUtils
import best.spaghetcodes.kira.utils.WorldUtils
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.util.BlockPos
import net.minecraft.util.Vec3
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Évite le feu au sol : le contourne, saute par-dessus, ou en sort au plus vite.
 *
 * Essaie d'avance chaque façon de marcher sur une demi-seconde, et garde celle qui brûle le moins sans trop
 * s'écarter de là où la stratégie voulait aller. Le regard ne change pas : le bot continue de viser l'adversaire.
 */
object FireAvoidance {

    /** À appeler à chaque demi-tick, une fois les touches choisies par la stratégie. */
    fun tick(player: EntityPlayer, opponent: EntityPlayer?) {
        val fires = firesAround(player)
        if (fires.isEmpty()) return
        val plan = Plan(player, opponent, fires)
        if (plan.isSafe) return

        val best = plan.best()
        Keys.force(Key.FORWARD, best.forward > 0)
        Keys.force(Key.BACK, best.forward < 0)
        Keys.force(Key.LEFT, best.left > 0)
        Keys.force(Key.RIGHT, best.left < 0)
        Keys.force(Key.JUMP, best.jumps)
    }

    private fun firesAround(player: EntityPlayer): List<BlockPos> {
        val feet = BlockPos(player.posX, player.posY + 0.01, player.posZ)
        return BlockPos.getAllInBox(feet.add(-RADIUS, -1, -RADIUS), feet.add(RADIUS, 1, RADIUS))
            .filter { mc.theWorld.getBlockState(it).block === Blocks.fire }
    }

    private class Plan(private val player: EntityPlayer, opponent: EntityPlayer?, private val fires: List<BlockPos>) {

        private val ground = WorldUtils.groundBelow(player)

        private val wanted = Walk.Input(
            axis(Key.FORWARD, Key.BACK), axis(Key.LEFT, Key.RIGHT), Keys.isHeld(Key.JUMP)
        )

        /** Où la stratégie veut aller : les pas de côté ne comptent que si elle n'avance ni ne recule. */
        private val goal: Vec3? = Movement.direction(player, wanted.forward, if (wanted.forward == 0) wanted.left else 0)

        /** Avancer davantage ferait dépasser l'adversaire. */
        private val room = if (opponent == null || wanted.forward <= 0) Double.MAX_VALUE
        else (EntityUtils.getDistanceNoY(player, opponent) - CONTACT).coerceAtLeast(0.0)

        val isSafe: Boolean
            get() = burningTicks(wanted) == 0

        fun best(): Walk.Input = WAYS.filter(::hasRoom).minByOrNull(::cost) ?: wanted

        private fun axis(positive: Key, negative: Key): Int =
            (if (Keys.isHeld(positive)) 1 else 0) - (if (Keys.isHeld(negative)) 1 else 0)

        private fun hasRoom(way: Walk.Input): Boolean {
            val direction = Movement.direction(player, way.forward, way.left) ?: return true
            return WorldUtils.hasRoom(player, direction, ROOM)
        }

        private fun burningTicks(way: Walk.Input): Int {
            val walk = Walk(player, ground)
            return walk.burningTicks(way)
        }

        private fun Walk.burningTicks(way: Walk.Input): Int = (1..TICKS).count {
            step(way)
            isBurning(this)
        }

        private fun isBurning(walk: Walk): Boolean = fires.any {
            abs(walk.x - it.x - 0.5) < REACH && abs(walk.z - it.z - 0.5) < REACH && walk.y < it.y + 1 && walk.y + HEIGHT > it.y
        }

        /** En blocs : le chemin perdu, plus le prix de chaque tick dans le feu. */
        private fun cost(way: Walk.Input): Double {
            val walk = Walk(player, ground)
            val burning = walk.burningTicks(way)
            val dx = walk.x - player.posX
            val dz = walk.z - player.posZ
            val progress = if (goal == null) -hypot(dx, dz) / 2 else (dx * goal.xCoord + dz * goal.zCoord).let { if (it > room) 2 * room - it else it }
            val changes = abs(way.forward - wanted.forward) + abs(way.left - wanted.left)
            return burning * BURNING_COST - progress + changes * CHANGE_COST + if (way.jumps && !wanted.jumps) JUMP_COST else 0.0
        }
    }

    private const val RADIUS = 4
    private const val TICKS = 12
    private const val ROOM = 2

    /** Distance à laquelle les deux joueurs se touchent presque. */
    private const val CONTACT = 1.5

    /** Chaque dégât du feu arrête net le joueur, et y rester une seconde l'enflamme pour huit. */
    private const val BURNING_COST = 0.4

    /** En l'air, on ne se dirige presque plus. */
    private const val JUMP_COST = 0.5
    private const val CHANGE_COST = 0.05

    /** Un demi-bloc et la moitié du corps, avec un peu de marge. */
    private const val REACH = 0.85
    private const val HEIGHT = 1.8

    private val WAYS = (-1..1).flatMap { forward ->
        (-1..1).flatMap { left -> listOf(false, true).map { jumps -> Walk.Input(forward, left, jumps) } }
    }.filterNot { it.jumps && it.forward <= 0 }
}
