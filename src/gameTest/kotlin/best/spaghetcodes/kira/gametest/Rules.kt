package best.spaghetcodes.kira.gametest

import net.minecraft.enchantment.Enchantment
import net.minecraft.entity.player.EntityPlayerMP
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.util.BlockPos
import net.minecraft.util.Vec3
import net.minecraft.world.WorldServer
import kotlin.math.abs

/**
 * Un duel d'Hypixel : son équipement, son terrain et sa façon de gagner.
 *
 * @property startDistance blocs entre les deux joueurs au début
 * @property isHarmless les coups repoussent mais n'enlèvent pas de vie
 * @property hitsToWin nombre de coups qui donne la victoire, 0 si elle se joue autrement
 * @property hurtTicks durée pendant laquelle un joueur touché ne peut pas l'être à nouveau
 */
enum class Rules(
    val title: String,
    val queue: String,
    private val hotbar: List<ItemStack>,
    private val armor: List<Item> = emptyList(),
    private val armorProtection: Int = 0,
    val startDistance: Double = 40.0,
    val isHarmless: Boolean = false,
    val hitsToWin: Int = 0,
    val hurtTicks: Int = 20
) {
    CLASSIC(
        "Classic Duel", "duels_classic_duel",
        listOf(stack(Items.iron_sword), stack(Items.fishing_rod), stack(Items.bow), stack(Items.arrow, 5)),
        IRON_ARMOR
    ),
    OP(
        "OP Duel", "duels_op_duel",
        listOf(
            stack(Items.diamond_sword).with(Enchantment.sharpness, 2), stack(Items.fishing_rod), stack(Items.bow),
            stack(Items.golden_apple, 6), potion(16385), potion(16385), potion(16386), potion(16386),
            stack(Items.flint_and_steel), stack(Items.arrow, 20)
        ),
        DIAMOND_ARMOR, armorProtection = 2
    ),
    COMBO(
        "Combo Duel", "duels_combo_duel",
        listOf(
            stack(Items.diamond_sword).with(Enchantment.sharpness, 2), potion(8233), potion(8233),
            ItemStack(Items.golden_apple, 32, ENCHANTED), stack(Items.ender_pearl, 5)
        ),
        DIAMOND_ARMOR, armorProtection = 4, hurtTicks = 4
    ),
    SUMO("Sumo Duel", "duels_sumo_duel", emptyList(), startDistance = 8.0, isHarmless = true),
    BOXING(
        "Boxing Duel", "duels_boxing_duel", listOf(stack(Items.diamond_sword)),
        startDistance = 20.0, isHarmless = true, hitsToWin = 40
    ),
    BOW(
        "Bow Duel", "duels_bow_duel",
        listOf(stack(Items.bow).with(Enchantment.infinity, 1), stack(Items.ender_pearl), stack(Items.arrow)), LEATHER_ARMOR
    ),
    BLITZ(
        "Blitz Duel", "duels_blitz_duel",
        listOf(stack(Items.iron_sword), stack(Items.bow), potion(16389), potion(8194), stack(Items.arrow, 16)), IRON_ARMOR
    );

    fun equip(player: EntityPlayerMP) {
        player.inventory.clear()
        hotbar.forEachIndexed { slot, item -> player.inventory.setInventorySlotContents(slot, item.copy()) }
        armor.forEachIndexed { slot, item ->
            val piece = stack(item)
            player.inventory.armorInventory[3 - slot] = if (armorProtection > 0) piece.with(Enchantment.protection, armorProtection) else piece
        }
        player.inventory.currentItem = 0
        player.maxHurtResistantTime = hurtTicks
        player.clearActivePotions()
        player.extinguish()
        player.health = player.maxHealth
        player.foodStats.addStats(20, 1f)
    }

    /** Milieu du terrain. Celui de Sumo est à l'origine du monde, comme sur Hypixel. */
    val center: BlockPos
        get() = if (this == SUMO) BlockPos(0, 60, 0) else BlockPos(200 * (ordinal + 1), 4, 0)

    /** Là où commence le joueur. L'adversaire est en face, à [startDistance] blocs. */
    val start: Vec3
        get() = Vec3(center.x + 0.5, center.y.toDouble(), center.z + 0.5 - startDistance / 2)

    /** Le bout du terrain le plus loin de [player]. */
    fun farEnd(player: EntityPlayerMP): Vec3 =
        Vec3(center.x + 0.5, center.y.toDouble(), center.z + 0.5 + if (player.posZ > center.z) -FAR_END else FAR_END)

    /** Le bord de la marche de [setStep], du côté où commence le joueur. */
    val stepEdge: Int
        get() = center.z - STEP_HALF_LENGTH

    /** Relève le milieu du terrain d'un bloc, ou le remet à plat. */
    fun setStep(world: WorldServer, isRaised: Boolean) =
        fill(world, isRaised, 1 - HALF_WIDTH until HALF_WIDTH, 0..0, -STEP_HALF_LENGTH..STEP_HALF_LENGTH)

    /** Dresse au milieu du terrain un mur à contourner, ou l'enlève. */
    fun setWall(world: WorldServer, isRaised: Boolean) = fill(world, isRaised, -WALL_HALF_WIDTH..WALL_HALF_WIDTH, 0..2, 0..0)

    private fun fill(world: WorldServer, isRaised: Boolean, xs: IntRange, ys: IntRange, zs: IntRange) {
        val block = if (isRaised) Blocks.stonebrick.defaultState else Blocks.air.defaultState
        for (x in xs) for (y in ys) for (z in zs) world.setBlockState(center.add(x, y, z), block, NO_UPDATE)
    }

    fun build(world: WorldServer) {
        val stone = Blocks.stonebrick.defaultState
        if (this == SUMO) {
            for (x in -8..8) for (z in -8..8) for (y in 56..59) {
                if (x * x + z * z <= SUMO_RADIUS * SUMO_RADIUS) world.setBlockState(BlockPos(x, y, z), stone, NO_UPDATE)
            }
            return
        }
        for (x in -HALF_WIDTH..HALF_WIDTH) for (z in -HALF_LENGTH..HALF_LENGTH) {
            if (abs(x) == HALF_WIDTH || abs(z) == HALF_LENGTH) for (y in 0..4) world.setBlockState(center.add(x, y, z), stone, NO_UPDATE)
        }
    }

    companion object {
        private const val HALF_WIDTH = 18
        private const val HALF_LENGTH = 30
        private const val SUMO_RADIUS = 8.2
        private const val FAR_END = 26
        private const val STEP_HALF_LENGTH = 12
        private const val WALL_HALF_WIDTH = 9

        /** Prévient les joueurs, mais pas les blocs voisins. */
        private const val NO_UPDATE = 2
    }
}

private val IRON_ARMOR = listOf(Items.iron_helmet, Items.iron_chestplate, Items.iron_leggings, Items.iron_boots)
private val DIAMOND_ARMOR = listOf(Items.diamond_helmet, Items.diamond_chestplate, Items.diamond_leggings, Items.diamond_boots)
private val LEATHER_ARMOR = listOf(Items.leather_helmet, Items.leather_chestplate, Items.leather_leggings, Items.leather_boots)

/** Une pomme en or enchantée est une pomme en or avec cette valeur de dégâts. */
private const val ENCHANTED = 1

private fun stack(item: Item, count: Int = 1) = ItemStack(item, count)

private fun potion(kind: Int) = ItemStack(Items.potionitem, 1, kind)

private fun ItemStack.with(enchantment: Enchantment, level: Int) = apply { addEnchantment(enchantment, level) }
