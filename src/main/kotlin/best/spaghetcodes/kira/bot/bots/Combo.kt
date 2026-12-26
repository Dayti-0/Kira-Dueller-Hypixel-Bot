package best.spaghetcodes.kira.bot.bots

import best.spaghetcodes.kira.bot.Match
import best.spaghetcodes.kira.bot.Script
import best.spaghetcodes.kira.bot.ScriptScope
import best.spaghetcodes.kira.bot.Strategy
import best.spaghetcodes.kira.bot.features.Strafe
import best.spaghetcodes.kira.bot.features.consume
import best.spaghetcodes.kira.bot.pause
import best.spaghetcodes.kira.bot.player.Aim
import best.spaghetcodes.kira.bot.player.Inventory
import best.spaghetcodes.kira.bot.player.Mouse
import best.spaghetcodes.kira.bot.player.Movement
import best.spaghetcodes.kira.bot.player.Projectile
import best.spaghetcodes.kira.bot.tuning.ParamValues
import best.spaghetcodes.kira.utils.EntityUtils
import best.spaghetcodes.kira.utils.RandomUtils
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.potion.Potion

/**
 * Combo : les coups s'enchaînent sans temps mort, celui qui garde l'autre en l'air gagne.
 *
 * Boit la force et mange une pomme avant le contact, puis remange avant la fin de la régénération.
 * Les perles servent à sortir d'un enchaînement ou à rattraper un adversaire qui s'éloigne.
 */
class Combo(match: Match, values: ParamValues) : Strategy(match) {

    private val params = ComboParams(values)

    /** Potion, pomme, perle ou armure : une seule chose à la fois, et sans frapper pendant ce temps. */
    private val action = Script()
    private var retryAt = 0L
    private var appleAt = 0L
    private var pearlAt = 0L

    private var jumpedAt = 0L

    override fun onStart() {
        Aim.start()
        Movement.startForward()
        Movement.startSprinting()
        action.run {
            drinkStrength()
            eatApple()
        }
    }

    /** Un seul tick : plus long, le W-tap laisserait l'adversaire retomber hors de portée. */
    override fun onHitLanded() = Movement.wTap()

    override fun onTick(player: EntityPlayer, opponent: EntityPlayer, distance: Float) {
        if (!player.isSprinting) Movement.startSprinting()
        if (!action.isRunning && now() >= retryAt) act(player, opponent, distance)

        if (action.isRunning) {
            Mouse.stopClicking()
        } else {
            if (!Inventory.isHolding("sword")) Inventory.select("sword")
            if (distance < 10f) Mouse.startClicking() else Mouse.stopClicking()
            Movement.startForward()
        }
        jump(player, distance)
        if (distance < Strafe.MIN_DISTANCE) Strafe.stop() else Strafe.wander()
    }

    // --- Objets

    /** Lance ce qui est le plus urgent, s'il y a lieu. */
    private fun act(player: EntityPlayer, opponent: EntityPlayer, distance: Float) {
        val brokenPiece = ARMOR.indices.firstOrNull {
            player.inventory.armorItemInSlot(it) == null && Inventory.has(ARMOR[it])
        }
        when {
            needsStrength(player) -> action.run { drinkStrength() }
            brokenPiece != null -> action.run { equip(ARMOR[brokenPiece]) }
            now() - appleAt >= APPLE_PERIOD_MS && Inventory.has("apple") -> action.run { eatApple() }
            canPearl() && isJuggled(player) -> action.run { throwPearl(80..120) }
            canPearl() && isOpponentLeaving(player, opponent, distance) -> action.run {
                // Autant remanger maintenant que juste après être arrivé au contact
                if (now() - appleAt >= APPLE_PERIOD_MS - 12_000) eatApple()
                throwPearl(300..600)
            }
        }
    }

    private fun needsStrength(player: EntityPlayer): Boolean {
        val ticksLeft = player.getActivePotionEffect(Potion.damageBoost)?.duration ?: 0
        return ticksLeft < STRENGTH_RENEWAL_TICKS && Inventory.has("potion")
    }

    private suspend fun ScriptScope.drinkStrength() {
        if (!consume { Inventory.select("potion") }) retryLater()
    }

    /** Recule en mangeant : à moitié arrêté, mieux vaut rester hors de portée. */
    private suspend fun ScriptScope.eatApple() {
        Movement.stopForward()
        Movement.startBackward()
        if (consume { Inventory.select("apple") }) appleAt = now() else retryLater()
        Movement.stopBackward()
        Movement.startForward()
    }

    /** Remplace une pièce d'armure cassée : un clic droit suffit quand l'emplacement est vide. */
    private suspend fun ScriptScope.equip(piece: String) {
        Mouse.releaseRight()
        Inventory.select(piece)
        pause(150..300)
        Mouse.rightClick(RandomUtils.randomIntInRange(100, 150))
        pause(200..300)
        Inventory.select("sword")
        retryLater()
    }

    private fun canPearl(): Boolean = now() - pearlAt > PEARL_COOLDOWN_MS && Inventory.has("pearl")

    /** Projeté en l'air par plusieurs coups d'affilée : une perle ramène au contact. */
    private fun isJuggled(player: EntityPlayer): Boolean =
        match.opponentCombo >= JUGGLE_HITS && !player.onGround && player.motionY > params.defensivePearlMinMotionY

    /** Au début, tout le monde s'éloigne pour manger : le poursuivre gaspillerait les perles. */
    private fun isOpponentLeaving(player: EntityPlayer, opponent: EntityPlayer, distance: Float): Boolean =
        now() - match.startedAt > CHASE_AFTER_MS && distance > params.quickPearlDistanceMin &&
            EntityUtils.entityFacingAway(opponent, player)

    /** Jette une perle sur l'adversaire, après [aimMs] pour laisser le temps de viser. */
    private suspend fun ScriptScope.throwPearl(aimMs: IntRange) {
        pearlAt = now()
        Mouse.releaseRight()
        Inventory.select("pearl")
        Aim.projectile = Projectile.ENDER_PEARL
        pause(aimMs)
        Mouse.rightClick(RandomUtils.randomIntInRange(100, 150))
        pause(250..300)
        Aim.projectile = null
        Inventory.select("sword")
    }

    /** Le serveur n'a pas suivi : on se bat un moment avant de réessayer. */
    private fun retryLater() {
        retryAt = now() + 1500
    }

    // --- Déplacement

    /** Saute pour arriver plus vite. Au contact, jamais : en l'air, on ne rattrape plus un adversaire repoussé. */
    private fun jump(player: EntityPlayer, distance: Float) {
        if (!player.onGround || distance <= 8f || now() - jumpedAt < params.farJumpCooldownMs) return
        Movement.singleJump(RandomUtils.randomIntInRange(130, 180))
        jumpedAt = now()
    }

    private companion object {
        /** Dans l'ordre des emplacements de Minecraft. */
        val ARMOR = listOf("boots", "leggings", "chestplate", "helmet")

        /** La régénération d'une pomme dure 30 s : on remange un peu avant. */
        const val APPLE_PERIOD_MS = 26_000L
        const val STRENGTH_RENEWAL_TICKS = 100
        const val JUGGLE_HITS = 5
        const val PEARL_COOLDOWN_MS = 3_000L
        const val CHASE_AFTER_MS = 45_000L
    }
}
