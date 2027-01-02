package simulateur

import best.spaghetcodes.kira.bot.BlitzKit
import best.spaghetcodes.kira.bot.player.Weapon
import net.minecraft.enchantment.Enchantment
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemAppleGold
import net.minecraft.item.ItemArmor
import net.minecraft.item.ItemPotion
import net.minecraft.item.ItemStack
import net.minecraft.potion.PotionEffect
import net.minecraft.util.BlockPos
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Les kits du Blitz simulés : ceux dont les potions, le feu ou l'arc changent la façon de jouer. Ni monstres ni planches.
 * « -Dkit=… » choisit celui de Kira, « -Drivalkit=… » celui de l'adversaire.
 * « -Dbare=true » ne laisse à Kira que ses armes : de quoi savoir si ses autres objets lui rapportent quelque chose.
 */
object BlitzStock {
    private val kira = System.getProperty("kit") ?: "MILKMAN"
    private val rival = System.getProperty("rivalkit") ?: "KNIGHT"

    private val isBare = System.getProperty("bare") == "true"

    /** [armor] : points d'armure. [shield] : part des dégâts que les enchantements laissent passer. */
    private class Stock(val armor: Int, val shield: Double, vararg val items: ItemStack)

    private fun stock(name: String): Stock = when (name) {
        "KNIGHT" -> Stock(11, 0.84, ItemStack(Items.iron_sword))
        "MILKMAN" -> Stock(9, 0.84, ItemStack(Items.stone_sword), ItemStack(Items.iron_axe), splash(4, 16398, 6 to (0 to 1)).setStackDisplayName("Potion de lait"), ItemStack(Items.milk_bucket))
        "PALADIN" -> Stock(13, 0.9, ItemStack(Items.iron_sword), splash(3, 16453, 6 to (0 to 1)))
        "GUARDIAN" -> Stock(12, 1.0, ItemStack(Items.stone_sword), drink(2, 8197, 6 to (1 to 1)), drink(1, 8195, 21 to (0 to 24000)))
        "ROGUE" -> Stock(8, 0.96, ItemStack(Items.iron_sword), ItemStack(Items.bow), splash(3, 16392, 18 to (2 to 200)), splash(3, 24587, 14 to (1 to 300), 1 to (0 to 300)), ItemStack(Items.arrow, 4))
        "REAPER" -> Stock(11, 0.84, ItemStack(Items.stone_sword), ItemStack(Items.diamond_hoe).enchanted(Enchantment.sharpness, 4), splash(3, 16396, 20 to (2 to 80)))
        "WARLOCK" -> Stock(13, 1.0, ItemStack(Items.stone_sword), splash(3, 16393, 5 to (0 to 140), 2 to (0 to 140)))
        "TOXICOLOGIST" -> Stock(12, 1.0, ItemStack(Items.stone_sword), splash(4, 16484, 19 to (1 to 100)), drink(2, 1, 10 to (1 to 160)))
        "SHADOW_KNIGHT" -> Stock(9, 0.8, ItemStack(Items.iron_sword), splash(3, 24588, 15 to (0 to 140)))
        "SHARK" -> Stock(9, 0.76, ItemStack(Items.stone_sword), ItemStack(Items.ghast_tear).enchanted(Enchantment.sharpness, 5), splash(3, 16394, 17 to (19 to 120)), drink(1, 8193, 23 to (0 to 24000)))
        "SCOUT" -> Stock(7, 1.0, ItemStack(Items.stone_sword), splash(2, 16386, 1 to (1 to 400)), splash(2, 16394, 2 to (1 to 160)), splash(2, 16398, 14 to (1 to 200)), splash(2, 16385, 10 to (1 to 200)))
        "RED_DRAGON" -> Stock(13, 0.96, ItemStack(Items.stone_sword), splash(3, 16387, 12 to (1 to 340)), ItemStack(Items.flint_and_steel))
        "ASTRONAUT" -> Stock(11, 1.0, ItemStack(Items.stone_sword), splash(4, 16389, 11 to (0 to 320)))
        "BAKER" -> Stock(8, 0.96, ItemStack(Items.iron_sword), splash(3, 16385, 11 to (0 to 200)), ItemStack(Items.golden_apple))
        "GOLEM" -> Stock(6, 0.92, ItemStack(Items.stone_sword), ItemStack(Items.iron_axe).enchanted(Enchantment.sharpness, 1), drink(2, 8193, 22 to (0 to 140)), ItemStack(Items.golden_apple))
        "HUNTER" -> Stock(9, 1.0, ItemStack(Items.stone_sword), ItemStack(Items.bow), splash(2, 16386, 1 to (1 to 200)), ItemStack(Items.arrow, 20))
        "WARRIOR" -> Stock(8, 0.96, ItemStack(Items.stone_sword).enchanted(Enchantment.sharpness, 1), splash(3, 16386, 1 to (0 to 200), 10 to (0 to 200)))
        "TROLL" -> Stock(7, 0.84, ItemStack(Items.stone_sword), ItemStack(Items.stick).enchanted(Enchantment.sharpness, 5), splash(2, 16398, 14 to (1 to 400)), splash(1, 16396, 9 to (0 to 200)), ItemStack(Items.snowball, 64), ItemStack(Items.fire_charge, 3))
        "SLIMEY_SLIME" -> Stock(8, 1.0, ItemStack(Items.stone_sword), ItemStack(Items.diamond_axe), splash(4, 16394, 2 to (1 to 160)))
        "PIGMAN" -> Stock(8, 0.92, ItemStack(Items.golden_sword).enchanted(Enchantment.sharpness, 2), splash(2, 16396, 7 to (0 to 1)))
        "CREEPERTAMER" -> Stock(10, 0.96, ItemStack(Items.stone_sword), ItemStack(Blocks.tnt, 10))
        "HYPE_TRAIN" -> Stock(8, 0.9, ItemStack(Items.iron_sword), ItemStack(Blocks.tnt, 3))
        "RANGER" -> Stock(15, 1.0, ItemStack(Items.stone_sword), ItemStack(Items.bow), ItemStack(Items.arrow, 24))
        else -> error("Kit inconnu du simulateur : $name")
    }

    private fun of(player: String) = stock(if (player == "Kira") kira else rival)

    /** L'armure du kit, à quoi le bot le reconnaît. */
    fun worn(player: String): List<ItemStack> = BlitzKit.valueOf(if (player == "Kira") kira else rival).signature
        .filter { key -> listOf("helmet", "chestplate", "leggings", "boots", "skull").any(key::startsWith) }.map { ItemStack(ItemArmor().named(it)) }

    fun armor(player: String): Double = of(player).let { (1 - it.armor * 0.04) * it.shield }

    fun items(player: String): Array<ItemStack?> = arrayOfNulls<ItemStack>(36).also { slots ->
        if (player == "Kira") {
            val items = of(player).items.filterNot { isBare && !Weapon.isWeapon(it) && it.item !== Items.bow && it.item !== Items.arrow }
            items.forEachIndexed { slot, stack -> slots[slot] = stack }
            slots[7] = slots[7] ?: ItemStack(Blocks.planks, 64)
            if (System.getProperty("rod") == "true") slots[8] = ItemStack(Items.fishing_rod)
            return@also
        }
        // L'adversaire simulé ne se sert que de son arme et de son arc
        slots[Kit.SWORD] = of(player).items.maxByOrNull(Weapon::strength)
        if (of(player).items.any { it.item === Items.bow }) { slots[Kit.BOW] = ItemStack(Items.bow); slots[Kit.ARROWS] = ItemStack(Items.arrow, 12) }
    }

    /** Les deux potions du mode OP, avec leurs durées lues dans les duels enregistrés. */
    fun speed() = splash(1, 16386, 1 to (1 to 1200))
    fun regeneration() = splash(1, 16385, 10 to (0 to 600))

    private fun splash(count: Int, color: Int, vararg effects: Pair<Int, Pair<Int, Int>>) = ItemStack(Items.potionitem, count, color).also { it.effects = effects.map { (id, e) -> PotionEffect(id, e.second, e.first) } }
    private fun drink(count: Int, color: Int, vararg effects: Pair<Int, Pair<Int, Int>>) = splash(count, color, *effects)
    private fun ItemStack.enchanted(enchantment: Enchantment, level: Int) = apply { enchantments[enchantment.effectId] = level }
}

/** Ce que les potions, le feu et l'armure changent à un joueur, côté serveur. Sert aussi au mode OP, pour ses potions et ses feux. */
class BlitzBody(private val self: ServerPlayer, private val armor: Double) {
    private val effects = LinkedHashMap<Int, PotionEffect>()
    private var maxHealth = 20.0
    private var food = 20.0
    private var burning = 0
    private var inFire = 0
    private var wasOnFire = false
    private var ticks = 0

    private fun level(id: Int) = (effects[id]?.amplifier ?: -1) + 1

    /** Part des dégâts d'un coup qui passe l'armure et la résistance. */
    fun share() = armor * (1 - 0.2 * level(11))

    /** Dégâts de l'arme en main, avant l'armure. Règles de la 1.8 : la force ajoute 130 % par niveau. */
    fun strength(): Double {
        val base = self.held?.let(Weapon::strength) ?: 1.0
        return ((base - 0.5 * level(18)) * (1 + 1.3 * level(5))).coerceAtLeast(0.0)
    }

    /** Les gestes de l'adversaire : « -Drivaltrick=strength » le dope au contact, « poison » empoisonne Kira. */
    private fun trick(server: Server) {
        if (self.name == "Kira" || TRICK == null || ticks < nextTrick || hypot(self.x - self.other.x, self.z - self.other.z) > 6) return
        nextTrick = ticks + 240
        if (tricksLeft-- <= 0) return
        when (TRICK) {
            "strength" -> give(server, 5, 0, 140, 1.0)
            "speed" -> give(server, 1, 1, 300, 1.0)
            "resistance" -> give(server, 11, 0, 320, 1.0)
            "poison" -> self.other.blitz!!.give(server, 19, 1, 120, 0.8)
            "slowness" -> self.other.blitz!!.give(server, 2, 1, 160, 0.8)
            else -> error("Ruse inconnue : $TRICK")
        }
    }
    private var nextTrick = 0
    private var tricksLeft = 3

    /** En OP, l'adversaire prend ses potions sans qu'on le voie les jeter : les premières en arrivant, les autres quand elles s'usent. */
    private val drinks = if (!Kit.isOp || self.name == "Kira") emptyList() else listOf(
        Triple(40 + Chance.nextInt(40), 1, 1200), Triple(50 + Chance.nextInt(90), 10, 600),
        Triple(600 + Chance.nextInt(800), 1, 1200), Triple(440 + Chance.nextInt(600), 10, 600)
    )

    fun tick(server: Server) {
        ticks++
        trick(server)
        if (self.health <= 0) return
        for ((at, id, length) in drinks) if (ticks == at) give(server, id, if (id == 1) 1 else 0, length, 1.0)
        fun every(period: Int, left: Int, action: () -> Unit) { if (left % period.coerceAtLeast(1) == 0) action() }
        for ((id, effect) in effects.toMap()) {
            val amp = effect.amplifier
            when (id) {
                10 -> every(50 shr amp, effect.duration) { heal(server, 1.0) }
                19 -> every(25 shr amp, effect.duration) { if (self.health > 1) wound(server, 1.0) }
                20 -> every(40 shr amp, effect.duration) { wound(server, 1.0) }
                17 -> food = (food - 0.025 * (amp + 1) / 4).coerceAtLeast(0.0)
                23 -> food = minOf(20.0, food + amp + 1)
            }
            effect.tick()
            if (effect.duration <= 0) { effects -= id; lose(id); show(server) }
        }
        if (Kit.isBlitz && food >= 18 && ticks % 80 == 0 && self.health < maxHealth) heal(server, 1.0)
        fire(server)
        if (17 in effects && ticks % 5 == 0) show(server)
    }

    private fun fire(server: Server) {
        val x = Math.floor(self.x).toInt(); val y = Math.floor(self.y + 0.01).toInt(); val z = Math.floor(self.z).toInt()
        val burns = (-1..1).any { dx -> (-1..1).any { dz -> server.world.blockAt(x + dx, y, z + dz) === Blocks.fire && !server.isSeen(self, BlockPos(x + dx, y, z + dz)) && self.box.expand(-0.001, 0.0, -0.001).intersectsWith(net.minecraft.util.AxisAlignedBB(x + dx + 0.0, y + 0.0, z + dz + 0.0, x + dx + 1.0, y + 1.0, z + dz + 1.0)) } }
        val isSafe = 12 in effects
        if (Kit.isOp) return burn(server, burns)
        if (burns) {
            if (++inFire >= 10) burning = maxOf(burning, 160)
            if (!isSafe && inFire % 10 == 1) { wound(server, 1.0); self.other.tally.fireDamage++ }
        } else inFire = 0
        val isOnFire = burning > 0
        if (isOnFire != wasOnFire) { wasOnFire = isOnFire; server.tellBoth { burns(this@BlitzBody.self, isOnFire) } }
        if (burning > 0 && burning-- % 20 == 0 && !isSafe) { wound(server, 1.0); self.other.tally.fireDamage++ }
    }

    /**
     * Le briquet de l'OP : dans les vrais duels, traverser la flamme suffit pour brûler huit secondes, soit près de cinq points de
     * vie. Le feu protège un peu des coups, comme la lave.
     */
    private fun burn(server: Server, isInFire: Boolean) {
        if (burning > 0 && burning-- % 20 == 0) server.hurt(self, null, 1.0, Harm.FIRE)
        if (isInFire) {
            server.hurt(self, null, 1.0, Harm.LAVA)
            if (++inFire >= IGNITION_TICKS) burning = BURNING_TICKS
        } else inFire = 0
        if (burning > 0) self.tally.ticksOnFire++
        if (burning > 0 == wasOnFire) return
        wasOnFire = burning > 0
        server.tellBoth { burns(self, wasOnFire) }
    }

    fun heal(server: Server, points: Double) {
        self.health = minOf(maxHealth, self.health + points)
        server.showLife(self)
    }

    private fun wound(server: Server, amount: Double) {
        val points = if (Kit.isOp) amount * Kit.shield() else amount
        val absorbed = minOf(self.absorption, points)
        self.absorption -= absorbed
        self.health = maxOf(0.0, self.health - (points - absorbed))
        server.showLife(self)
    }

    private fun lose(id: Int) {
        if (id == 22) self.absorption = 0.0
        if (id == 21) { maxHealth = 20.0; self.health = minOf(self.health, maxHealth) }
    }

    fun clear(server: Server) {
        effects.keys.toList().forEach { effects -= it; lose(it) }
        show(server)
    }

    /** [share] : part de la potion reçue, 1 pour une potion bue. */
    fun give(server: Server, id: Int, amp: Int, ticks: Int, share: Double) {
        when (id) {
            6 -> { val before = self.health; heal(server, Math.floor(share * (4 shl amp) + 0.5)); self.tally.flaskHealing += self.health - before }
            7 -> wound(server, Math.floor(share * (6 shl amp) + 0.5))
            else -> {
                val length = (share * ticks + 0.5).toInt()
                if (length <= 20) return
                val known = effects[id]
                // Une potion sur un joueur qui en avait encore l'effet est gâchée, pour lui ou pour celui qui l'a jetée
                if (known != null && known.duration > 20) if (id in HARMFUL) self.other.tally.wasted++ else if (id in HELPFUL) self.tally.wasted++
                if (known == null || amp > known.amplifier || amp == known.amplifier && length > known.duration) effects[id] = PotionEffect(id, length, amp)
                if (id == 22) { self.absorption = 4.0 * (amp + 1); server.showLife(self) }
                if (id == 21) maxHealth = 20.0 + 4 * (amp + 1)
            }
        }
        show(server)
    }

    fun splashed(server: Server, stack: ItemStack, share: Double) {
        if (isMilk(stack)) return clear(server)
        (stack.item as ItemPotion).getEffects(stack).forEach { give(server, it.potionID, it.amplifier, it.duration, share) }
    }

    /** Boire ou manger est fini. */
    fun consumed(server: Server, stack: ItemStack) {
        self.tally.drunk++
        self.using = null
        val slot = self.slot
        when (stack.item) {
            is ItemPotion -> splashed(server, stack, 1.0)
            Items.milk_bucket -> clear(server)
            is ItemAppleGold -> { self.tally.apples++; give(server, 10, if (Kit.isOp) 2 else 1, 100, 1.0); give(server, 22, 0, 2400, 1.0) }
            else -> { food = minOf(20.0, food + 8); show(server) }
        }
        server.spend(self)
        val left = self.items[slot]?.copy()
        server.tell(self) { itemUsed(slot, left) }
    }

    private fun isMilk(stack: ItemStack) = "lait" in stack.displayName

    private fun show(server: Server) {
        val copies = effects.values.map { PotionEffect(it.potionID, it.duration, it.amplifier) }
        val color = swirls()
        val most = maxHealth.toFloat()
        val hunger = food.toInt()
        server.tellBoth { effects(this@BlitzBody.self, copies.map { PotionEffect(it.potionID, it.duration, it.amplifier) }, color, most, hunger) }
    }

    private fun swirls(): Int {
        if (effects.isEmpty()) return 0
        val total = effects.values.sumOf { it.amplifier + 1 }
        fun channel(shift: Int): Int {
            var sum = 0f
            for (e in effects.values) repeat(e.amplifier + 1) { sum += ((COLORS[e.potionID] ?: 0) shr shift and 255) / 255f }
            return (sum / total * 255f).toInt()
        }
        return (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    private companion object {
        val TRICK: String? = System.getProperty("rivaltrick")

        /** Ticks passés dans une flamme avant de brûler : d'un à quatre d'après les vrais duels d'OP. « -Dignition=10 » pour la règle du jeu. */
        val IGNITION_TICKS = System.getProperty("ignition")?.toInt() ?: 2
        const val BURNING_TICKS = 160
        val HARMFUL = setOf(2, 9, 15, 17, 18, 19, 20)
        val HELPFUL = setOf(1, 5, 11)
        val COLORS = mapOf(
            1 to 0x7CAFC6, 2 to 0x5A6C81, 5 to 0x932423, 9 to 0x551D4A, 10 to 0xCD5CAB, 11 to 0x99453A, 12 to 0xE49A3A, 14 to 0x7F8392, 15 to 0x1F1F23,
            17 to 0x587653, 18 to 0x484D48, 19 to 0x4E9331, 20 to 0x352A27, 21 to 0xF87D23, 22 to 0x2552A5, 23 to 0xF82423
        )
    }
}

/** Ce qui se lance à la main et disparaît au premier contact. */
abstract class Thrown(owner: ServerPlayer, speed: Double, raised: Double, private val gravity: Double) : Flying(owner, speed, raised) {
    fun tick(server: Server) {
        ticks++
        val from = net.minecraft.util.Vec3(x, y, z)
        val to = net.minecraft.util.Vec3(x + mx, y + my, z + mz)
        val onSelf = ticks >= 5 && owner.box.expand(0.3, 0.3, 0.3).calculateIntercept(from, to) != null
        when (val hit = if (onSelf) owner else meets(server.world, owner.other)) {
            null -> {}
            is ServerPlayer -> { isGone = true; lands(server, hit) }
            is net.minecraft.util.MovingObjectPosition -> { x = hit.hitVec.xCoord; y = hit.hitVec.yCoord; z = hit.hitVec.zCoord; isGone = true; lands(server, null); return }
        }
        x += mx; y += my; z += mz
        mx *= 0.99; mz *= 0.99; my = my * 0.99 - gravity
        if (ticks > 200) isGone = true
    }

    protected abstract fun lands(server: Server, on: ServerPlayer?)
}

class Flask(owner: ServerPlayer, private val stack: ItemStack) : Thrown(owner, 0.5, 20.0, 0.05) {
    override fun lands(server: Server, on: ServerPlayer?) {
        for (p in server.players) {
            val distance = sqrt((p.x - x) * (p.x - x) + (p.y - y) * (p.y - y) + (p.z - z) * (p.z - z))
            if (distance >= 4) continue
            val share = if (p === on) 1.0 else 1 - distance / 4
            if (p === owner) owner.tally.onMe += share else owner.tally.onHim += share
            p.blitz!!.splashed(server, stack, share)
        }
    }
}

class Ball(owner: ServerPlayer) : Thrown(owner, 1.5, 0.0, 0.03) {
    override fun lands(server: Server, on: ServerPlayer?) {
        if (on != null && on !== owner) server.hurt(on, owner, 0.0, Harm.HOOK)
    }
}

/** La TNT posée s'allume toute seule, comme dans les Blitz de Hypixel, et explose quatre secondes après. */
class Blast(private val owner: ServerPlayer, private val x: Double, private val y: Double, private val z: Double) {
    private var left = System.getProperty("fuse")?.toInt() ?: 80

    fun tick(server: Server) {
        if (--left > 0) return
        server.blasts -= this
        server.tellBoth { exploded(this@Blast) }
        for (p in server.players) {
            val distance = sqrt((p.x - x) * (p.x - x) + (p.y - y) * (p.y - y) + (p.z - z) * (p.z - z)) / 8
            if (distance > 1) continue
            val force = 1 - distance
            val damage = ((force * force + force) / 2 * 64 + 1) * if (p === owner && p.name == "Kira" && System.getProperty("kit") == "CREEPERTAMER") 0.35 else 1.0
            server.hurt(p, if (p === owner) p.other else owner, damage, Harm.ARROW)
        }
    }
}
