package best.spaghetcodes.kira.gametest

import net.minecraft.enchantment.Enchantment
import net.minecraft.entity.player.EntityPlayerMP
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.inventory.InventoryBasic
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.nbt.NBTTagList
import net.minecraft.nbt.NBTTagString
import net.minecraft.potion.Potion

/** Cinq des kits du Blitz, avec leurs vrais objets. [title] : leur nom dans le menu du serveur. */
enum class FakeKit(val title: String, private val hotbar: List<ItemStack>, private val armor: List<Item>) {
    ARMORER(
        "Armurier",
        listOf(
            ItemStack(Items.stone_sword), ItemStack(Items.stone_axe), ItemStack(Item.getItemFromBlock(Blocks.planks), 64), ItemStack(Items.cookie, 10),
            ItemStack(Items.cooked_beef, 5)
        ),
        listOf(Items.leather_helmet, Items.leather_chestplate, Items.leather_leggings, Items.leather_boots)
    ),
    ROGUE(
        "Rogue",
        listOf(
            ItemStack(Items.iron_sword).apply { addEnchantment(Enchantment.knockback, 1) },
            ItemStack(Items.wooden_sword).apply { addEnchantment(Enchantment.knockback, 5) },
            ItemStack(Items.bow).apply { addEnchantment(Enchantment.power, 3) }, ItemStack(Item.getItemFromBlock(Blocks.planks), 64),
            ItemStack(Items.potionitem, 3, SPLASH_WEAKNESS), ItemStack(Items.potionitem, 3, SPLASH_INVISIBILITY),
            ItemStack(Items.stone_axe), ItemStack(Items.cooked_beef, 5), ItemStack(Items.arrow, 5)
        ),
        listOf(Items.leather_helmet, Items.leather_chestplate, Items.leather_leggings, Items.iron_boots)
    ),
    MILKMAN(
        "Laitier",
        listOf(
            ItemStack(Items.iron_axe).apply { addEnchantment(Enchantment.sharpness, 1) }, splashOfMilk(4),
            ItemStack(Items.milk_bucket), ItemStack(Items.stone_sword), ItemStack(Item.getItemFromBlock(Blocks.planks), 64), ItemStack(Items.cooked_beef, 5)
        ),
        listOf(Items.leather_helmet, Items.leather_chestplate, Items.leather_leggings, Items.iron_boots)
    ),
    PALADIN(
        "Paladin",
        listOf(
            ItemStack(Items.iron_sword), ItemStack(Items.potionitem, 3, SPLASH_HEALING), ItemStack(Items.stone_axe),
            ItemStack(Item.getItemFromBlock(Blocks.planks), 64), ItemStack(Items.cooked_beef, 5)
        ),
        listOf(Items.iron_helmet, Items.iron_chestplate)
    ),
    FISHERMAN(
        "Pêcheur",
        listOf(
            ItemStack(Items.stone_sword), ItemStack(Items.fishing_rod).apply { addEnchantment(Enchantment.sharpness, 5) },
            ItemStack(Item.getItemFromBlock(Blocks.planks), 64), ItemStack(Items.stone_axe), ItemStack(Items.cooked_beef, 5), ItemStack(Items.cooked_fish, 8)
        ),
        listOf(Items.chainmail_helmet, Items.chainmail_chestplate, Items.chainmail_leggings, Items.diamond_boots)
    );

    fun equip(player: EntityPlayerMP) {
        player.inventory.clear()
        hotbar.forEachIndexed { slot, item -> player.inventory.setInventorySlotContents(slot, item.copy()) }
        armor.forEachIndexed { slot, item -> player.inventory.armorInventory[3 - slot] = ItemStack(item) }
        player.inventory.currentItem = 0
    }
}

/** Comme sur le serveur : une potion à jeter dont l'effet de soin n'est qu'une façade. Elle enlève en fait tous les effets. */
private fun splashOfMilk(count: Int) = ItemStack(Items.potionitem, count, SPLASH_MILK).setStackDisplayName("§fPotion jetable de lait").apply {
    val effect = NBTTagCompound()
    effect.setByte("Id", Potion.heal.id.toByte())
    effect.setByte("Amplifier", 0)
    effect.setInteger("Duration", 1)
    tagCompound.setTag("CustomPotionEffects", NBTTagList().apply { appendTag(effect) })
}

/**
 * Le menu des kits du serveur, recopié d'une vidéo : un coffre de deux pages, aux mêmes noms et aux mêmes places, qui
 * s'ouvre d'un clic droit avec l'étoile de la barre.
 *
 * Un kit est choisi quand le joueur prend son icône, et il le reste aux parties suivantes.
 */
class KitMenu(private val player: EntityPlayerMP) {

    /** Le kit pris pendant cette partie. */
    @Volatile var chosen: String? = null
        private set
    @Volatile var timesOpened = 0
        private set

    /** Ticks où le joueur a bougé alors qu'un menu était ouvert, et où il était ouvert. */
    @Volatile var movedTicks = 0
        private set
    @Volatile var openTicks = 0
        private set
    private var openFor = 0
    private var lastPlace = player.positionVector
    private var page: InventoryBasic? = null
    private var isSecondPage = false

    /** À appeler à chaque tick du serveur. */
    fun tick() {
        watch()
        val page = page ?: return
        val clicked = icons().keys.firstOrNull { page.getStackInSlot(it) == null } ?: return
        this.page = null
        player.inventory.itemStack = null
        val kit = (if (isSecondPage) SECOND_PAGE else FIRST_PAGE)[clicked]
        when {
            clicked == NEXT && !isSecondPage -> open(isSecond = true)
            clicked == PREVIOUS && isSecondPage -> open(isSecond = false)
            else -> {
                if (kit != null) {
                    chosen = kit
                    selected = kit
                }
                player.closeScreen()
            }
        }
    }

    private fun watch() {
        val place = player.positionVector
        openFor = if (player.openContainer === player.inventoryContainer) 0 else openFor + 1
        // Le joueur n'apprend l'ouverture qu'un peu après le serveur
        if (openFor > OPENING_TICKS) {
            openTicks++
            if (place.squareDistanceTo(lastPlace) > 1e-4) movedTicks++
        }
        lastPlace = place
    }

    /** L'ouvre sans que le bot ait rien demandé, comme si le joueur avait cliqué lui-même. */
    fun show() = open(isSecond = false)

    /** Vrai si cet objet ouvre le menu. */
    fun use(held: ItemStack?): Boolean {
        if (held?.item !== Items.nether_star) return false
        timesOpened++
        open(isSecond = false)
        return true
    }

    private fun open(isSecond: Boolean) {
        isSecondPage = isSecond
        val inventory = InventoryBasic(if (isSecond) "(2/2) Choisissez Votre kit" else "Choisissez Votre kit", true, 54)
        icons().forEach { (slot, icon) -> inventory.setInventorySlotContents(slot, icon) }
        page = inventory
        player.displayGUIChest(inventory)
    }

    private fun icons(): Map<Int, ItemStack> {
        val kits = (if (isSecondPage) SECOND_PAGE else FIRST_PAGE).mapValues { (_, title) ->
            icon(Items.iron_sword, if (title == selected) "§a$title §7- §e§lSELECTIONNE" else "§a$title", "§eCliquez pour sélectionner!")
        }
        val others = if (isSecondPage) mapOf(PREVIOUS to icon(Items.arrow, "§eClic gauche pour la page précédente!", "§bClic droit pour la première page!"))
        else mapOf(
            CURRENT to icon(Items.iron_sword, "§eSélectionné actuellement §7- §a$selected"),
            NEXT to icon(Items.arrow, "§eClic gauche pour la prochaine page!", "§bClic droit pour la dernière page!")
        )
        return kits + others + (CLOSE to ItemStack(Blocks.barrier).setStackDisplayName("§cFermer"))
    }

    companion object {
        private const val OPENING_TICKS = 3

        private const val PREVIOUS = 45
        private const val CLOSE = 48
        private const val CURRENT = 49
        private const val NEXT = 53

        /** Un kit dont l'essai n'a pas les objets : le joueur garde alors ceux des règles. */
        private const val FIRST_CHOICE = "Viking"

        /** Celui de la partie suivante aussi. */
        @Volatile private var selected = FIRST_CHOICE

        private val FIRST_PAGE = rows(
            "Dompteur de chevaux, Ranger, Archer, Astronaute, Troll, Maître de la Viande, Reaper",
            "Requin, DragonRouge, Toxicologue, Dompteur d'ânes, Rogue, Démoniste, SlimeySlime",
            "Jockey, Golem, Viking, Spéléologue, Chevalier Fantôme, Boulanger, Chevalier"
        )
        private val SECOND_PAGE = rows(
            "Pigman, Gardien, Phoenix, Paladin, Necromancer, Scout, Chasseur",
            "Guerrier, Train de la Hype, Pêcheur, Laitier, Fleuriste, Plongeur, Arachnologiste",
            "Blaze, Dompteur de Loups, Tim, Snowman, Fermier, Armurier, Dompteur de creepers"
        )

        /** Trois rangées de sept, à partir de la deuxième du coffre. */
        private fun rows(vararg rows: String): Map<Int, String> =
            rows.flatMapIndexed { row, names -> names.split(", ").mapIndexed { column, name -> (row + 1) * 9 + column + 1 to name } }.toMap()

        /** Tous les noms du menu. */
        val titles: List<String> = FIRST_PAGE.values + SECOND_PAGE.values

        /** Les objets du kit choisi, si l'essai les connaît. */
        fun equip(player: EntityPlayerMP) = FakeKit.values().firstOrNull { it.title == selected }?.equip(player)

        fun reset() {
            selected = FIRST_CHOICE
        }

        fun selector(): ItemStack = icon(Items.nether_star, "§e§lSélection du kit §7(Clic droit)", "§7Clic droit pour changer de kit!")

        private fun icon(item: Item, name: String, vararg lore: String): ItemStack = ItemStack(item).setStackDisplayName(name).apply {
            val lines = NBTTagList()
            lore.forEach { lines.appendTag(NBTTagString(it)) }
            tagCompound.getCompoundTag("display").setTag("Lore", lines)
        }
    }
}

private const val SPLASH_WEAKNESS = 16424
private const val SPLASH_INVISIBILITY = 16430
private const val SPLASH_HEALING = 16453

/** Le numéro vu dans les duels enregistrés. */
private const val SPLASH_MILK = 16398
