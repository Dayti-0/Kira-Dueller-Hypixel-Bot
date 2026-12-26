package best.spaghetcodes.kira.bot.features

import best.spaghetcodes.kira.bot.ScriptScope
import best.spaghetcodes.kira.bot.pause
import best.spaghetcodes.kira.bot.player.Aim
import best.spaghetcodes.kira.bot.player.Inventory
import best.spaghetcodes.kira.bot.player.Mouse
import best.spaghetcodes.kira.bot.player.Movement
import best.spaghetcodes.kira.bot.waitUntil
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.utils.RandomUtils
import net.minecraft.item.ItemPotion
import net.minecraft.item.ItemStack
import net.minecraft.potion.Potion
import net.minecraft.potion.PotionEffect

/** Potions reconnues à leurs effets : leur nom et leur numéro changent d'un kit à l'autre. */
object Potions {

    /** Case d'une potion qui a l'un de ces [effects], ou -1. [splash] : à jeter ou à boire, peu importe si null. */
    fun find(vararg effects: Potion, splash: Boolean? = null): Int = Inventory.find { stack ->
        (splash == null || ItemPotion.isSplash(stack.itemDamage) == splash) &&
            effectsOf(stack).any { effect -> effects.any { it.id == effect.potionID } }
    }

    private fun effectsOf(stack: ItemStack): List<PotionEffect> =
        (stack.item as? ItemPotion)?.getEffects(stack).orEmpty()
}

/** Jette dans la direction du regard la potion que [select] met en main, puis reprend l'épée. */
suspend fun ScriptScope.throwPotion(select: () -> Boolean): Boolean {
    Mouse.stopClicking()
    Mouse.releaseRight()
    if (!select()) return false
    pause(150..300)
    Mouse.rightClick(RandomUtils.randomIntInRange(80, 120))
    pause(160..240)
    Inventory.select("sword")
    return true
}

/**
 * Jette à ses pieds la potion que [select] met en main. Si l'adversaire est à moins de
 * [safeDistance] blocs, s'en éloigne d'abord, [retreatMaxMs] millisecondes au plus.
 */
suspend fun ScriptScope.splashAtFeet(
    safeDistance: Float, retreatMaxMs: Int, distance: () -> Float, select: () -> Boolean
): Boolean {
    Movement.stopJumping()
    if (distance() < safeDistance) {
        Aim.isFleeing = true
        Movement.startForward()
        waitUntil(retreatMaxMs) { distance() >= safeDistance }
        Aim.isFleeing = false
    }
    Movement.stopForward()
    waitUntil(420) { mc.thePlayer?.onGround == true }
    lookDown(70..80)
    val isThrown = throwPotion(select)
    Aim.heldPitch = null
    Movement.startForward()
    return isThrown
}

/** Baisse tout de suite la tête, et la garde baissée jusqu'à ce que [Aim.heldPitch] soit rendu. */
fun lookDown(pitch: IntRange) {
    val angle = RandomUtils.randomIntInRange(pitch).toFloat()
    Aim.heldPitch = angle
    mc.thePlayer?.rotationPitch = angle
}

/**
 * Mange ou boit jusqu'au bout ce que [select] met en main, puis reprend l'épée.
 * Recommence une fois si le serveur n'a pas pris le clic. Renvoie faux si rien n'a été consommé.
 */
suspend fun ScriptScope.consume(select: () -> Boolean): Boolean {
    Mouse.stopClicking()
    var isDone = false
    for (attempt in 1..2) {
        Mouse.releaseRight()
        if (!select()) break
        pause(80..130)
        val before = heldCount()
        Mouse.rightClick(HOLD_MS)
        if (waitUntil(START_TIMEOUT_MS) { isUsingItem() }) {
            // Bouton toujours enfoncé, le jeu entame aussitôt la suivante : c'est le compte qui dit que c'est fini
            isDone = waitUntil(HOLD_MS) { !isUsingItem() || heldCount() < before }
            break
        }
    }
    Mouse.releaseRight()
    Inventory.select("sword")
    return isDone
}

private fun isUsingItem(): Boolean = mc.thePlayer?.isUsingItem == true

private fun heldCount(): Int = mc.thePlayer?.heldItem?.stackSize ?: 0

/** Manger ou boire prend 1,6 s : la marge couvre la latence. */
private const val HOLD_MS = 2600
private const val START_TIMEOUT_MS = 300
