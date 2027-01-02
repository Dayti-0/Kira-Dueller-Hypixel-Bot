package best.spaghetcodes.kira.bot.features

import best.spaghetcodes.kira.bot.player.Inventory
import best.spaghetcodes.kira.bot.player.Projectile
import net.minecraft.init.Items
import net.minecraft.item.ItemFishingRod
import net.minecraft.item.ItemStack

/**
 * Ce qui repousse l'adversaire de loin : la canne ou, avec le kit Troll du Blitz, qui n'en a pas, des boules de neige.
 *
 * Une boule part aussitôt et continue seule : le bot reprend son épée sans attendre qu'elle arrive, et n'a rien à ramener.
 */
enum class Thrower(val projectile: Projectile) {
    ROD(Projectile.FISHING_HOOK) {
        override fun isIt(stack: ItemStack): Boolean = stack.item is ItemFishingRod
    },
    BALL(Projectile.SNOWBALL) {
        override fun isIt(stack: ItemStack): Boolean = stack.item === Items.snowball || stack.item === Items.egg
    };

    abstract fun isIt(stack: ItemStack): Boolean

    fun slot(): Int = Inventory.find(matches = ::isIt)

    /** Lui-même s'il est dans la barre, sinon null. */
    fun ifHeld(): Thrower? = takeIf { slot() >= 0 }

    /** Le bot l'a pris en main, et rien d'autre depuis. */
    fun isChosen(): Boolean = slot().let { it >= 0 && Inventory.hasChosen(it) }

    /** Ce qu'il en reste dans la barre. */
    fun count(): Int = Inventory.count(Inventory.HOTBAR, ::isIt)
}
