package best.spaghetcodes.kira.bot.bots

import best.spaghetcodes.kira.bot.Bot
import best.spaghetcodes.kira.bot.Match
import best.spaghetcodes.kira.bot.Script
import best.spaghetcodes.kira.bot.ScriptScope
import best.spaghetcodes.kira.bot.Strategy
import best.spaghetcodes.kira.bot.features.BowShooter
import best.spaghetcodes.kira.bot.features.OpponentWatch
import best.spaghetcodes.kira.bot.features.RodParams
import best.spaghetcodes.kira.bot.features.RodTactics
import best.spaghetcodes.kira.bot.features.Side
import best.spaghetcodes.kira.bot.features.Strafe
import best.spaghetcodes.kira.bot.features.consume
import best.spaghetcodes.kira.bot.features.throwPotion
import best.spaghetcodes.kira.bot.pause
import best.spaghetcodes.kira.bot.player.Aim
import best.spaghetcodes.kira.bot.player.Inventory
import best.spaghetcodes.kira.bot.player.Mouse
import best.spaghetcodes.kira.bot.player.Movement
import best.spaghetcodes.kira.bot.tuning.ParamValues
import best.spaghetcodes.kira.bot.waitUntil
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.utils.EntityUtils
import best.spaghetcodes.kira.utils.Extensions.getVelocity
import best.spaghetcodes.kira.utils.RandomUtils
import best.spaghetcodes.kira.utils.WorldUtils
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.potion.Potion
import kotlin.math.abs
import kotlin.math.max

/**
 * OP : épée, canne, arc, briquet, pommes en or, deux potions de vitesse et deux de régénération.
 *
 * Prend une potion de chaque en courant vers l'adversaire et garde les autres pour la suite, mange
 * dès que la vie baisse, et profite des moments où l'adversaire est occupé pour lui tirer dessus.
 */
class OP(match: Match, values: ParamValues) : Strategy(match) {

    private val params = OpParams(values)
    private val opponentWatch = OpponentWatch(values)
    private val bow = BowShooter()
    private val rod = RodTactics(RodParams(values), opponentWatch, bow)

    // Potions et repas : un seul à la fois, et rien d'autre pendant ce temps
    private val potion = Script()
    private val meal = Script()
    private var potionAt = 0L
    private var speedAt = 0L
    private var regenAt = 0L
    private var mealAt = 0L

    /** Tirs déjà faits pendant que l'adversaire est occupé. */
    private var shotsWhileBusy = 0

    // Déplacement
    private var pushForwardUntil = 0L
    private var noJumpUntil = 0L
    private var canStrafe = false
    private var side = Side.random()
    private var sideChangedAt = 0L
    private var nextFlipAt = 0L
    private var longStrafeUntil = 0L

    override fun onStart() {
        Aim.start()
        Mouse.startClicking()
        Movement.startForward()
        Movement.startSprinting()
        potion.run {
            pause(220..380)
            throwAhead(SPLASH_SPEED)
            if (distanceToOpponent() >= OPENING_REGEN_DISTANCE) throwAhead(SPLASH_REGENERATION)
        }
    }

    override fun onSearch(player: EntityPlayer) = updateJump(Float.MAX_VALUE)

    override fun onHitLanded() {
        if (Inventory.isHolding("rod")) {
            Movement.wTap(300)
        } else if (Inventory.isHolding("sword")) {
            // Bloquer relance le sprint comme un W-tap, sans s'arrêter d'avancer
            if (distanceToOpponent() < 2f) {
                Mouse.rightClick(RandomUtils.randomIntInRange(60, 90))
            } else {
                Movement.wTap(100)
            }
            pushForwardUntil = now() + RandomUtils.randomIntInRange(220, 280)
        }
    }

    override fun onTick(player: EntityPlayer, opponent: EntityPlayer, distance: Float) {
        opponentWatch.update(opponent)
        rod.observe(opponent, distance)
        if (!opponentWatch.isBusy) shotsWhileBusy = 0
        if (player.isPotionActive(Potion.moveSpeed) && player.isPotionActive(Potion.regeneration)) canStrafe = true
        if (now() - match.startedAt >= OPENING_MS) canStrafe = true

        if (!player.isSprinting) Movement.startSprinting()
        if (potion.isRunning || meal.isRunning) {
            Mouse.stopClicking()
            Strafe.stop()
            return
        }
        Aim.heldPitch = null
        Aim.isFleeing = false
        Mouse.startClicking()

        updateJump(distance)
        moveForward(distance)
        if (WorldUtils.blockInPath(player, RandomUtils.randomIntInRange(3, 7), 1f) == Blocks.fire) {
            Movement.singleJump(RandomUtils.randomIntInRange(200, 400))
        }

        if (!areHandsTaken()) {
            if (distance < 1.5f && !Inventory.isHolding("sword")) Inventory.select("sword")
            if (shouldEat(player, distance)) return eat(opponent, distance)
            if (needsSpeed(player)) return potion.run { throwAtFeet(SPLASH_SPEED) }
            if (needsRegeneration(player)) return potion.run { throwAtFeet(SPLASH_REGENERATION) }
            if (shootBusyOpponent(player, opponent, distance)) return
        }
        if (rod.tryCast(player, opponent, distance, opponentWatch.isAiming)) return
        val turnsAway = EntityUtils.entityFacingAway(player, opponent)
        if (!areHandsTaken() && tryBow(distance, turnsAway)) return
        strafe(player, distance, turnsAway)
    }

    /** Un lancer ou un tir est en cours. */
    private fun areHandsTaken(): Boolean =
        Aim.leadsTarget || rod.isBusy || (Mouse.isRightDown && !Bot.isBlocking)

    // --- Potions

    private fun needsSpeed(player: EntityPlayer): Boolean =
        isPotionAllowed() && !player.isPotionActive(Potion.moveSpeed) && now() - speedAt > 15_000 &&
            Inventory.hasDamage(SPLASH_SPEED)

    /** La régénération sert surtout entre les pommes, ou quand il n'y en a plus. */
    private fun needsRegeneration(player: EntityPlayer): Boolean {
        if (!isPotionAllowed() || player.isPotionActive(Potion.regeneration) || player.health > REGEN_HEALTH) return false
        if (!Inventory.hasDamage(SPLASH_REGENERATION)) return false
        val sinceMeal = now() - mealAt
        if (!Inventory.has("apple")) return sinceMeal >= 6000
        return sinceMeal >= max(params.secondRegenGapDelayMs, 6000) && !opponentWatch.isBusy
    }

    private fun isPotionAllowed(): Boolean = now() - match.startedAt >= OPENING_MS && now() - potionAt > 3500

    /** Jette une potion devant soi sans ralentir, et passe dans le nuage en courant. */
    private suspend fun ScriptScope.throwAhead(potionId: Int) {
        val player = mc.thePlayer ?: return
        Movement.startForward()
        Movement.startSprinting()
        Movement.stopJumping()
        waitUntil(800) { player.onGround && player.getVelocity().let { abs(it.xCoord) + abs(it.zCoord) } > 0.15 }
        pause(160..240)
        Aim.heldPitch = if (RandomUtils.randomBool()) 0f else -RandomUtils.randomIntInRange(6, 12).toFloat()
        splash(potionId)
        Movement.singleJump(RandomUtils.randomIntInRange(180, 240))
    }

    /** Jette une potion à ses pieds. Si l'adversaire est trop près, s'en éloigne d'abord. */
    private suspend fun ScriptScope.throwAtFeet(potionId: Int) {
        val player = mc.thePlayer ?: return
        Movement.stopJumping()
        if (distanceToOpponent() < params.feetSplashSafeDistance) {
            Aim.isFleeing = true
            Movement.startForward()
            waitUntil(params.feetSplashRetreatMaxMs) { distanceToOpponent() >= params.feetSplashSafeDistance }
            Aim.isFleeing = false
        }
        Movement.stopForward()
        waitUntil(420) { player.onGround }
        val pitch = RandomUtils.randomIntInRange(70, 80).toFloat()
        Aim.heldPitch = pitch
        player.rotationPitch = pitch
        splash(potionId)
        Movement.startForward()
        noJumpUntil = now() + 2000
    }

    private suspend fun ScriptScope.splash(potionId: Int) {
        throwPotion { Inventory.selectByDamage(potionId) }
        Aim.heldPitch = null
        potionAt = now()
        if (potionId == SPLASH_SPEED) speedAt = potionAt else regenAt = potionAt
    }

    // --- Pommes en or

    private fun shouldEat(player: EntityPlayer, distance: Float): Boolean {
        if (now() - mealAt < 4500 || now() - potionAt < 3500 || !Inventory.has("apple")) return false
        // L'adversaire est occupé et assez loin : c'est le moment, même sans urgence
        if (opponentWatch.isBusy && distance >= 3f && player.health + player.absorptionAmount <= 14f) return true
        return player.health < if (now() - regenAt < 30_000) 8f else 10f
    }

    private fun eat(opponent: EntityPlayer, distance: Float) = meal.run {
        mealAt = now()
        Movement.stopForward()
        Movement.startBackward()
        keepAway(opponent, distance)
        consume { Inventory.select("apple") }
        Movement.stopBackward()
        Movement.startForward()
    }

    /** Repousse l'adversaire avant de manger : un feu entre les deux joueurs, ou un coup de canne. */
    private suspend fun ScriptScope.keepAway(opponent: EntityPlayer, distance: Float) {
        if (distance <= 3.5f && Inventory.select("flintandsteel")) {
            val pitch = RandomUtils.randomIntInRange(44, 50).toFloat()
            Aim.heldPitch = pitch
            mc.thePlayer?.rotationPitch = pitch
            Mouse.releaseRight()
            Mouse.rightClick(RandomUtils.randomIntInRange(80, 110))
            pause(200..290)
            Aim.heldPitch = null
        } else if (distance in 3.5f..6f && rod.isReady) {
            rod.cast(opponent, distance)
            waitUntil(500) { !rod.isBusy }
        }
    }

    // --- Arc

    private fun shootBusyOpponent(player: EntityPlayer, opponent: EntityPlayer, distance: Float): Boolean {
        // De plus près, courir le frapper rapporte plus qu'une flèche
        if (!opponentWatch.isBusy || shotsWhileBusy >= 2 || distance !in 9f..20f) return false
        if (!hasArrow() || !player.canEntityBeSeen(opponent)) return false
        shotsWhileBusy++
        bow.shoot(850..1000)
        return true
    }

    private fun tryBow(distance: Float, turnsAway: Boolean): Boolean {
        val isInRange = if (turnsAway) distance in 10f..30f else distance in 28f..33f
        if (!isInRange || !hasArrow() || now() - potionAt <= 5000) return false
        bow.shoot()
        return true
    }

    private fun hasArrow(): Boolean = Inventory.has("bow") && Inventory.count("arrow") > 0

    // --- Déplacement

    /** Saute pour aller plus vite de loin, sauf si l'adversaire peut viser : en l'air, on ne s'écarte plus. */
    private fun updateJump(distance: Float) {
        val canBeAimedAt = opponentWatch.holdsBow || (opponentWatch.holdsRod && distance < 15f)
        if (distance > 8.8f && speedAt != 0L && now() >= noJumpUntil && !canBeAimedAt) {
            Movement.startJumping()
        } else {
            Movement.stopJumping()
        }
    }

    private fun moveForward(distance: Float) {
        if (distance < 1.4f && now() >= pushForwardUntil) Movement.stopForward() else Movement.startForward()
    }

    private fun strafe(player: EntityPlayer, distance: Float, turnsAway: Boolean) {
        when {
            !canStrafe -> Strafe.stop()
            turnsAway -> Strafe.towards(Side.left(WorldUtils.leftOrRightToPoint(player, WorldUtils.CENTER)))
            distance >= 8f && (opponentWatch.holdsBow || opponentWatch.holdsRod) -> Strafe.wander()
            else -> {
                if (distance < 3.8f) updateCloseStrafe(distance) else updateMidStrafe(distance)
                Strafe.towards(side)
            }
        }
    }

    /** Au contact : surtout de longs pas du même côté, entrecoupés de changements rapides. */
    private fun updateCloseStrafe(distance: Float) {
        val now = now()
        if (now < longStrafeUntil) return
        val longChance = params.longStrafeChance + when {
            distance < 2.5f -> 15
            distance < 3.2f -> 5
            else -> 0
        }
        if (RandomUtils.randomIntInRange(1, 100) <= longChance) {
            longStrafeUntil = now + RandomUtils.randomIntInRange(1200, 2500)
            nextFlipAt = longStrafeUntil + RandomUtils.randomIntInRange(100, 300)
            side = Side.random()
        } else if (now >= nextFlipAt) {
            side = side.opposite
            nextFlipAt = now + when {
                distance < 2.0f -> RandomUtils.randomIntInRange(120, 160)
                distance < 2.8f -> RandomUtils.randomIntInRange(180, 250)
                else -> RandomUtils.randomIntInRange(220, 300)
            }
        }
    }

    private fun updateMidStrafe(distance: Float) {
        if (distance >= 6.5f) return
        val pause = if (distance < 5.5f) 1500..2200 else 2000..3000
        if (now() - sideChangedAt > RandomUtils.randomIntInRange(pause)) {
            side = side.opposite
            sideChangedAt = now()
        }
    }

    private companion object {
        /** Valeurs de dégâts des potions jetables du kit. */
        const val SPLASH_REGENERATION = 16385
        const val SPLASH_SPEED = 16386

        /** Durée de l'approche : pas de seconde potion avant. */
        const val OPENING_MS = 5500L

        /** En dessous, l'adversaire arriverait pendant le lancer. */
        const val OPENING_REGEN_DISTANCE = 19.5f

        /** Au-dessus, la régénération serait gaspillée. */
        const val REGEN_HEALTH = 16f
    }
}
