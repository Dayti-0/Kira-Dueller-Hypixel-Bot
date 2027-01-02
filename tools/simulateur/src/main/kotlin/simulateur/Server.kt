package simulateur

import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemPotion
import net.minecraft.item.ItemStack
import net.minecraft.item.ItemSword
import net.minecraft.util.AxisAlignedBB
import net.minecraft.util.BlockPos
import net.minecraft.util.EnumFacing
import net.minecraft.util.Vec3
import net.minecraft.world.World
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/** Un trajet sur le réseau : tout arrive dans l'ordre, avec un peu de retard. */
class Line(private val delayMs: Double) {
    private val moving = ArrayDeque<Pair<Double, () -> Unit>>()
    private var last = 0.0

    fun send(now: Double, action: () -> Unit) {
        last = maxOf(last, now + delayMs + Chance.nextGaussian() * JITTER_MS)
        moving.addLast(last to action)
    }

    fun deliver(now: Double) {
        while (moving.isNotEmpty() && moving.first().first <= now) moving.removeFirst().second()
    }

    private companion object { const val JITTER_MS = 4.0 }
}

/** Un joueur tel que le serveur le connaît. */
class ServerPlayer(val name: String, x: Double, y: Double, z: Double, delayMs: Double) {
    lateinit var client: Client
    lateinit var other: ServerPlayer
    val up = Line(delayMs)
    val down = Line(delayMs)

    var x = x; var y = y; var z = z
    var yaw = 0f; var pitch = 0f
    var onGround = true
    var fall = 0.0
    var isSprinting = false

    /**
     * La vitesse que le serveur lui suppose, et dont le prochain recul part. Un hameçon ou une flèche la change ; un coup
     * d'épée la change puis la remet, comme le fait le jeu : le coup qui suit un hameçon soulève donc moins.
     */
    var vx = 0.0; var vy = Server.REST_SPEED; var vz = 0.0
    var health = 20.0
    var absorption = 0.0
    var strength = 1.0
    var regeneration = 0
    var protection = 0
    var lastDamage = 0.0
    val items = Kit.items(name)
    val blitz = if (Kit.hasPotions) BlitzBody(this, if (Kit.isBlitz) BlitzStock.armor(name) else 1.0) else null
    var slot = 0
    var using: ItemStack? = null
    var useLeft = 0
    var hook: ServerHook? = null

    /** Ticks pendant lesquels il brûle encore. */
    var fire = 0
    var looksOnFire = false

    /** Un tick de sa vitesse supposée, à chaque déplacement reçu. Quitter le sol en montant passe pour un saut. */
    fun drifts(isLeaving: Boolean) {
        val fade = if (onGround) 0.546 else 0.91
        val isStanding = onGround && vy <= 0
        vy = ((if (isStanding) 0.0 else vy) - 0.08) * 0.98
        vx *= fade; vz *= fade
        if (!isStanding || !isLeaving) return
        vy = 0.42
        if (isSprinting) { vx -= sin(Math.toRadians(yaw.toDouble())) * 0.2; vz += cos(Math.toRadians(yaw.toDouble())) * 0.2 }
    }

    val held: ItemStack? get() = items[slot]
    val isBlocking get() = using?.item is ItemSword
    val eyes get() = Vec3(x, y + 1.62, z)
    val look: Vec3
        get() {
            val turn = Math.toRadians(yaw.toDouble())
            val rise = Math.toRadians(pitch.toDouble())
            return Vec3(-sin(turn) * cos(rise), -sin(rise), cos(turn) * cos(rise))
        }
    val box get() = AxisAlignedBB(x - 0.3, y, z - 0.3, x + 0.3, y + 1.8, z + 0.3)

    // Pour les mesures
    val tally = Tally()
}

/** Ce qu'un joueur a fait pendant le duel. */
class Tally {
    var casts = 0
    var hooked = 0
    var swordHits = 0
    var swordDamage = 0.0
    var arrows = 0
    var arrowHits = 0
    var arrowDamage = 0.0
    var heads = 0
    var apples = 0
    var healed = 0.0
    var regenLost = 0
    var borderDamage = 0.0
    var flasks = 0
    var flaskHealing = 0.0
    var onMe = 0.0
    var onHim = 0.0
    var drunk = 0
    var fires = 0
    var fireDamage = 0.0
    var balls = 0
    var falls = 0
    var planks = 0
    var lavas = 0
    var lavasTaken = 0
    var waters = 0

    /** Points de vie perdus par le feu et la lave. */
    var burnt = 0.0
    var ticksOnFire = 0

    /** Fois où il est monté sur sa bête, temps passé dessus, et coups donnés à celle de l'autre. */
    var rides = 0
    var ticksRiding = 0
    var mountHits = 0
}

/** D'où vient un coup : ce qui passe l'armure, et ce que l'épée levée n'arrête pas. */
enum class Harm(val ignoresArmor: Boolean = false, val canBeBlocked: Boolean = true) {
    SWORD, ARROW, HOOK, LAVA, FIRE(ignoresArmor = true, canBeBlocked = false), FALL(ignoresArmor = true, canBeBlocked = false)
}

abstract class Flying(val owner: ServerPlayer, speed: Double, raised: Double = 0.0) {
    var x = owner.x - cos(Math.toRadians(owner.yaw.toDouble())) * 0.16
    var y = owner.y + 1.52
    var z = owner.z - sin(Math.toRadians(owner.yaw.toDouble())) * 0.16
    var mx: Double; var my: Double; var mz: Double
    var isGone = false
    var ticks = 0
    val id = nextId++

    init {
        val yaw = Math.toRadians(owner.yaw.toDouble())
        val pitch = Math.toRadians(owner.pitch.toDouble())
        val rise = Math.toRadians(owner.pitch - raised)
        mx = (-sin(yaw) * cos(pitch) + Chance.nextGaussian() * 0.0075) * speed
        my = (-sin(rise) + Chance.nextGaussian() * 0.0075) * speed
        mz = (cos(yaw) * cos(pitch) + Chance.nextGaussian() * 0.0075) * speed
    }

    /** Ce que ce vol touche pendant ce tick : l'autre joueur, à [reach] blocs près, un bloc, ou rien. */
    protected fun meets(world: World, target: ServerPlayer, reach: Double = 0.3, height: Double = reach): Any? {
        val from = Vec3(x, y, z)
        val to = Vec3(x + mx, y + my, z + mz)
        val wall = world.rayTraceBlocks(from, to)
        val end = wall?.hitVec ?: to
        if (target.health > 0 && target.box.expand(reach, height, reach).let { it.isVecInside(from) || it.calculateIntercept(from, end) != null }) return target
        return wall
    }

    private companion object { var nextId = 100_000 }
}

class ServerHook(owner: ServerPlayer) : Flying(owner, 1.5) {
    var caught: ServerPlayer? = null
    var inGround = false

    /**
     * Le jeu accroche à 0,3 bloc du joueur. Dans les vrais duels, l'hameçon le fait trois fois sur quatre quand sa ligne passe
     * aussi près, et presque jamais un demi-bloc plus loin. En hauteur, il accroche d'un peu plus loin.
     */
    private val reach = if (Chance.nextDouble() < MISSES) -0.25 else LEAST_REACH + Chance.nextDouble() * (MOST_REACH - LEAST_REACH)

    fun tick(server: Server) {
        if (owner.held?.item !== Items.fishing_rod || hypot(owner.x - x, owner.z - z) > 32) return server.removeHook(owner)
        ticks++
        caught?.let { x = it.x; y = it.y + 1.44; z = it.z; return }
        if (inGround) return
        when (val hit = meets(server.world, owner.other, reach, reach + TALLER)) {
            null -> {}
            is ServerPlayer -> if (server.hurt(hit, owner, 0.0, Harm.HOOK)) { caught = hit; owner.tally.hooked++ }
            else -> inGround = true
        }
        if (inGround) return
        x += mx; y += my; z += mz
        mx *= 0.92; mz *= 0.92; my = (my - 0.04) * 0.92
    }

    private companion object {
        const val LEAST_REACH = 0.3
        const val MOST_REACH = 0.4
        const val MISSES = 0.04
        const val TALLER = 0.25
    }
}

class ServerArrow(owner: ServerPlayer, private val force: Double) : Flying(owner, force * 3.0) {
    fun tick(server: Server) {
        ticks++
        when (val hit = meets(server.world, owner.other)) {
            null -> {}
            is ServerPlayer -> {
                isGone = true
                val damage = if (Kit.isBlitz) Server.BLITZ_ARROW * force else {
                    // Tant de points par bloc de vitesse, et un peu plus quand l'arc était bandé à fond
                    val raw = ceil(sqrt(mx * mx + my * my + mz * mz) * Kit.gear.arrow).toInt()
                    (raw + if (force >= 1) Chance.nextInt(raw / 2 + 2) else 0).toDouble()
                }
                if (server.hurt(hit, owner, damage, Harm.ARROW)) owner.tally.arrowHits++
            }
            else -> isGone = true
        }
        if (ticks > 200) isGone = true
        x += mx; y += my; z += mz
        mx *= 0.99; mz *= 0.99; my = my * 0.99 - 0.05
    }
}

/**
 * Le serveur : il reçoit les gestes des deux joueurs, décide qui est touché, et le leur annonce. [world] est son terrain à
 * lui : chaque écran a le sien, qui le suit avec du retard.
 */
class Server(val world: World, val a: ServerPlayer, val b: ServerPlayer) {
    var now = 0.0
    private var ticks = 0
    private val arrows = ArrayList<ServerArrow>()
    private val thrown = ArrayList<Thrown>()
    val blasts = ArrayList<Blast>()
    var donkey: Donkey? = null
    fun isRiding(p: ServerPlayer) = donkey?.rider === p
    private val fluids = Fluids(world)

    /**
     * Ceux dont le coup attend la fin des messages de ce tick. Dans de vrais duels, lever l'épée dans le même tick que le
     * coup lui enlève l'élan de la course 9 fois sur 10, et plus du tout un tick plus tard.
     */
    private val attackers = ArrayList<ServerPlayer>()
    val players = listOf(a, b)
    val isOver get() = hasLost(a) || hasLost(b)

    fun hasLost(p: ServerPlayer): Boolean = p.health <= 0 || Kit.isPlatform && p.y < FLOOR - 2 || Kit.hitsToWin in 1..p.other.tally.swordHits

    fun tell(to: ServerPlayer, news: Client.() -> Unit) = to.down.send(now) { to.client.news() }
    fun tellBoth(news: Client.() -> Unit) = players.forEach { tell(it, news) }

    fun tick(now: Double) {
        this.now = now
        // Les blocs changés par un joueur ne sont annoncés qu'au tick suivant, avec ceux où le liquide a coulé
        fluids.tick()
        fade()
        for (cell in fluids.changed) players.forEach { shows(it, cell) }
        fluids.changed.clear()
        players.forEach { it.up.deliver(now) }
        attackers.forEach(::strikes)
        attackers.clear()
        players.forEach(::live)
        donkey?.let { it.tick(); it.rider?.let { p -> p.tally.ticksRiding++ } }
        players.forEach { it.blitz?.tick(this) }
        blasts.toList().forEach { it.tick(this) }
        thrown.toList().forEach { it.tick(this) }
        thrown.removeAll { it.isGone }
        players.forEach { it.hook?.tick(this) }
        arrows.toList().forEach { it.tick(this) }
        for (arrow in arrows) if (arrow.isGone) tellBoth { arrowGone(arrow.id) }
        arrows.removeAll { it.isGone }
        for (p in players) p.hook?.let { h -> val x = h.x; val y = h.y; val z = h.z; tellBoth { hookMoved(h.id, x, y, z) } }
        if (ticks++ % 2 == 0) for (p in players) {
            val x = p.x; val y = p.y; val z = p.z; val yaw = p.yaw; val pitch = p.pitch; val ground = p.onGround
            tell(p.other) { glide.to(x, y, z, yaw, pitch, ground) }
        }
    }

    /** La vie remonte pour les deux au même instant, toutes les huit secondes : le premier point vient une à quatre secondes après le départ. */
    private val healsAt = if (Kit.isHealing) 16 + Chance.nextInt(64) else 0

    private fun live(p: ServerPlayer) {
        if (p.protection > 0) p.protection--
        if (Kit.isHealing && ticks % HEALING_STEP == healsAt && p.health > 0 && p.health < 20) {
            p.health = minOf(20.0, p.health + 1)
            showLife(p)
        }
        if (p.blitz == null) burn(p)
        // Dehors, le serveur enlève un cœur par seconde, sans toucher à l'absorption
        if (ticks % 20 == 0 && p.health > 0 && world.worldBorder.getClosestDistance(p.x, p.z) < 0) {
            p.health = maxOf(0.0, p.health - BORDER)
            p.tally.borderDamage += BORDER
            showLife(p)
        }
        if (p.regeneration > 0) {
            if (p.regeneration % REGENERATION_STEP == 0 && p.health > 0) {
                val before = p.health
                p.health = minOf(20.0, p.health + 1)
                p.tally.healed += p.health - before
                showLife(p)
            }
            p.regeneration--
        }
        val using = p.using ?: return
        if (p.held !== using) return stopUsing(p)
        if (p.blitz != null && using.maxItemUseDuration == 32) { if (--p.useLeft == 0) p.blitz.consumed(this, using) }
        else if (using.item === Items.golden_apple && --p.useLeft == 0) {
            p.tally.apples++
            finishMeal(p)
        } else if (using.item !== Items.golden_apple) p.useLeft--
    }

    /** Le feu et la lave, dans l'ordre du jeu : l'eau éteint d'abord, puis le feu brûle, puis la lave. */
    private fun burn(p: ServerPlayer) {
        if (Fluids.isInWater(world, p.box)) { p.fire = 0; p.fall = 0.0 }
        if (p.fire > 0 && p.fire-- % 20 == 0) hurt(p, null, 1.0, Harm.FIRE)
        if (Fluids.isInLava(world, p.box)) {
            hurt(p, null, 4.0, Harm.LAVA)
            p.fire = FIRE_TICKS
            p.fall *= 0.5
        }
        val isOnFire = p.fire > 0
        if (isOnFire) p.tally.ticksOnFire++
        if (isOnFire == p.looksOnFire) return
        p.looksOnFire = isOnFire
        tellBoth { burns(p, isOnFire) }
    }

    private fun finishMeal(p: ServerPlayer) {
        p.tally.regenLost += p.regeneration / REGENERATION_STEP
        p.regeneration = REGENERATION_TICKS
        p.absorption = 4.0
        val slot = p.slot
        val stack = p.held!!
        val left = if (stack.stackSize <= 1) null else stack.copy().also { it.stackSize-- }
        p.items[slot] = left
        p.using = null
        tell(p) { itemUsed(slot, left?.copy()) }
        tell(p) { regenerates(REGENERATION_TICKS) }
        tell(p.other) { otherUses(false) }
        showLife(p)
    }

    fun showLife(p: ServerPlayer) {
        val health = p.health
        val absorption = p.absorption
        tellBoth { life(p, health, absorption) }
    }

    private fun stopUsing(p: ServerPlayer) {
        if (p.using == null) return
        p.using = null
        tell(p.other) { otherUses(false) }
    }

    // --- Ce que demandent les joueurs

    fun moved(p: ServerPlayer, x: Double, y: Double, z: Double, yaw: Float, pitch: Float, onGround: Boolean) {
        if (isRiding(p)) { p.yaw = yaw; p.pitch = pitch; return }
        if (!onGround && y <= p.y) p.fall += p.y - y else {
            // Un point de vie par bloc, à partir du quatrième
            val harm = if (onGround && y <= p.y) ceil(p.fall + p.y - y - 3) else 0.0
            p.fall = 0.0
            if (harm > 0) { p.tally.falls++; hurt(p, null, harm, Harm.FALL) }
        }
        p.yaw = yaw; p.pitch = pitch
        p.drifts(isLeaving = !onGround && y > p.y)
        p.x = x; p.y = y; p.z = z; p.onGround = onGround
    }

    fun sprints(p: ServerPlayer, isOn: Boolean) {
        p.isSprinting = isOn
        tell(p.other) { otherSprints(isOn) }
    }

    fun swapsSlots(p: ServerPlayer, from: Int, slot: Int) {
        p.items[slot] = p.items[from].also { p.items[from] = p.items[slot] }
        if (slot == p.slot) holds(p, slot)
    }

    fun holds(p: ServerPlayer, slot: Int) {
        p.slot = slot
        val item = p.held?.copy()
        tell(p.other) { otherHolds(item) }
    }

    fun swung(p: ServerPlayer) = tell(p.other) { him.swingItem() }

    /** Les touches d'un cavalier. */
    fun steers(p: ServerPlayer, strafe: Double, forward: Double, isSneaking: Boolean) {
        val donkey = donkey?.takeIf { it.rider === p } ?: return
        donkey.strafe = strafe
        donkey.forward = forward
        if (isSneaking) donkey.leave()
    }

    fun touches(p: ServerPlayer) { donkey?.touched(p) }
    fun saddles(p: ServerPlayer) { donkey?.saddled(p) }

    fun attacksDonkey(p: ServerPlayer) { donkey?.hurt(p, p.blitz?.strength() ?: FIST) }

    fun attacks(p: ServerPlayer) { attackers += p }

    private fun strikes(p: ServerPlayer) {
        val target = p.other
        if (p.health <= 0 || target.health <= 0) return
        if (sqrt((p.x - target.x) * (p.x - target.x) + (p.y - target.y) * (p.y - target.y) + (p.z - target.z) * (p.z - target.z)) >= 6) return
        val isSharp = p.held?.item === Items.diamond_sword
        val isCritical = p.fall > 0 && !p.onGround
        val damage = p.blitz?.takeIf { Kit.isBlitz }?.let { it.strength() * if (isCritical) BLITZ_CRITICAL else 1.0 } ?: if (!isSharp) FIST else if (isCritical) Kit.gear.critical else Kit.gear.sword
        if (hurt(target, p, damage, Harm.SWORD, p.isSprinting)) {
            if (p.isSprinting) p.isSprinting = false
            p.tally.swordHits++
            tell(target) { otherSprints(false) }
        }
    }

    fun rightClicks(p: ServerPlayer) {
        val stack = p.held ?: return
        when (stack.item) {
            Items.fishing_rod -> {
                if (p.hook != null) return removeHook(p)
                p.tally.casts++
                val hook = ServerHook(p)
                p.hook = hook
                val x = hook.x; val y = hook.y; val z = hook.z
                tellBoth { hookAppears(hook.id, p, x, y, z) }
            }
            Items.bucket, Items.water_bucket, Items.lava_bucket -> usesBucket(p, stack)
            Items.snowball, Items.egg -> { p.tally.balls++; thrown += Ball(p); spend(p) }
            Items.spawn_egg -> if (donkey == null) {
                val turn = Math.toRadians(p.yaw.toDouble())
                donkey = Donkey(this, p, p.x - sin(turn) * 1.6, p.y, p.z + cos(turn) * 1.6).also { it.show() }
                spend(p)
            }
            Items.skull -> { p.tally.heads++; finishMeal(p) }
            else -> if (stack.item is ItemPotion && ItemPotion.isSplash(stack.itemDamage)) {
                p.tally.flasks++
                thrown += Flask(p, stack)
                spend(p)
            } else if (stack.maxItemUseDuration > 0 && p.using == null) {
                if (stack.item === Items.bow && Kit.arrowSlot(p.items) < 0) return
                p.using = stack
                p.useLeft = stack.maxItemUseDuration
                tell(p.other) { otherUses(true) }
            }
        }
    }

    /**
     * Le seau part d'où regardait le joueur au dernier tick reçu. S'il ne fait rien, le serveur ne dit rien, comme dans le
     * jeu : l'écran du joueur peut alors montrer un seau vide qui est encore plein.
     */
    private fun usesBucket(p: ServerPlayer, stack: ItemStack) {
        val pour = Pour.find(world, p.eyes, p.look, stack.item) ?: return
        if (stack.item === Items.lava_bucket) p.tally.lavas++ else if (stack.item === Items.water_bucket) p.tally.waters++
        if (pour.item === Items.lava_bucket) p.tally.lavasTaken++
        fluids.set(pour.cell, pour.block)
        val slot = p.slot
        val left = ItemStack(pour.item)
        p.items[slot] = left
        tell(p) { slotIs(slot, left.copy()) }
        tell(p.other) { otherHolds(left.copy()) }
    }

    /** Un clic sur un bloc : avant toute chose, le serveur répète au joueur ce qu'il y a là, et devant la face cliquée. */
    fun clicksBlock(p: ServerPlayer, cell: BlockPos, side: EnumFacing) {
        shows(p, cell)
        shows(p, cell.offset(side))
    }

    private fun shows(p: ServerPlayer, cell: BlockPos) {
        val block = world.blockAt(cell.x, cell.y, cell.z)
        val level = world.levelAt(cell.x, cell.y, cell.z)
        tell(p) { world.setBlock(cell.x, cell.y, cell.z, block, level) }
    }

    /** Un objet de moins dans la main. */
    fun spend(p: ServerPlayer) {
        val slot = p.slot
        val stack = p.items[slot] ?: return
        p.items[slot] = if (stack.stackSize <= 1) null else stack.copy().also { it.stackSize-- }
        val left = p.items[slot]?.copy()
        tell(p) { slotIs(slot, left) }
    }

    /** Un bloc de feu, de TNT ou de planches apparaît chez les deux joueurs. Il prend la place d'un liquide. */
    fun places(p: ServerPlayer, item: Item, spot: BlockPos) {
        if (world.getBlockState(spot).block.material.let { it.isSolid || it.isLiquid && item !== Item.getItemFromBlock(Blocks.planks) }) return shows(p, spot)
        if (item === Item.getItemFromBlock(Blocks.planks)) {
            // Personne ne peut se trouver dans la case
            val cell = AxisAlignedBB(spot.x.toDouble(), spot.y.toDouble(), spot.z.toDouble(), spot.x + 1.0, spot.y + 1.0, spot.z + 1.0)
            if (players.any { it.box.intersectsWith(cell) }) return shows(p, spot)
            p.tally.planks++
            fluids.set(spot, Blocks.planks)
            return spend(p)
        }
        if (item === Item.getItemFromBlock(Blocks.tnt)) {
            val tnt = Blast(p, spot.x + 0.5, spot.y.toDouble(), spot.z + 0.5)
            blasts += tnt
            tellBoth { lit(tnt, spot.x + 0.5, spot.y.toDouble(), spot.z + 0.5) }
        } else {
            p.tally.fires++
            fluids.set(spot, Blocks.fire)
            if (Kit.isOp) flames += Flame(p, spot, ticks + FLAME_TICKS.first + Chance.nextInt(FLAME_TICKS.last - FLAME_TICKS.first), isSeen = Chance.nextDouble() < SEEN)
        }
        if (item !== Items.flint_and_steel) spend(p)
    }

    /** Les feux du briquet, en OP. */
    private class Flame(val from: ServerPlayer, val spot: BlockPos, val until: Int, val isSeen: Boolean)

    private val flames = ArrayList<Flame>()

    private fun fade() {
        if (flames.none { it.until <= ticks }) return
        for (flame in flames) if (flame.until <= ticks && world.getBlockState(flame.spot).block === Blocks.fire) fluids.set(flame.spot, Blocks.air)
        flames.removeAll { it.until <= ticks }
    }

    /** Un adversaire sur deux voit le feu de Kira et l'évite. Les gestes rejoués ne savent pas le faire : ce feu ne le touche pas. */
    fun isSeen(p: ServerPlayer, spot: BlockPos): Boolean = p.name != "Kira" && flames.any { it.isSeen && it.from !== p && it.spot == spot }

    /** Verse une source d'eau avant le duel. */
    fun pours(spot: BlockPos) = fluids.set(spot, Blocks.flowing_water)

    fun breaks(spot: BlockPos) = fluids.set(spot, Blocks.air)

    fun releases(p: ServerPlayer) {
        val using = p.using ?: return
        if (using.item === Items.bow) {
            val t = (using.maxItemUseDuration - p.useLeft) / 20.0
            val force = minOf(1.0, (t * t + t * 2) / 3)
            val quiver = Kit.arrowSlot(p.items)
            val arrowsLeft = p.items.getOrNull(quiver)
            if (force >= 0.1 && arrowsLeft != null) {
                if (--arrowsLeft.stackSize == 0) p.items[quiver] = null
                val copy = p.items[quiver]?.copy()
                tell(p) { slotIs(quiver, copy) }
                p.tally.arrows++
                val arrow = ServerArrow(p, force)
                arrows += arrow
                val x = arrow.x; val y = arrow.y; val z = arrow.z; val mx = arrow.mx; val my = arrow.my; val mz = arrow.mz
                tellBoth { arrowAppears(arrow.id, p, x, y, z, mx, my, mz) }
            }
        }
        stopUsing(p)
    }

    fun removeHook(p: ServerPlayer) {
        val hook = p.hook ?: return
        p.hook = null
        tellBoth { hookGone(hook.id) }
    }

    /**
     * Un joueur touché reste protégé un moment : un coup plus fort ne lui fait alors que la différence, sans le repousser.
     * Le feu protège donc aussi un peu celui qui brûle. [from] est null pour ce qui ne vient pas de l'autre joueur.
     */
    fun hurt(target: ServerPlayer, from: ServerPlayer?, amount: Double, harm: Harm, isSprinting: Boolean = false): Boolean {
        if (target.health <= 0) return false
        val isProtected = target.protection > PROTECTED_ABOVE
        if (isProtected && amount <= target.lastDamage) return false
        val raw = if (isProtected) amount - target.lastDamage else amount
        target.lastDamage = amount
        val damage = afterArmor(target, if (target.isBlocking && harm.canBeBlocked && raw > 0) (1 + raw) * BLOCKED else raw, harm) * (from?.strength ?: 1.0)
        val absorbed = minOf(target.absorption, damage)
        target.absorption -= absorbed
        target.health = maxOf(0.0, target.health - (damage - absorbed))
        when (harm) {
            Harm.SWORD -> from!!.tally.swordDamage += damage
            Harm.ARROW -> from!!.tally.arrowDamage += damage
            Harm.LAVA, Harm.FIRE -> target.tally.burnt += damage
            else -> {}
        }
        if (damage > 0) showLife(target)
        if (isProtected) return true
        target.protection = PROTECTED_ABOVE + Kit.protectionNow()
        tellBoth { hurt(target) }
        // Le feu ne pousse pas, mais le serveur renvoie quand même la vitesse qu'il connaît : il arrête celui qui court
        val kept = Triple(target.vx, target.vy, target.vz)
        if (from != null) {
            val dx = from.x - target.x
            val dz = from.z - target.z
            val length = hypot(dx, dz).coerceAtLeast(1e-4)
            target.vx = target.vx / 2 - dx / length * 0.4
            target.vy = minOf(0.4, target.vy / 2 + 0.4)
            target.vz = target.vz / 2 - dz / length * 0.4
            if (isSprinting) {
                target.vx -= sin(Math.toRadians(from.yaw.toDouble())) * 0.5
                target.vz += cos(Math.toRadians(from.yaw.toDouble())) * 0.5
                target.vy += SPRINT_UP
            }
        }
        // Le jeu oublie le recul de celui qui est assis
        if (isRiding(target)) { target.vx = 0.0; target.vy = REST_SPEED; target.vz = 0.0; return true }
        val mx = target.vx; val my = target.vy; val mz = target.vz
        if (harm == Harm.SWORD) { target.vx = kept.first; target.vy = kept.second; target.vz = kept.third }
        tell(target) { me.motionX = mx; me.motionY = my; me.motionZ = mz }
        return true
    }

    /** L'armure en diamant laisse passer un cinquième des dégâts, celle en fer deux, puis les enchantements en retirent encore, au hasard. */
    private fun afterArmor(target: ServerPlayer, raw: Double, harm: Harm): Double {
        if (Kit.isBlitz) return raw * target.blitz!!.share()
        return raw * (if (harm.ignoresArmor) 1.0 else Kit.gear.armor) * Kit.shield() * Kit.harm
    }

    companion object {
        const val FIST = 1.0

        /** « -Dbow=25 » : l'arc de celui qui a battu Kira du haut de sa tour enlevait près de douze points de vie par flèche. */
        val BLITZ_ARROW = System.getProperty("bow")?.toDouble() ?: 8.0
        const val BLITZ_CRITICAL = 1.4
        const val BLOCKED = 0.5
        const val BORDER = 2.0

        /** La lave laisse brûler quinze secondes. */
        private const val FIRE_TICKS = 300

        /** Une flamme s'éteint seule en quinze à trente secondes. */
        private val FLAME_TICKS = 300..600
        private val SEEN = System.getProperty("seen")?.toDouble() ?: 0.5

        /** Ce que la course ajoute au recul vers le haut, mesuré dans les duels enregistrés. */
        private const val SPRINT_UP = 0.07

        /** Chute que le serveur garde pour un joueur posé au sol. */
        const val REST_SPEED = -0.0784

        private const val PROTECTED_ABOVE = 10

        /** Une pomme ou une tête rend huit points de vie en cinq secondes, un tous les douze ticks. */
        private const val REGENERATION_TICKS = 100
        private const val REGENERATION_STEP = 12
        private const val HEALING_STEP = 160
    }
}
