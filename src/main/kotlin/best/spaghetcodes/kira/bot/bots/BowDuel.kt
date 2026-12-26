package best.spaghetcodes.kira.bot.bots

import best.spaghetcodes.kira.bot.Match
import best.spaghetcodes.kira.bot.Strategy
import best.spaghetcodes.kira.bot.features.ArrowDodge
import best.spaghetcodes.kira.bot.features.BowShooter
import best.spaghetcodes.kira.bot.features.Dash
import best.spaghetcodes.kira.bot.features.Side
import best.spaghetcodes.kira.bot.features.Strafe
import best.spaghetcodes.kira.bot.player.Aim
import best.spaghetcodes.kira.bot.player.Inventory
import best.spaghetcodes.kira.bot.player.Movement
import best.spaghetcodes.kira.bot.tuning.ParamValues
import best.spaghetcodes.kira.utils.Extensions.rotateLeft
import best.spaghetcodes.kira.utils.RandomUtils
import best.spaghetcodes.kira.utils.WorldUtils
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.util.Vec3

/**
 * Bow : rien que l'arc.
 *
 * Bander l'arc ralentit cinq fois, sauf en l'air, où l'élan reste. Entre deux tirs, le bot se tourne donc sur le
 * côté, court, saute, et bande l'arc pendant le saut. Il ne se sert pas de ses perles : les 5 points de vie
 * qu'elles coûtent font perdre plus de duels que la fuite n'en sauve.
 */
class BowDuel(match: Match, values: ParamValues) : Strategy(match) {

    private val params = BowParams(values)
    private val bow = BowShooter()
    private val dash = Dash()
    private val arrowDodge = ArrowDodge(bow, dash)

    /** Côté du dernier élan. */
    private var side = Side.random()

    override fun onStart() {
        Aim.start()
        Movement.startSprinting()
        Inventory.select("bow")
    }

    /** Sur une grande carte, l'adversaire n'est visible qu'une fois assez près. */
    override fun onSearch(player: EntityPlayer) {
        dash.stop()
        Movement.startForward()
        Movement.startJumping()
    }

    override fun onOpponentFound() {
        Movement.stopForward()
        Movement.stopJumping()
    }

    override fun onTick(player: EntityPlayer, opponent: EntityPlayer, distance: Float) {
        if (!player.isSprinting) Movement.startSprinting()
        if (arrowDodge.tick(player, distance)) return
        if (!bow.isBusy && !Inventory.isHolding("bow")) Inventory.select("bow")
        val isHidden = !WorldUtils.isClear(eyes(player), torso(opponent))
        when {
            bow.isDrawing -> Strafe.towards(side)
            !player.onGround && !isHidden && canShoot(distance) -> shoot()
            dash.isActive && !dash.hasLanded(player) -> dash.tick(player)
            player.onGround -> move(player, opponent, distance, isHidden)
        }
    }

    private fun canShoot(distance: Float): Boolean = distance <= MAX_SHOT_DISTANCE && Inventory.count("arrow") > 0

    private fun shoot() {
        dash.stop()
        bow.shoot()
    }

    private fun move(player: EntityPlayer, opponent: EntityPlayer, distance: Float, isHidden: Boolean) {
        val towards = Vec3(opponent.posX - player.posX, 0.0, opponent.posZ - player.posZ).normalize()
        val direction = if (isHidden) wayAround(player, opponent, towards) else circle(player, towards, distance)
        if (direction != null) dash.start(player, direction) else shoot()
    }

    /** De côté à la bonne distance, plutôt en avant de loin, plutôt en arrière de près. */
    private fun circle(player: EntityPlayer, towards: Vec3, distance: Float): Vec3? {
        if (RandomUtils.randomBool()) side = side.opposite
        val angle = (90 - (distance - params.fightDistance) * DEGREES_PER_BLOCK).coerceIn(30.0, 130.0)
        val varied = angle + RandomUtils.randomDoubleInRange(-12.0, 12.0)
        return findDirection(towards, listOf(varied) + CIRCLE_ANGLES) { Dash.hasRoom(player, it) }
    }

    /** Un mur cache l'adversaire : va à l'endroit le plus proche d'où le tirer ou, à défaut, vers lui. */
    private fun wayAround(player: EntityPlayer, opponent: EntityPlayer, towards: Vec3): Vec3? {
        for (length in SEARCH_LENGTHS) {
            val way = findDirection(towards, SEARCH_ANGLES) {
                val there = eyes(player).addVector(it.xCoord * length, 0.0, it.zCoord * length)
                WorldUtils.isClear(there, torso(opponent)) && WorldUtils.hasRoom(player, it, length)
            }
            if (way != null) return way
        }
        return findDirection(towards, SEARCH_ANGLES) { Dash.hasRoom(player, it) }
    }

    /**
     * Première direction qui convient parmi [angles], comptés depuis l'adversaire. À angle égal, garde le même
     * côté : hésiter devant un mur ne mènerait nulle part.
     */
    private fun findDirection(towards: Vec3, angles: List<Double>, isGood: (Vec3) -> Boolean): Vec3? {
        for (angle in angles) for (choice in listOf(side, side.opposite)) {
            val direction = towards.rotateLeft(if (choice == Side.LEFT) angle else -angle)
            if (isGood(direction)) {
                side = choice
                return direction
            }
        }
        return null
    }

    private fun eyes(player: EntityPlayer) = Vec3(player.posX, player.posY + player.eyeHeight, player.posZ)

    private fun torso(player: EntityPlayer) = Vec3(player.posX, player.posY + 1.0, player.posZ)

    private companion object {
        /** De plus loin, une flèche met trop longtemps à arriver pour toucher : autant se rapprocher d'abord. */
        const val MAX_SHOT_DISTANCE = 40f

        const val DEGREES_PER_BLOCK = 6.0
        val CIRCLE_ANGLES = listOf(90.0, 60.0, 30.0, 120.0, 150.0)

        /** Chemins essayés pour contourner un mur : longueurs en blocs, et angles depuis l'adversaire. */
        val SEARCH_LENGTHS = listOf(3, 6, 9, 12)
        val SEARCH_ANGLES = (0..180 step 15).map { it.toDouble() }
    }
}
