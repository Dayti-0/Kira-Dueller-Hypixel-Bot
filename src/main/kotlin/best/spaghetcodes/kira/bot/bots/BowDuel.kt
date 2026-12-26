package best.spaghetcodes.kira.bot.bots

import best.spaghetcodes.kira.bot.Match
import best.spaghetcodes.kira.bot.Script
import best.spaghetcodes.kira.bot.ScriptScope
import best.spaghetcodes.kira.bot.Strategy
import best.spaghetcodes.kira.bot.features.ArrowDodge
import best.spaghetcodes.kira.bot.features.BowShooter
import best.spaghetcodes.kira.bot.features.Side
import best.spaghetcodes.kira.bot.features.Strafe
import best.spaghetcodes.kira.bot.pause
import best.spaghetcodes.kira.bot.player.Aim
import best.spaghetcodes.kira.bot.player.Inventory
import best.spaghetcodes.kira.bot.player.Mouse
import best.spaghetcodes.kira.bot.player.Movement
import best.spaghetcodes.kira.bot.tuning.ParamValues
import best.spaghetcodes.kira.bot.waitUntil
import best.spaghetcodes.kira.utils.RandomUtils
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemBow

/**
 * Bow : rien que l'arc, et quelques perles.
 *
 * Tire sans arrêt en marchant toujours du même côté, et change de sens dès que l'adversaire lâche
 * sa flèche. Les perles servent à s'éloigner quand il approche.
 */
class BowDuel(match: Match, values: ParamValues) : Strategy(match) {

    private val params = BowParams(values)
    private val bow = BowShooter()
    private val arrowDodge = ArrowDodge(bow)
    private val pearl = Script()

    private var pearlAt = 0L
    private var shotAt = 0L
    private var side = Side.random()
    private var nextFlipAt = 0L
    private var opponentWasDrawing = false

    override fun onStart() {
        Aim.start()
        Movement.startSprinting()
        Inventory.select("bow")
    }

    /** Sur une grande carte, l'adversaire n'est visible qu'une fois assez près. */
    override fun onSearch(player: EntityPlayer) = Movement.startForward()

    override fun onOpponentFound() = Movement.stopForward()

    override fun onTick(player: EntityPlayer, opponent: EntityPlayer, distance: Float) {
        if (!player.isSprinting) Movement.startSprinting()
        if (pearl.isRunning) return
        if (arrowDodge.tick(player, distance)) return
        if (!Inventory.isHolding("bow")) Inventory.select("bow")
        if (shouldEscape(distance)) return pearl.run { throwPearlAway() }

        if (now() - shotAt >= params.shotPauseMs && Inventory.count("arrow") > 0) bow.shoot { shotAt = now() }
        dodge(opponent)
    }

    /** Sa flèche part vers là où j'allais : repartir aussitôt de l'autre côté la fait passer à côté. */
    private fun dodge(opponent: EntityPlayer) {
        val isDrawing = opponent.isUsingItem && opponent.heldItem?.item is ItemBow
        val hasShot = opponentWasDrawing && !isDrawing
        opponentWasDrawing = isDrawing
        if (hasShot || now() >= nextFlipAt) {
            side = side.opposite
            nextFlipAt = now() + RandomUtils.randomIntInRange(1000, 2000)
        }
        Strafe.towards(side)
    }

    private fun shouldEscape(distance: Float): Boolean =
        distance <= params.pearlEscapeDist && !bow.isBusy && now() - pearlAt > params.pearlCooldownMs && Inventory.has("pearl")

    /** Dos à l'adversaire, un peu vers le haut : la perle retombe une trentaine de blocs plus loin. */
    private suspend fun ScriptScope.throwPearlAway() {
        pearlAt = now()
        Inventory.select("pearl")
        Aim.isFleeing = true
        Aim.heldPitch = -RandomUtils.randomIntInRange(12, 22).toFloat()
        waitUntil(700) { Aim.error <= 8f }
        pause(40..80)
        Mouse.rightClick(RandomUtils.randomIntInRange(95, 125))
        pause(150..220)
        Aim.isFleeing = false
        Aim.heldPitch = null
        Inventory.select("bow")
    }
}
