package best.spaghetcodes.kira.bot.player

import best.spaghetcodes.kira.core.mc
import net.minecraft.item.ItemStack

/** Barre d'objets du joueur (les neuf cases du bas). */
object Inventory {

    private val slots = 0..8
    private val allSlots = 0..35

    /** Case du premier objet qui remplit la condition, ou -1. */
    fun find(matches: (ItemStack) -> Boolean): Int {
        val inventory = mc.thePlayer?.inventory ?: return -1
        return slots.firstOrNull { slot -> inventory.getStackInSlot(slot)?.let(matches) == true } ?: -1
    }

    fun has(item: String): Boolean = find { it.isNamed(item) } >= 0

    fun hasDamage(damage: Int): Boolean = find { it.itemDamage == damage } >= 0

    /** Nombre d'exemplaires de [item] dans tout l'inventaire, et pas seulement dans la barre. */
    fun count(item: String): Int {
        val inventory = mc.thePlayer?.inventory ?: return 0
        return allSlots.sumOf { slot -> inventory.getStackInSlot(slot)?.takeIf { it.isNamed(item) }?.stackSize ?: 0 }
    }

    /** Prend en main l'objet dont le nom contient [item] (« sword », « rod », « bow »…). */
    fun select(item: String): Boolean = selectSlot(find { it.isNamed(item) })

    /** Prend en main l'objet qui a cette valeur de dégâts : c'est ce qui distingue les potions. */
    fun selectByDamage(damage: Int): Boolean = selectSlot(find { it.itemDamage == damage })

    fun selectSlot(slot: Int): Boolean {
        val inventory = mc.thePlayer?.inventory ?: return false
        if (slot !in slots) return false
        inventory.currentItem = slot
        return true
    }

    /** Prend en main une case vide ou, à défaut, des flèches : rien qui se lance ou se consomme au clic droit. */
    fun selectIdleSlot(): Boolean {
        val inventory = mc.thePlayer?.inventory ?: return false
        val empty = slots.firstOrNull { inventory.getStackInSlot(it) == null }
        return selectSlot(empty ?: find { it.isNamed("arrow") })
    }

    fun isHolding(item: String): Boolean = mc.thePlayer?.heldItem?.isNamed(item) == true

    private fun ItemStack.isNamed(name: String): Boolean =
        unlocalizedName.contains(name, ignoreCase = true) || displayName.contains(name, ignoreCase = true)
}
