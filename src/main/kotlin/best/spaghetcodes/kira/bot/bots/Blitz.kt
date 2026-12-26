package best.spaghetcodes.kira.bot.bots

import best.spaghetcodes.kira.bot.Bot
import best.spaghetcodes.kira.bot.Match
import best.spaghetcodes.kira.bot.Script
import best.spaghetcodes.kira.bot.ScriptScope
import best.spaghetcodes.kira.bot.Strategy
import best.spaghetcodes.kira.bot.features.BowShooter
import best.spaghetcodes.kira.bot.features.OpponentWatch
import best.spaghetcodes.kira.bot.features.Potions
import best.spaghetcodes.kira.bot.features.RodParams
import best.spaghetcodes.kira.bot.features.RodTactics
import best.spaghetcodes.kira.bot.features.Side
import best.spaghetcodes.kira.bot.features.Strafe
import best.spaghetcodes.kira.bot.features.consume
import best.spaghetcodes.kira.bot.features.splashAtFeet
import best.spaghetcodes.kira.bot.features.throwPotion
import best.spaghetcodes.kira.bot.player.Aim
import best.spaghetcodes.kira.bot.player.Inventory
import best.spaghetcodes.kira.bot.player.Mouse
import best.spaghetcodes.kira.bot.player.Movement
import best.spaghetcodes.kira.bot.tuning.ParamValues
import best.spaghetcodes.kira.utils.EntityUtils
import best.spaghetcodes.kira.utils.RandomUtils
import best.spaghetcodes.kira.utils.WorldUtils
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.potion.Potion

/**
 * Blitz : le contenu de la barre dépend du kit choisi par le joueur.
 *
 * Se bat à l'épée comme ailleurs, et se sert de ce qu'il trouve : arc de loin, canne à moyenne
 * distance, potions reconnues à leur effet, pommes en or.
 */
class Blitz(match: Match, values: ParamValues) : Strategy(match) {

    private val params = BlitzParams(values)
    private val opponentWatch = OpponentWatch(stillStep = 0.014, stillCount = 10, slowStep = 0.08, slowCount = 3)
    private val bow = BowShooter()
    private val rod = RodTactics(RodParams(values), opponentWatch, bow)

    /** Potion ou repas : un seul à la fois, et sans frapper pendant ce temps. */
    private val action = Script()
    private var actionAt = 0L
    private var shotAt = 0L
    private var side = Side.random()

    override fun onStart() {
        Aim.start()
        Mouse.startClicking()
        Movement.startForward()
        Movement.startSprinting()
        Inventory.select("sword")
    }

    override fun onHitLanded() = Movement.wTap(100)

    override fun onTick(player: EntityPlayer, opponent: EntityPlayer, distance: Float) {
        opponentWatch.update(opponent)
        rod.observe(opponent, distance)
        if (!player.isSprinting) Movement.startSprinting()
        if (action.isRunning) {
            Mouse.stopClicking()
            Strafe.stop()
            return
        }

        Mouse.startClicking()
        if (!areHandsTaken()) {
            if (!Inventory.isHolding("sword")) Inventory.select("sword")
            if (now() - actionAt > ACTION_PAUSE_MS && useItem(player, distance)) return
        }
        jump(player, distance)
        moveForward(distance)
        if (bow.isDrawing && distance < BOW_MIN_DISTANCE) bow.cancel()
        if (rod.tryCast(player, opponent, distance, opponentWatch.isAiming)) return
        if (canShoot(player, opponent, distance)) return bow.shoot { shotAt = now() }
        strafe(player, opponent, distance)
    }

    private fun areHandsTaken(): Boolean =
        bow.isBusy || rod.isBusy || (Mouse.isRightDown && !Bot.isBlocking)

    // --- Objets du kit

    /** Se soigne, se renforce ou affaiblit l'adversaire si c'est le moment. Vrai si un geste commence. */
    private fun useItem(player: EntityPlayer, distance: Float): Boolean {
        val isHurt = player.health < params.healHealth
        val wanted = (if (isHurt) HEALING else emptyList()) + (if (distance > SAFE_DISTANCE) BOOSTS else emptyList())
        val effect = wanted.firstOrNull { !player.isPotionActive(it) && Potions.find(it) >= 0 }
        when {
            effect != null && Potions.find(effect, splash = true) >= 0 -> act {
                splashAtFeet(SAFE_DISTANCE, 800, ::distanceToOpponent) { Inventory.selectSlot(Potions.find(effect, splash = true)) }
            }
            effect != null && distance > SAFE_DISTANCE -> act { consume { Inventory.selectSlot(Potions.find(effect)) } }
            isHurt && Inventory.has("appleGold") -> act {
                Movement.stopForward()
                Movement.startBackward()
                consume { Inventory.select("appleGold") }
                Movement.stopBackward()
                Movement.startForward()
            }
            distance in 3f..6f && Potions.find(*HARMFUL, splash = true) >= 0 -> act {
                throwPotion { Inventory.selectSlot(Potions.find(*HARMFUL, splash = true)) }
            }
            else -> return false
        }
        return true
    }

    private fun act(gesture: suspend ScriptScope.() -> Unit) = action.run {
        gesture()
        actionAt = now()
    }

    private fun canShoot(player: EntityPlayer, opponent: EntityPlayer, distance: Float): Boolean =
        distance in BOW_START_DISTANCE..35f && !areHandsTaken() && now() - shotAt > 400 &&
            Inventory.has("bow") && Inventory.count("arrow") > 0 && player.canEntityBeSeen(opponent)

    // --- Déplacement

    private fun jump(player: EntityPlayer, distance: Float) {
        if (distance > params.jumpAggroDist && !bow.isBusy) Movement.startJumping() else Movement.stopJumping()
        if (player.onGround && !WorldUtils.isPathClear(player, 2f)) Movement.singleJump(RandomUtils.randomIntInRange(150, 250))
    }

    private fun moveForward(distance: Float) {
        val isTooClose = distance < params.stopForwardDist || (distance < params.stopForwardComboDist && match.combo >= 1)
        if (isTooClose) Movement.stopForward() else Movement.startForward()
    }

    private fun strafe(player: EntityPlayer, opponent: EntityPlayer, distance: Float) {
        when {
            EntityUtils.entityFacingAway(player, opponent) ->
                Strafe.towards(Side.left(WorldUtils.leftOrRightToPoint(player, WorldUtils.CENTER)))
            distance < 8f -> {
                side = Strafe.against(player, opponent, side)
                Strafe.towards(side)
            }
            else -> Strafe.wander()
        }
    }

    private companion object {
        val HEALING = listOf(Potion.heal, Potion.regeneration)
        val BOOSTS = listOf(Potion.damageBoost, Potion.moveSpeed, Potion.resistance)
        val HARMFUL = arrayOf(Potion.harm, Potion.poison, Potion.weakness, Potion.moveSlowdown)

        /** Assez loin pour boire ou jeter une potion à ses pieds sans être dérangé. */
        const val SAFE_DISTANCE = 6f
        const val BOW_START_DISTANCE = 10f
        const val BOW_MIN_DISTANCE = 6f
        const val ACTION_PAUSE_MS = 1500L
    }
}
