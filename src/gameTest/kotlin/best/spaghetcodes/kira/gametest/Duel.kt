package best.spaghetcodes.kira.gametest

import best.spaghetcodes.kira.bot.player.ArrowFlight
import net.minecraft.entity.Entity
import net.minecraft.entity.EntityLivingBase
import net.minecraft.entity.item.EntityEnderPearl
import net.minecraft.entity.monster.EntityCreeper
import net.minecraft.entity.monster.EntityMob
import net.minecraft.entity.passive.EntityHorse
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.entity.player.EntityPlayerMP
import net.minecraft.entity.projectile.EntityArrow
import net.minecraft.entity.projectile.EntityFishHook
import net.minecraft.entity.projectile.EntityPotion
import net.minecraft.entity.projectile.EntitySnowball
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemBow
import net.minecraft.item.ItemFishingRod
import net.minecraft.item.ItemPotion
import net.minecraft.item.ItemStack
import net.minecraft.network.play.server.S38PacketPlayerListItem
import net.minecraft.network.play.server.S45PacketTitle
import net.minecraft.potion.Potion
import net.minecraft.potion.PotionEffect
import net.minecraft.server.MinecraftServer
import net.minecraft.util.BlockPos
import net.minecraft.util.ChatComponentText
import net.minecraft.util.MathHelper
import net.minecraft.util.Vec3
import net.minecraft.world.WorldServer
import net.minecraftforge.event.entity.living.LivingHurtEvent
import net.minecraftforge.event.entity.player.PlayerInteractEvent
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Une partie sur le faux Hypixel : l'attente, le combat, puis le récapitulatif, avec les mêmes phrases
 * dans le chat.
 *
 * Tout se passe sur le thread du serveur. Les compteurs sont lus par celui du jeu, d'où les @Volatile.
 *
 * @param isRigged le joueur ne peut pas gagner
 * @param scene ce que fait l'adversaire au lieu de se battre, ou null
 * @param wait secondes d'attente avant le combat
 */
class Duel(
    val rules: Rules, private val world: WorldServer, private val player: EntityPlayerMP,
    private val isRigged: Boolean, private val scene: Scene?, wait: Int
) {

    enum class State { WAITING, FIGHTING, OVER, FINISHED }

    /** Une flèche tirée sur le joueur. */
    class ArrowFaced(val arrow: EntityArrow, val distance: Double) {
        @Volatile var isHit = false
        @Volatile var isParried = false
        val isOver: Boolean
            get() = isHit || arrow.isDead || arrow.ticksExisted > 40
    }

    /** Là où une flèche du joueur, partie à [speed] blocs par tick, est vraiment passée. [feet] : hauteur des pieds de l'adversaire. */
    class ArrowPassed(val time: Long, val pass: ArrowFlight.Pass, val speed: Double, val feet: Double)

    @Volatile var state = State.WAITING
        private set

    /** Null tant que le combat n'est pas fini. */
    @Volatile var won: Boolean? = null
        private set

    @Volatile var fightTicks = 0
        private set

    /** Coups donnés par le joueur. */
    @Volatile var swordHits = 0
        private set

    /** Ceux donnés en pleine course, qui repoussent plus loin : le serveur, lui, sait si le joueur court. */
    @Volatile var sprintHits = 0
        private set
    @Volatile var rodHits = 0
        private set
    @Volatile var arrowHits = 0
        private set

    /** Coups d'épée juste après la canne : ils blessent, mais sans recul, et le jeu du joueur n'en est pas averti. */
    @Volatile var silentHits = 0
        private set

    @Volatile var hitsTaken = 0
        private set

    /** Coups d'épée reçus, et ceux que le joueur a parés. */
    @Volatile var swordHitsTaken = 0
        private set
    @Volatile var parriedHits = 0
        private set
    @Volatile var consumed = 0
        private set

    /** Ce que le joueur a lancé. Une flèche lâchée trop tôt pour porter loin, en renonçant à un tir, est comptée à part. */
    @Volatile var arrows = 0
        private set
    @Volatile var droppedArrows = 0
        private set
    @Volatile var rods = 0
        private set
    @Volatile var pearls = 0
        private set
    @Volatile var potions = 0

    /** Potions dans lesquelles il a sauté, et coups d'épée reçus une potion à la main ou pendant que la sienne volait. */
    @Volatile var leaps = 0
    @Volatile var hitsDuringPotion = 0
    private var flaskAt = -FLASK_TICKS
    private var hasLeapt = true
        private set

    /** Part reçue, de 0 à 1, de chaque potion de vitesse ou de régénération qui a agi, dans l'ordre. */
    val splashes = CopyOnWriteArrayList<Splash>()
    private val effectsLeft = HashMap<Int, Int>()

    class Splash(val potion: Potion, val share: Double) {
        override fun toString() = "${if (potion === Potion.moveSpeed) "vitesse" else "régénération"} à ${(share * 100).roundToInt()} %"
    }

    /** Points de vie que ses potions lui ont rendus, pendant [Scene.DRAINED]. */
    @Volatile var healed = 0f
        private set
    private var drainedHealth = 20f

    /** Têtes en or mangées, seaux versés, et ticks passés en flammes, en tout et d'affilée au plus. */
    @Volatile var heads = 0
        private set
    @Volatile var lavaPoured = 0
        private set
    @Volatile var waterPoured = 0
        private set
    @Volatile var alightTicks = 0
        private set
    @Volatile var timesSetAlight = 0
        private set

    /** Chaque clic avec un seau : quand, ce qu'il contenait, et la place du joueur. */
    val bucketUses = CopyOnWriteArrayList<String>()

    /** Chaque clic avec un seau vu par le serveur, réussi ou non. */
    val bucketClicks = CopyOnWriteArrayList<String>()

    /** Seaux pleins que le joueur a sur lui : tous, s'il a repris ce qu'il a versé. */
    val fullBuckets: Int
        get() = player.inventory.mainInventory.count { it?.item === Items.lava_bucket || it?.item === Items.water_bucket }

    /** Ceux d'eau seulement : sa lave peut rester un moment sous l'adversaire. */
    val waterBuckets: Int
        get() = player.inventory.mainInventory.count { it?.item === Items.water_bucket }

    /** Ticks pendant lesquels il manquait au joueur un seau qu'il a versé. */
    @Volatile var emptyBucketTicks = 0
        private set

    /** Planches posées pendant le combat, comptées à chaque tick : l'inventaire est vidé dès qu'il se termine. */
    @Volatile var planksUsed = 0
        private set

    /** Ticks passés dans la lave, et ceux passés à moins d'un bloc d'elle. */
    @Volatile var lavaTicks = 0
        private set
    @Volatile var nearLavaTicks = 0
        private set

    /** Ticks passés au pied de la tour de [Scene.TOWER_ARCHER], et plus longue suite de ticks sans bouger pendant qu'il y est. */
    @Volatile var underTowerTicks = 0
        private set
    @Volatile var longestStill = 0
        private set
    private var stillTicks = 0

    /** Dans [Scene.CORNERED] : moment où la tête de l'adversaire est prise dans l'obsidienne, coups reçus depuis, et sorties. */
    @Volatile var trappedAt = 0
        private set
    @Volatile var trappedHits = 0
        private set
    @Volatile var trapEscapes = 0
        private set
    private var isTrapped = false
    private var lastX = 0.0
    private var lastZ = 0.0

    /** Ticks passés dans l'eau. */
    @Volatile var waterTicks = 0

    /** Ticks passés dans l'eau ou juste à sa surface. */
    @Volatile var afloatTicks = 0

    /** Ticks avant que le joueur de [Scene.OWN_SOURCE] ait couvert la lave de l'adversaire, ou 0. */
    @Volatile var coveredAt = 0
        private set

    /** Ticks avant que le joueur de [Scene.WATERLESS] ait de nouveau un seau d'eau, ou 0. */
    @Volatile var wateredAt = 0
        private set

    /** Ticks avant que le joueur soit sorti du trou de [Scene.HOLE], ou 0. */
    @Volatile var outOfHoleAt = 0
        private set

    /** Ticks avant que la lave de [Scene.LAVA_TRAP] soit reprise, ou 0. */
    @Volatile var trapEmptiedAt = 0
        private set

    /** Laves apparues sur le joueur dans [Scene.LAVA_ASSAULT], et la place de celle qui y est encore. */
    @Volatile var assaults = 0
        private set
    private var assaultPlace: BlockPos? = null

    /** Abris dressés par l'adversaire dans [Scene.BUILDER], et fois où le joueur a lancé sa canne en les contournant. */
    @Volatile var hideouts = 0
        private set
    @Volatile var rodsAroundHideout = 0
        private set
    private val hideout = mutableListOf<BlockPos>()
    private var hideoutAt = 0

    /** Planches que le joueur a cassées dans le mur de [Scene.SHIELD]. */
    @Volatile var shieldBroken = 0
        private set

    /** Ticks où l'adversaire est plein de force, distance ajoutée à chacun, et coups d'épée reçus pendant ce temps. */
    @Volatile var furyTicks = 0
        private set
    @Volatile var furyDistance = 0.0
        private set
    @Volatile var furyHits = 0
        private set
    @Volatile var hitsAfterFury = 0
        private set
    private var isFurious = false

    /** Potions jetées avant et après le poison de [Scene.MILKMAN], et ticks passés empoisonné. */
    @Volatile var potionsBeforePoison = 0
        private set
    @Volatile var poisonTicks = 0
        private set
    @Volatile var isCured = false
        private set
    private var milkTicks = 0

    /** Ticks où chacun est affaibli, pendant [Scene.ROGUE]. */
    @Volatile var weakRivalTicks = 0
        private set
    @Volatile var weakPlayerTicks = 0
        private set

    /** Ticks passés sur un âne sellé, blocs parcourus dessus, et distance à l'adversaire à la descente. Pour [Scene.DONKEY]. */
    @Volatile var ridingTicks = 0
        private set
    @Volatile var ridden = 0.0
        private set
    @Volatile var leftAt: Double? = null
        private set
    private var donkey: EntityHorse? = null
    private var saddledAt: Vec3? = null

    /** Explosions qui ont touché le joueur, sur les creepers apparus, et ce qu'il a lancé ou posé. */
    @Volatile var blasts = 0
        private set
    @Volatile var creepers = 0
        private set
    @Volatile var snowballs = 0
        private set
    @Volatile var eggsLeft = 0
        private set

    /** Ticks passés debout plus haut que l'adversaire. */
    @Volatile var aboveTicks = 0
        private set

    /** Ticks passés sous le plafond bas, et chemin fait là-dessous. */
    @Volatile var tunnelTicks = 0
        private set
    @Volatile var tunnelWalked = 0.0
        private set

    /** Le joueur est passé de l'autre côté du milieu du terrain. */
    val isAcross: Boolean
        get() = player.posZ > rules.center.z + 1

    /** Une planche a pris la place de l'eau versée en plein milieu. */
    @Volatile var isMiddleDry = false
        private set

    /** Ticks de combat que le joueur a passés sans arc en main. */
    @Volatile var bowlessTicks = 0
        private set

    /** Ticks passés la hache en main. */
    @Volatile var axeTicks = 0
        private set

    /** Ticks passés à bander son arc, et blocs parcourus pendant ce temps. */
    @Volatile var drawTicks = 0
        private set
    @Volatile var drawWalked = 0.0
        private set

    /** Flèches tirées bien à côté de l'adversaire, sans rapport avec sa course. */
    @Volatile var strayArrows = 0
        private set

    /** Coups donnés avec la canne au lieu de l'épée. */
    @Volatile var rodStrikes = 0
        private set

    /** Fois où il a fait un tour complet sur lui-même en bandant son arc. */
    @Volatile var bowSpins = 0
        private set
    private var lastYaw = 0f
    private var drawnTurn = 0f

    /** Tours complets sans arc bandé : pour chacun, la distance à l'adversaire, ou -1 après une victoire. */
    val spins = CopyOnWriteArrayList<Double>()
    private val recentTurns = ArrayDeque<Float>()

    /** Fois où il a salué l'adversaire, et distance à l'adversaire à chaque coup donné dans le vide à main nue. */
    @Volatile var greetings = 0
        private set
    val airPunches = CopyOnWriteArrayList<Double>()

    /** Ticks passés à main nue à portée de l'adversaire, ou presque. */
    @Volatile var bareTicksNear = 0
        private set

    /** Chaque séjour à main nue où il a tapé : sa durée, et ce qui s'est passé avant le premier coup, en ticks. */
    val bareStays = CopyOnWriteArrayList<Pair<Int, Int>>()
    private var bareFor = 0
    private var firstPunchAt = 0
    private var lastSwing = NO_SWING
    private var wasBowing = false
    private var lastSeenYaw = 0f

    /** Usure de sa canne : elle casse au-delà de 64. */
    @Volatile var rodWear = 0
        private set

    /** Hameçons lancés par l'adversaire, et ceux qui ont touché le joueur. */
    @Volatile var hooksFaced = 0
        private set
    @Volatile var hooksTaken = 0
        private set

    /** Coups d'épée reçus juste après un hameçon : ils blessent, même si le joueur semblait encore protégé. */
    @Volatile var comboHitsTaken = 0
        private set
    private var isHookedByRival = false

    /** Fois où le joueur a bloqué à l'épée. */
    @Volatile var blocks = 0
        private set

    /** Fois où il a bloqué sans avoir donné un coup juste avant. */
    @Volatile var idleBlocks = 0
        private set

    /** Fois où il a bloqué dans le tick même de son coup. */
    @Volatile var hastyBlocks = 0
        private set
    private var struckAt = 0

    /** Plus longue parade sans relâcher, en ticks. */
    @Volatile var longestGuard = 0
        private set
    private var guardTicks = 0

    /** Distance à laquelle il s'est éloigné de son point de départ pendant l'attente. */
    @Volatile var wandered = 0.0
        private set

    /** Fois où il s'est accroupi après le combat. */
    @Volatile var sneaks = 0
        private set

    /** Accroupissements pendant le combat : un nombre pour chaque suite. */
    val taunts = CopyOnWriteArrayList<Int>()

    /** Flèches tirées par le joueur alors qu'un mur cachait l'adversaire. */
    @Volatile var blindArrows = 0
        private set

    /** Plus longue durée, en ticks, passée par le joueur à moins d'un bloc du même endroit. */
    @Volatile var longestStop = 0
        private set

    /** Ticks passés presque à portée d'un adversaire tourné vers le joueur, et ceux où le joueur regardait ailleurs. */
    @Volatile var facedTicks = 0
        private set
    @Volatile var lookAwayTicks = 0
        private set

    /** Ticks passés par le joueur tout près d'un mur, dont ceux passés tout près de deux : un coin. */
    @Volatile var walledTicks = 0
        private set
    @Volatile var corneredTicks = 0
        private set

    /** Ticks passés hors de la bordure du monde, et distance à laquelle il en a été le plus près : négative dehors. */
    @Volatile var outsideTicks = 0
        private set
    @Volatile var nearestBorder = Double.MAX_VALUE
        private set

    /** Fois où le joueur a été mis dehors dans [Scene.PUSHED_OUT], et ticks qu'il y a passés depuis la première. */
    @Volatile var pushes = 0
        private set
    @Volatile var pushedOutTicks = 0
        private set

    /** Blocs parcourus par le joueur, sans la hauteur. */
    @Volatile var walked = 0.0
        private set

    /** Feux allumés sur le chemin du joueur, ticks qu'il y a passés d'affilée et en tout, et plus longue suite. */
    @Volatile var firesLit = 0
        private set
    @Volatile var burnFor = 0
        private set
    @Volatile var burningTicks = 0
        private set
    @Volatile var longestBurn = 0
        private set

    /** Ticks passés dans un feu où un coup venait de le projeter : il n'y pouvait rien. */
    @Volatile var pushedTicks = 0
        private set
    private var isPushedIn = false
    private var litAt = 0
    private var hitAt = -PUSH_TICKS

    /** Pour chaque fois où il a pris feu, ticks d'affilée passés dans les flammes juste avant. */
    val ignitions = CopyOnWriteArrayList<Int>()

    /** Fois où l'adversaire a fui, et fois où il a mangé. */
    val charges: Int
        get() = rival.charges
    val retreats: Int
        get() = rival.retreats
    val rivalMeals: Int
        get() = rival.meals

    val arrowsFaced = CopyOnWriteArrayList<ArrowFaced>()
    val passes = CopyOnWriteArrayList<ArrowPassed>()

    val seconds: Int
        get() = fightTicks / TICKS_PER_SECOND

    /** Vie du joueur puis de l'adversaire, et la distance qui les sépare vraiment. */
    val healths: Pair<Float, Float>
        get() = lastHealths ?: (player.health to rival.health)
    val distance: Double
        get() = hypot(player.posX - rival.posX, player.posZ - rival.posZ)

    @Volatile private var lastHealths: Pair<Float, Float>? = null
    private var lastPlace = Vec3(0.0, 0.0, 0.0)
    private var stopPlace = Vec3(0.0, 0.0, 0.0)
    private var stopTicks = 0
    private val fires = ArrayList<BlockPos>()
    private var wasHooked = false

    /** Le feu ou la lave vient de blesser l'adversaire, et aucun coup d'épée n'a encore complété cette blessure. */
    private var wasScorched = false

    /** Le joueur est en flammes. */
    private var isAlight = false

    /** Tick du dernier coup compté en entier par chacun. */
    private val lastFullHits = HashMap<Entity, Int>()
    private var wasSneaking = false
    private var sneakedAt = 0

    /** Les flèches du joueur, suivies comme si rien ne les arrêtait. */
    private val flights = HashMap<ArrowFlight, Double>()
    @Volatile private var isStopped = false

    val kitMenu = KitMenu(player)
    private val rival = Rival(world, rules, scene)

    /** Ce que le serveur ajoute en Bow Spleef, ou null dans les autres modes. */
    val spleef = if (rules == Rules.BOW_SPLEEF) SpleefGame(world, player, rival, scene) else null
    private var sidebar: Sidebar? = null
    private var ticks = 0
    private val startsAt = wait * TICKS_PER_SECOND
    private var endedAt = 0

    /** Deux des onze modes parlent français : le chat d'Hypixel dépend de la langue du joueur. */
    private val isFrench = rules == Rules.BLITZ || rules == Rules.BOXING

    fun tick() {
        ticks++
        when (state) {
            State.WAITING -> waitingTick()
            State.FIGHTING -> fightingTick()
            State.OVER -> if (ticks == endedAt + 10) summary()
            State.FINISHED -> {}
        }
        if (state != State.WAITING) countFlair()
        if (player.isSneaking && !wasSneaking) onSneak()
        wasSneaking = player.isSneaking
    }

    private fun onSneak() {
        if (won != null) sneaks++
        if (state != State.FIGHTING) return
        if (taunts.isEmpty() || ticks - sneakedAt > TICKS_PER_SECOND) taunts += 1 else taunts[taunts.lastIndex]++
        sneakedAt = ticks
    }

    /** Arrête là une situation qui a assez duré. */
    fun stop() {
        isStopped = true
    }

    private fun waitingTick() {
        wandered = maxOf(wandered, hypot(player.posX - rules.start.xCoord, player.posZ - rules.start.zCoord))
        kitMenu.tick()
        when (ticks) {
            5 -> if (rules == Rules.BLITZ) player.inventory.setInventorySlotContents(KIT_SLOT, KitMenu.selector())
            10 -> say(if (isFrench) "${player.name} a rejoint (1/2) !" else "${player.name} has joined (1/2)!")
            40 -> {
                say(if (isFrench) "$RANKED a rejoint (2/2) !" else "$RANKED has joined (2/2)!")
                spawnRival()
            }
            startsAt - 60, startsAt - 40, startsAt - 20 -> {
                val seconds = (startsAt - ticks) / TICKS_PER_SECOND
                say(if (isFrench) "La partie démarre dans $seconds secondes !" else "The game starts in $seconds seconds!")
            }
            startsAt -> start()
        }
    }

    private fun spawnRival() {
        if (scene == Scene.STEP) return
        rules.equip(rival)
        if (scene == Scene.FURY) WARLOCK_ARMOR.forEachIndexed { slot, item -> rival.inventory.armorInventory[3 - slot] = ItemStack(item) }
        val center = rules.center
        rival.setPositionAndRotation(center.x + 0.5, center.y.toDouble(), center.z + 0.5 + if (scene == Scene.WATER_HOOK) CAMP_DISTANCE else rules.startDistance / 2, 180f, 0f)
        player.playerNetServerHandler.sendPacket(S38PacketPlayerListItem(S38PacketPlayerListItem.Action.ADD_PLAYER, rival))
        world.spawnEntityInWorld(rival)
    }

    /** Ramène le joueur à son point de départ. */
    private fun place() {
        val start = rules.start
        player.playerNetServerHandler.setPlayerLocation(start.xCoord, start.yCoord, start.zCoord, 0f, 0f)
    }

    private fun start() {
        state = State.FIGHTING
        setTerrain(isChanged = true)
        place()
        lastPlace = rules.start
        stopPlace = rules.start
        rules.equip(player)
        if (rules == Rules.BLITZ) KitMenu.equip(player)
        prepare()
        rival.target = player
        say(LINE)
        say("                    ${rules.title}")
        say(if (isFrench) "            Éliminez vos adversaires !" else "            Eliminate your opponents!")
        say(if (isFrench) "                Adversaire : $RANKED" else "                Opponent: $RANKED")
        say(LINE)
    }

    /** L'état du joueur que demande la situation. */
    private fun prepare() {
        when (scene) {
            Scene.WEAK -> {
                player.health = WEAK_HEALTH
                sidebar = Sidebar(world.scoreboard)
            }
            Scene.POTION -> {
                // Sans potion de réserve : il ne lui reste que ses pommes
                for ((slot, item) in player.inventory.mainInventory.withIndex()) {
                    if (item?.item === Items.potionitem && item.itemDamage == SPLASH_REGENERATION) player.inventory.setInventorySlotContents(slot, null)
                }
                player.addPotionEffect(PotionEffect(Potion.regeneration.id, POTION_TICKS, 0))
            }
            Scene.WATERLESS -> {
                val inventory = player.inventory
                for (slot in inventory.mainInventory.indices) {
                    val item = inventory.getStackInSlot(slot)?.item
                    if (item === Items.arrow) inventory.setInventorySlotContents(slot, null)
                    if (item !== Items.water_bucket) continue
                    inventory.setInventorySlotContents(slot, ItemStack(if (slot < 9) Items.lava_bucket else Items.bucket))
                }
            }
            Scene.LAVA_TRAP, Scene.LAVA_ASSAULT -> {
                for ((slot, item) in player.inventory.mainInventory.withIndex()) {
                    if (item?.item === Items.water_bucket) player.inventory.setInventorySlotContents(slot, ItemStack(Items.bucket))
                }
            }
            Scene.SHIELD, Scene.STAIRS, Scene.SHELTER, Scene.SHELTER_LAVA, Scene.PINNED, Scene.CORNERED, Scene.TUNNEL, Scene.HOLE, Scene.LAVA_BARRIER, Scene.WATER, Scene.WATER_HOOK, Scene.WATER_MIDDLE, Scene.WATER_WALL, Scene.OWN_SOURCE, Scene.LEDGE, Scene.LAVA_WALL, Scene.SIEGE, Scene.TOWER_ARCHER, Scene.TOWER_HOOK, Scene.BORDER, Scene.RUNNER -> {
                for ((slot, item) in player.inventory.mainInventory.withIndex()) {
                    if (item?.item === Items.arrow) player.inventory.setInventorySlotContents(slot, null)
                    val isPlank = item?.item === Item.getItemFromBlock(Blocks.planks)
                    if (scene == Scene.WATER_WALL && isPlank) player.inventory.setInventorySlotContents(slot, null)
                    if (scene == Scene.BORDER && item?.item === Items.fishing_rod) player.inventory.setInventorySlotContents(slot, null)
                    if (scene == Scene.SHELTER && item?.item === Items.lava_bucket) player.inventory.setInventorySlotContents(slot, null)
                }
            }
            Scene.PALADIN -> FakeKit.PALADIN.equip(player)
            Scene.MILKMAN -> FakeKit.MILKMAN.equip(player)
            Scene.ROGUE -> FakeKit.ROGUE.equip(player)
            Scene.DONKEY -> FakeKit.DONKEYTAMER.equip(player)
            Scene.FISHERMAN -> FakeKit.FISHERMAN.equip(player)
            Scene.MONSTERS -> {
                for ((slot, item) in player.inventory.mainInventory.withIndex()) {
                    if (item?.item === Items.arrow) player.inventory.setInventorySlotContents(slot, null)
                }
                player.inventory.setInventorySlotContents(7, ItemStack(Items.spawn_egg, SPIDERS, SPIDER))
                player.inventory.setInventorySlotContents(8, ItemStack(Items.snowball, 16))
                world.gameRules.setOrCreateGameRule("mobGriefing", "false")
                for (side in -1..1) {
                    val creeper = EntityCreeper(world)
                    creeper.setPosition(rules.center.x + 0.5 + side * 3, rules.center.y.toDouble(), rules.center.z + 0.5)
                    if (world.spawnEntityInWorld(creeper)) creepers++
                    creeper.attackTarget = player
                }
            }
            else -> {}
        }
    }

    /** L'adversaire boit sa potion une fois près du joueur, comme un vrai Démoniste. */
    private fun furyTick() {
        if (furyTicks == 0 && distance < FURY_DISTANCE) rival.addPotionEffect(PotionEffect(Potion.damageBoost.id, FURY_TICKS, 0))
        isFurious = rival.isPotionActive(Potion.damageBoost)
        if (!isFurious) return
        furyTicks++
        furyDistance += distance
    }

    /** Le lait du serveur n'existe pas dans le jeu : ici, une potion jetée enlève le poison le temps qu'elle tombe. */
    private fun milkTick() {
        player.health = HURT_HEALTH
        when {
            isCured -> return
            fightTicks < POISON_AFTER -> potionsBeforePoison = potions
            fightTicks == POISON_AFTER -> player.addPotionEffect(PotionEffect(Potion.poison.id, POISON_TICKS, 1))
            potions > potionsBeforePoison && ++milkTicks >= MILK_FLIGHT -> {
                player.removePotionEffect(Potion.poison.id)
                isCured = true
            }
            player.isPotionActive(Potion.poison) -> poisonTicks++
        }
    }

    /** Les monstres d'une partie ne doivent pas gêner la suivante. */
    private fun removeMonsters() =
        world.loadedEntityList.filter { it is EntityMob || it is EntitySnowball || it is EntityHorse }.forEach { it.setDead() }

    /** Un joueur presque mort qui n'a pas faim, face à un adversaire dont seul le tableau des scores dit la vraie vie. */
    private fun weakTick() {
        player.foodStats.addStats(20, 1f)
        rival.health = WEAK_HEALTH - 2
        val left = MAX_SECONDS * 4 - seconds
        sidebar?.show(
            listOf(
                "§712/26/26  §8m74U", "§f", "§fTemps restant: §a%02d:%02d".format(left / 60, left % 60), "§f",
                "§f§lAdversaire:", "§f↑ §7${Rival.NAME} §a20§c❤", "§f", "§fMode: §a${rules.title}", "§f", "§ewww.example.net"
            )
        )
    }

    /** Un effet qui dure soudain plus longtemps vient d'une potion jetée. Plus fort, il vient d'une pomme. */
    private fun watchEffects() {
        if (!hasLeapt && !player.onGround && fightTicks - flaskAt <= FLASK_TICKS) {
            hasLeapt = true
            leaps++
        }
        for ((potion, full) in FULL_TICKS) {
            val left = player.getActivePotionEffect(potion)?.takeIf { it.amplifier == 0 }?.duration ?: 0
            if (left > (effectsLeft[potion.id] ?: 0)) splashes += Splash(potion, left / full)
            effectsLeft[potion.id] = left
        }
    }

    private fun endEffects() {
        player.removePotionEffect(Potion.regeneration.id)
        player.removePotionEffect(Potion.moveSpeed.id)
        player.addPotionEffect(PotionEffect(Potion.moveSpeed.id, LAST_SPEED_TICKS, 0))
    }

    /** Ce que ses potions lui rendent se voit d'un tick à l'autre : la faim remplie, elle, rend un point à la fois. */
    private fun drain() {
        val gained = player.health - drainedHealth
        if (gained > 1.5f) healed += gained
        if (fightTicks % DRAIN_PERIOD == 0) player.health = (player.health - DRAIN).coerceAtLeast(1f)
        drainedHealth = player.health
    }

    /** Le terrain que demande la situation, le temps du combat. */
    private fun setTerrain(isChanged: Boolean) {
        if (rules == Rules.UHC && !isChanged) rules.clear(world)
        if (rules == Rules.BOW_SPLEEF && !isChanged) rules.build(world)
        when (scene) {
            Scene.STEP -> rules.setStep(world, isChanged)
            Scene.WALL -> rules.setWall(world, isChanged)
            Scene.LEDGE -> rules.setLedge(world, isChanged)
            Scene.LOW_WALL -> rules.setLowWall(world, isChanged)
            Scene.PLANKS -> rules.setPlanks(world, isChanged)
            Scene.SHIELD -> rules.setShield(world, isChanged)
            Scene.STAIRS -> rules.setStairs(world, isChanged)
            Scene.SHELTER, Scene.SHELTER_LAVA -> rules.setShelter(world, isChanged)
            Scene.PINNED -> rules.setBackWall(world, isChanged)
            Scene.CORNERED -> rules.setCorner(world, isChanged)
            Scene.TUNNEL -> rules.setTunnel(world, isChanged)
            Scene.HOLE -> rules.setHole(world, isChanged)
            Scene.SPLEEF_CORNER -> rules.setSpleefCorner(world, isChanged)
            Scene.PERCHED, Scene.TOWER_ARCHER -> rules.setTower(world, isChanged)
            Scene.TOWER_HOOK -> rules.setTower(world, isChanged, scene)
            Scene.BORDER -> {
                rules.setTower(world, isChanged)
                setBorder(if (isChanged) WIDE_BORDER else null)
            }
            Scene.SMALL_BORDER, Scene.PUSHED_OUT -> setBorder(if (isChanged) TIGHT_BORDER else null)
            Scene.LAVA_BARRIER -> if (isChanged) rules.pourLava(world, -3 to 0, 3 to 0)
            Scene.WATER -> if (isChanged) rules.pourWater(world, -3 to 0, 3 to 0)
            Scene.WATER_HOOK -> if (isChanged) rules.pourWater(world, -3 to 0, 3 to 0, -10 to 3, 10 to 3, -6 to 8, 6 to 8)
            Scene.WATER_MIDDLE -> if (isChanged) rules.pourWater(world, 0 to 0)
            Scene.WATER_WALL -> if (isChanged) rules.pourWater(world, -17 to 0, -10 to 0, -3 to 0, 4 to 0, 11 to 0, 17 to 0)
            Scene.WATERLESS -> rules.setSpring(world, isChanged)
            Scene.LAVA_WALL -> if (isChanged) rules.pourLava(world, -17 to 0, -10 to 0, -3 to 0, 4 to 0, 11 to 0, 17 to 0)
            Scene.LAVA_POOLS -> if (isChanged) rules.pourLava(world, -7 to -7, 7 to -7, -7 to 7, 7 to 7)
            Scene.LAVA_TRAP -> if (isChanged) rules.setLavaTrap(world)
            Scene.FIRE -> {
                fires.forEach { world.setBlockToAir(it) }
                fires.clear()
            }
            else -> {}
        }
    }

    private fun pushOut() {
        if (fightTicks < CLOSED_BORDER_TICKS || fightTicks % PUSH_EVERY != 0) return
        val border = world.worldBorder
        player.playerNetServerHandler.setPlayerLocation(border.maxX() + PUSH_GAP, player.posY, border.maxZ() + PUSH_GAP, player.rotationYaw, player.rotationPitch)
        pushes++
    }

    /** Une bordure centrée sur le terrain, qui se resserre jusqu'à [size] blocs de large, ou plus aucune si elle est nulle. */
    private fun setBorder(size: Double?) {
        // Les autres mondes et les joueurs suivent celle du premier
        val border = MinecraftServer.getServer().worldServers[0].worldBorder
        if (size == null) {
            border.setCenter(0.0, 0.0)
            border.setTransition(NO_BORDER)
        } else {
            border.setCenter(rules.center.x + 0.5, rules.center.z + 0.5)
            border.setTransition(FIRST_BORDER, size, BORDER_MS)
        }
    }

    /** Le jeu ne rend de la vie qu'à un joueur rassasié. À ce niveau, il peut encore courir. */
    private fun stopHealing() {
        player.foodStats.foodLevel = HUNGRY
        rival.foodStats.foodLevel = HUNGRY
    }

    private fun setAlight() {
        if (player.isBurning) alightTicks++
        if (fightTicks % ALIGHT_PERIOD != 0) return
        player.setFire(ALIGHT_SECONDS)
        timesSetAlight++
    }

    private fun pourOnPlayer() {
        val step = fightTicks % ASSAULT_PERIOD
        if (step == ASSAULT_TICKS) assaultPlace?.let {
            // Le joueur a pu la reprendre, puis poser autre chose
            if (world.getBlockState(it).block.let { block -> block === Blocks.lava || block === Blocks.flowing_lava }) rules.setLava(world, it, false)
            assaultPlace = null
        }
        if (step != 0 || fightTicks == 0) return
        val place = BlockPos(player.posX, player.posY + if (assaults % 2 == 0) 0.01 else 1.01, player.posZ)
        rules.setLava(world, place, true)
        assaultPlace = place
        assaults++
    }

    /** Deux piles de deux planches, à deux blocs devant l'adversaire. Les précédentes disparaissent. */
    private fun buildHideout() {
        if (fightTicks - hideoutAt < HIDEOUT_PERIOD || !rival.onGround || distance !in HIDEOUT_DISTANCES) return
        hideout.forEach { if (world.getBlockState(it).block === Blocks.planks) world.setBlockToAir(it) }
        hideout.clear()
        val x = (player.posX - rival.posX) / distance
        val z = (player.posZ - rival.posZ) / distance
        for (side in 0..1) for (y in 0..1) {
            hideout += BlockPos(rival.posX + x * HIDEOUT_GAP - z * side, rules.center.y + y + 0.01, rival.posZ + z * HIDEOUT_GAP + x * side)
        }
        hideout.forEach { if (world.isAirBlock(it)) world.setBlockState(it, Blocks.planks.defaultState) }
        hideoutAt = fightTicks
        hideouts++
    }

    /** Des planches barrent encore la ligne droite vers l'adversaire, sur la largeur du corps. */
    private fun isHideoutOnWay(): Boolean {
        val x = (rival.posX - player.posX) / distance
        val z = (rival.posZ - player.posZ) / distance
        return listOf(-0.3, 0.0, 0.3).any {
            val from = Vec3(player.posX - z * it, rules.center.y + 0.5, player.posZ + x * it)
            val to = Vec3(rival.posX - z * it, rules.center.y + 0.5, rival.posZ + x * it)
            world.rayTraceBlocks(from, to, false, true, false) != null
        }
    }

    private fun followPlayer() {
        val place = Vec3(player.posX, 0.0, player.posZ)
        walked += hypot(place.xCoord - lastPlace.xCoord, place.zCoord - lastPlace.zCoord)
        // Aucune planche : le mur n'est pas encore dressé, ou il vient d'être enlevé
        if (scene == Scene.SHIELD) rules.shieldLeft(world).let { if (it > 0) shieldBroken = maxOf(shieldBroken, Rules.SHIELD_PLANKS - it) }
        if (player.onGround && player.posY > rival.posY + 0.5) aboveTicks++
        if (scene == Scene.TUNNEL && abs(place.zCoord - rules.center.z - 0.5) < Rules.TUNNEL_HALF_LENGTH) {
            tunnelTicks++
            tunnelWalked += hypot(place.xCoord - lastPlace.xCoord, place.zCoord - lastPlace.zCoord)
        }
        if (player.isUsingItem && player.heldItem?.item is ItemBow) {
            drawTicks++
            drawWalked += hypot(place.xCoord - lastPlace.xCoord, place.zCoord - lastPlace.zCoord)
        }
        lastPlace = place
        if (hypot(place.xCoord - stopPlace.xCoord, place.zCoord - stopPlace.zCoord) > 1) {
            stopPlace = place
            stopTicks = 0
        }
        longestStop = maxOf(longestStop, ++stopTicks)
        if (distance <= 4.5 && angleBetween(rival, player) < 45) {
            facedTicks++
            if (angleBetween(player, rival) > 45) lookAwayTicks++
        }
        val walls = rules.wallsWithin(NEAR_WALL, player.posX, player.posZ)
        if (walls > 0) walledTicks++
        val borderRoom = world.worldBorder.getClosestDistance(player.posX, player.posZ)
        nearestBorder = minOf(nearestBorder, borderRoom)
        if (borderRoom < 0) outsideTicks++
        if (borderRoom < 0 && pushes > 0) pushedOutTicks++
        if (walls > 1) corneredTicks++
        if (player.heldItem?.item !is ItemBow) bowlessTicks++
        if (player.heldItem?.item === Items.diamond_axe) axeTicks++
        countBowSpins()
        if (player.isInLava) lavaTicks++
        if (rival.isOnTower) {
            if (hypot(player.posX - rival.posX, player.posZ - rival.posZ) < 5) underTowerTicks++
            stillTicks = if (hypot(player.posX - lastX, player.posZ - lastZ) < 0.01) stillTicks + 1 else 0
            longestStill = maxOf(longestStill, stillTicks)
        }
        val hasObsidian = world.getBlockState(BlockPos(rival.posX, rival.posY + 1.01, rival.posZ)).block === Blocks.obsidian
        if (hasObsidian && trappedAt == 0) trappedAt = fightTicks
        if (isTrapped && !hasObsidian) trapEscapes++
        isTrapped = hasObsidian
        lastX = player.posX
        lastZ = player.posZ
        if (player.isInWater) waterTicks++
        if (world.getBlockState(BlockPos(player.posX, player.posY, player.posZ)).block.let { it === Blocks.water || it === Blocks.flowing_water }) afloatTicks++
        // Noté pendant le combat : le terrain est nettoyé dès la fin
        if (scene == Scene.WATER_MIDDLE && world.getBlockState(rules.center).block === Blocks.planks) isMiddleDry = true
        if (scene == Scene.WATERLESS && wateredAt == 0 && player.inventory.mainInventory.any { it?.item === Items.water_bucket }) wateredAt = fightTicks
        if (scene == Scene.HOLE && outOfHoleAt == 0 && player.onGround && player.posY > rules.start.yCoord + Rules.HOLE_DEPTH - 0.1) outOfHoleAt = fightTicks
        if (scene == Scene.LAVA_TRAP && trapEmptiedAt == 0 && !rules.isTrapFull(world)) trapEmptiedAt = fightTicks
        if (player.inventory.mainInventory.any { it?.item === Items.bucket }) emptyBucketTicks++
        val planksLeft = player.inventory.mainInventory.sumOf { if (it?.item === Item.getItemFromBlock(Blocks.planks)) it.stackSize else 0 }
        // Un inventaire vide n'est pas encore garni, ou ne l'est déjà plus
        if (planksLeft > 0) planksUsed = maxOf(planksUsed, (if (rules == Rules.BLITZ) BLITZ_PLANKS else PLANKS) - planksLeft)
        if (BlockPos.getAllInBox(BlockPos(player.posX - 1.3, player.posY, player.posZ - 1.3), BlockPos(player.posX + 1.3, player.posY, player.posZ + 1.3))
                .any { place -> world.getBlockState(place).block.let { it === Blocks.lava || it === Blocks.flowing_lava } }) nearLavaTicks++
        for (item in player.inventory.mainInventory) if (item?.item === Items.fishing_rod) rodWear = maxOf(rodWear, item.itemDamage)
    }

    /** Les gestes faits pour le style, vus du serveur. */
    private fun countFlair() {
        if (won == null && player.heldItem == null) {
            bareFor++
            // Le bras repart de zéro à chaque coup
            if (player.isSwingInProgress && (lastSwing == NO_SWING || player.swingProgressInt < lastSwing)) {
                airPunches += distance
                if (firstPunchAt == 0) firstPunchAt = bareFor
            }
            if (distance < 6) bareTicksNear++
        } else {
            if (firstPunchAt > 0) bareStays += bareFor to firstPunchAt
            bareFor = 0
            firstPunchAt = 0
        }
        lastSwing = if (player.isSwingInProgress) player.swingProgressInt else NO_SWING
        val isBowing = player.isSneaking && player.rotationPitch > 40
        if (isBowing && !wasBowing) greetings++
        wasBowing = isBowing

        val turned = MathHelper.wrapAngleTo180_float(player.rotationYaw - lastSeenYaw)
        lastSeenYaw = player.rotationYaw
        if (player.isUsingItem) return recentTurns.clear()
        recentTurns.addLast(turned)
        if (recentTurns.size > SPIN_TICKS) recentTurns.removeFirst()
        if (abs(recentTurns.sum()) < FULL_TURN) return
        recentTurns.clear()
        spins += if (won == null) distance else -1.0
    }

    private fun countBowSpins() {
        val turned = MathHelper.wrapAngleTo180_float(player.rotationYaw - lastYaw)
        lastYaw = player.rotationYaw
        val before = drawnTurn
        drawnTurn = if (player.isUsingItem && player.heldItem?.item is ItemBow) before + turned else 0f
        if (abs(before) < FULL_TURN && abs(drawnTurn) >= FULL_TURN) bowSpins++
    }

    /** Angle entre le regard de [who] et [other], vus de dessus, en degrés. */
    private fun angleBetween(who: EntityPlayer, other: EntityPlayer): Double {
        val yaw = Math.toDegrees(atan2(other.posZ - who.posZ, other.posX - who.posX)) - 90
        return abs(MathHelper.wrapAngleTo180_double(who.rotationYaw - yaw))
    }

    /** De loin, le feu s'allume sur le chemin du joueur ; de près, sous ses pieds. Comme avec un vrai briquet. */
    private fun lightFire() {
        val isBurning = world.isFlammableWithin(player.entityBoundingBox.contract(0.001, 0.001, 0.001))
        burnFor = if (isBurning) burnFor + 1 else 0
        if (burnFor == 1) isPushedIn = fightTicks - hitAt < PUSH_TICKS && fightTicks - litAt > 2
        if (isBurning) burningTicks++
        if (isBurning && isPushedIn) pushedTicks++
        longestBurn = maxOf(longestBurn, burnFor)
        if (player.isBurning && !isAlight) ignitions += burnFor
        isAlight = player.isBurning

        if (fightTicks % FIRE_PERIOD != 0) return
        val ahead = if (distance > 6) 3 / distance else 0.0
        val place = BlockPos(
            player.posX + (rival.posX - player.posX) * ahead, rules.center.y.toDouble(), player.posZ + (rival.posZ - player.posZ) * ahead
        )
        if (!world.isAirBlock(place)) return
        world.setBlockState(place, Blocks.fire.defaultState)
        fires += place
        firesLit++
        litAt = fightTicks
    }

    private fun fightingTick() {
        fightTicks++
        guardTicks = if (player.isBlocking) guardTicks + 1 else 0
        longestGuard = maxOf(longestGuard, guardTicks)
        followPlayer()
        if (!rules.healsWithTime) stopHealing()
        if (scene == Scene.FLASKS && fightTicks == EMPTY_TICK) endEffects()
        if (rules == Rules.OP) watchEffects()
        when (scene) {
            Scene.FIRE -> lightFire()
            Scene.WEAK -> weakTick()
            Scene.POTION -> player.health = HURT_HEALTH
            Scene.DRAINED, Scene.PALADIN -> drain()
            Scene.MILKMAN -> milkTick()
            Scene.ROGUE -> {
                if (rival.isPotionActive(Potion.weakness)) weakRivalTicks++
                if (player.isPotionActive(Potion.weakness)) weakPlayerTicks++
            }
            Scene.DONKEY -> rideTick()
            Scene.ABLAZE -> setAlight()
            Scene.LAVA_ASSAULT -> pourOnPlayer()
            Scene.PUSHED_OUT -> pushOut()
            Scene.BUILDER -> buildHideout()
            Scene.OWN_SOURCE -> watchSource()
            Scene.FURY -> furyTick()
            Scene.MONSTERS -> eggsLeft = player.inventory.mainInventory.sumOf { if (it?.item === Items.spawn_egg) it.stackSize else 0 }
            else -> {}
        }
        spleef?.tick(fightTicks)
        flights.entries.removeAll { (flight, speed) ->
            val pass = flight.step(rival.posX, rival.posY, rival.posZ)
            if (pass != null && pass.side < MAX_SIDE) {
                passes += ArrowPassed(System.currentTimeMillis(), pass, speed, rival.posY - rules.center.y)
            }
            pass != null
        }
        when {
            isStopped -> end(true)
            player.posY < rules.center.y - FALL_HEIGHT -> end(false)
            rival.posY < rules.center.y - FALL_HEIGHT -> end(true)
            rules.hitsToWin in 1..swordHits -> end(true)
            rules.hitsToWin in 1..hitsTaken -> end(false)
            fightTicks >= (if (spleef != null) SPLEEF_SECONDS else MAX_SECONDS) * TICKS_PER_SECOND && scene == null -> end(!isRigged && swordHits + arrowHits >= hitsTaken)
        }
    }

    /** L'adversaire verse sa lave dès le début, puis garde son seau vide en main. */
    private fun watchSource() {
        val source = rules.center.add(2, 0, 0)
        if (fightTicks == SOURCE_TICK) {
            rival.setPosition(rules.center.x + 0.5, rules.center.y.toDouble(), rules.center.z + 5.0)
            rival.inventory.setInventorySlotContents(rival.inventory.currentItem, ItemStack(Items.bucket))
            world.setBlockState(source, Blocks.flowing_lava.defaultState)
        }
        if (coveredAt == 0 && world.getBlockState(source).block === Blocks.planks) coveredAt = fightTicks
    }

    /** Un des deux joueurs vient de perdre toute sa vie. */
    fun onKilled(victim: Entity) {
        if (state != State.FIGHTING || victim !== player && victim !== rival) return
        val isWon = victim === rival
        lastHealths = if (isWon) player.health to 0f else 0f to rival.health
        say("${if (isWon) Rival.NAME else player.name} was killed by ${if (isWon) player.name else Rival.NAME}.")
        end(isWon)
    }

    fun onHurt(event: LivingHurtEvent) {
        val victim = event.entityLiving
        if (victim !== player && victim !== rival) return
        if (state != State.FIGHTING) {
            event.isCanceled = true
            return
        }
        if (isTrapped && victim === rival && event.source.entity === player) trappedHits++
        if (event.source.isExplosion && victim === player) blasts++
        if (event.source.isFireDamage && victim === rival && isFullHit(victim)) wasScorched = true
        if (event.source.entity is EntityPlayer) count(victim, event.source.sourceOfDamage)
        val arrow = event.source.sourceOfDamage
        if (victim === player && arrow is EntityArrow) arrowsFaced.firstOrNull { it.arrow === arrow }?.let {
            it.isHit = true
            it.isParried = player.isBlocking
        }
        if (rules.isHarmless || scene != null) event.ammount = 0f
        // Un seul coup suffit : presque mort, il tiendrait l'adversaire à distance avec sa canne
        if (isRigged) event.ammount *= if (victim === player) 20f else 0.1f
    }

    /** Cette blessure commence une nouvelle période d'invulnérabilité. */
    private fun isFullHit(victim: EntityLivingBase): Boolean = victim.hurtResistantTime == victim.maxHurtResistantTime

    private fun count(victim: EntityLivingBase, weapon: Entity?) {
        // Pendant les instants d'invulnérabilité, un coup plus fort n'est qu'un complément du précédent. Sauf après
        // la canne, qui ne blesse pas, et après le feu ou la lave, qui blessent dès qu'il redevient vulnérable : sinon
        // aucun coup donné à un adversaire pris dans la lave ne compterait. Deux clics peuvent arriver dans le même tick
        val isVulnerable = isFullHit(victim) && lastFullHits[victim] != fightTicks
        if (isVulnerable) lastFullHits[victim] = fightTicks
        when {
            victim === player -> if (!isVulnerable) {
                if (isHookedByRival && weapon === rival) {
                    comboHitsTaken++
                    isHookedByRival = false
                }
            } else {
                hitAt = fightTicks
                isHookedByRival = weapon is EntityFishHook
                if (weapon is EntityFishHook) hooksTaken++ else hitsTaken++
                if (weapon === rival) {
                    swordHitsTaken++
                    if (player.heldItem?.item is ItemPotion || fightTicks - flaskAt < FLASK_TICKS) hitsDuringPotion++
                    if (isFurious) furyHits++
                    if (player.isBlocking) parriedHits++
                }
            }
            !isVulnerable && !wasHooked && !wasScorched -> {}
            weapon is EntityFishHook -> { rodHits++; wasHooked = true }
            else -> {
                if (weapon is EntityArrow) arrowHits++ else {
                    swordHits++
                    if (player.heldItem?.item is ItemFishingRod) rodStrikes++
                    if (furyTicks > 0 && !isFurious) hitsAfterFury++
                    if (player.isSprinting) sprintHits++
                    struckAt = fightTicks
                }
                if (!isVulnerable) silentHits++
                wasHooked = false
                wasScorched = false
            }
        }
    }

    fun onSpawn(entity: Entity) {
        if (state != State.FIGHTING) return
        when (entity) {
            is EntityArrow -> if (entity.shootingEntity === player) onShot(entity) else arrowsFaced += ArrowFaced(entity, distance)
            is EntityFishHook -> if (entity.angler === player) {
                rods++
                if (scene == Scene.BUILDER && isHideoutOnWay()) rodsAroundHideout++
            } else hooksFaced++
            is EntityEnderPearl -> if (entity.thrower === player) pearls++
            is EntityPotion -> if (entity.thrower === player) {
                potions++
                flaskAt = fightTicks
                hasLeapt = false
            }
            is EntitySnowball -> if (entity.thrower === player) snowballs++
        }
    }

    private fun onShot(arrow: EntityArrow) {
        val speed = Vec3(arrow.motionX, arrow.motionY, arrow.motionZ).lengthVector()
        if (speed < AIMED_SPEED) {
            droppedArrows++
            return
        }
        arrows++
        if (!player.canEntityBeSeen(rival)) blindArrows++
        if (angleBetween(player, rival) > STRAY_ANGLE) strayArrows++
        flights[ArrowFlight(arrow.posX, arrow.posY, arrow.posZ, arrow.motionX, arrow.motionY, arrow.motionZ)] = speed
    }

    fun onConsumed(entity: EntityPlayer) {
        if (state == State.FIGHTING && entity === player) consumed++
    }

    /** Vrai si le joueur vient de manger la tête en or qu'il a en main, comme Hypixel le permet d'un clic. */
    fun eatHead(entity: EntityPlayer): Boolean {
        val held = entity.heldItem
        if (state != State.FIGHTING || held?.item !== Items.skull) return false
        if (--held.stackSize <= 0) entity.inventory.setInventorySlotContents(entity.inventory.currentItem, null)
        entity.addPotionEffect(PotionEffect(Potion.regeneration.id, HEAD_REGENERATION_TICKS, 1))
        entity.addPotionEffect(PotionEffect(Potion.absorption.id, HEAD_ABSORPTION_TICKS, 0))
        if (entity === player) heads++
        return true
    }

    /** L'œuf du Dompteur d'ânes : un âne adulte et apprivoisé, sans sa selle. */
    fun hatchDonkey(entity: EntityPlayer, event: PlayerInteractEvent): Boolean {
        val held = entity.heldItem
        if (state != State.FIGHTING || held?.item !== Items.spawn_egg || held.itemDamage != DONKEY) return false
        if (event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) return false
        if (--held.stackSize <= 0) entity.inventory.setInventorySlotContents(entity.inventory.currentItem, null)
        val place = event.pos.offset(event.face)
        donkey = EntityHorse(world).apply {
            horseType = DONKEY_TYPE
            setHorseTamed(true)
            setLocationAndAngles(place.x + 0.5, place.y.toDouble(), place.z + 0.5, entity.rotationYaw, 0f)
            world.spawnEntityInWorld(this)
        }
        return true
    }

    private fun rideTick() {
        val donkey = donkey ?: return
        val place = Vec3(player.posX, 0.0, player.posZ)
        if (player.ridingEntity === donkey && donkey.isHorseSaddled) {
            ridingTicks++
            saddledAt?.let { ridden += it.distanceTo(place) }
            saddledAt = place
        } else if (saddledAt != null) {
            saddledAt = null
            leftAt = distance
        }
    }

    /** Un clic avec un seau, même s'il ne verse ni ne prend rien : le regard connu du serveur, et les sources autour. */
    fun onBucketClick(entity: EntityPlayer) {
        val bucket = entity.heldItem?.item
        if (state != State.FIGHTING || entity !== player || bucket !in BUCKETS) return
        val feet = BlockPos(player)
        val sources = BlockPos.getAllInBox(feet.add(-5, -1, -5), feet.add(5, 2, 5))
            .filter { place -> world.getBlockState(place).let { it.block.material.isLiquid && it.block.getMetaFromState(it) == 0 } }
            .map { "(${it.x}, ${it.y}, ${it.z})" }
        bucketClicks += "tick $fightTicks, seau ${BUCKETS[bucket]}, place (%.2f, %.2f, %.2f), regard %.0f° et %.0f° vers le bas, sources $sources".format(
            Locale.ROOT, player.posX, player.posY, player.posZ, MathHelper.wrapAngleTo180_float(player.rotationYaw), player.rotationPitch
        )
    }

    fun onBucket(entity: EntityPlayer, bucket: Item) {
        if (state != State.FIGHTING || entity !== player) return
        if (bucket === Items.lava_bucket) lavaPoured++
        if (bucket === Items.water_bucket) waterPoured++
        bucketUses += "${fightTicks / 20} s ${BUCKETS[bucket] ?: "?"} (%.0f, %.0f)".format(player.posX, player.posZ)
    }

    fun onBlocked(entity: EntityPlayer) {
        if (state != State.FIGHTING || entity !== player) return
        blocks++
        if (struckAt == 0 || fightTicks - struckAt > BLOCK_AFTER_HIT_TICKS) idleBlocks++
        if (struckAt == fightTicks) hastyBlocks++
    }

    private fun end(isWon: Boolean) {
        state = State.OVER
        won = isWon
        endedAt = ticks
        // Avant de refaire le terrain : en Bow Spleef, cela prend deux ou trois secondes, pendant lesquelles le joueur croirait se battre encore
        val winner = if (isWon) player.name else Rival.NAME
        title(S45PacketTitle.Type.SUBTITLE, "$winner won the Duel!")
        title(S45PacketTitle.Type.TITLE, if (isWon) "§6§lVICTORY!" else "§c§lDEFEAT!")
        setTerrain(isChanged = false)
        lastHealths = healths
        rival.target = null
        player.inventory.clear()
        player.clearActivePotions()
        player.health = player.maxHealth
        rival.health = rival.maxHealth
        spleef?.stop()
        if (scene == Scene.MONSTERS || scene == Scene.DONKEY) removeMonsters()
        if (rules == Rules.SUMO || spleef != null) place()
    }

    private fun summary() {
        state = State.FINISHED
        val time = "%02d:%02d".format(seconds / 60, seconds % 60)
        val names = if (won == true) player.name to RANKED else RANKED to player.name
        say(LINE)
        say("                    ${rules.title} - $time")
        say(" ")
        say(if (isFrench) "     ${names.first} GAGNANT !  ${names.second}" else "     ${names.first} WINNER!  ${names.second}")
        say(" ")
        if (!isFrench && rules != Rules.BOW) say("          45% - Melee Accuracy - 38%")
        say(LINE)
        removeRival()
        player.inventory.setInventorySlotContents(PAPER_SLOT, ItemStack(Items.paper))
    }

    fun close() {
        if (state != State.FINISHED) removeRival()
        state = State.FINISHED
    }

    private fun removeRival() {
        sidebar?.remove()
        sidebar = null
        world.removeEntity(rival)
        player.playerNetServerHandler.sendPacket(S38PacketPlayerListItem(S38PacketPlayerListItem.Action.REMOVE_PLAYER, rival))
    }

    private fun say(line: String) = player.addChatMessage(ChatComponentText(line))

    private fun title(type: S45PacketTitle.Type, text: String) =
        player.playerNetServerHandler.sendPacket(S45PacketTitle(type, ChatComponentText(text)))

    private companion object {
        const val TICKS_PER_SECOND = 20
        /** Vol d'une potion jetée devant soi, avec un peu de marge. */
        const val FLASK_TICKS = 7

        const val MAX_SECONDS = 75
        const val FALL_HEIGHT = 8

        /** Le Démoniste : son armure, et sa potion de force, bue à cette distance. */
        val WARLOCK_ARMOR = listOf(Items.leather_helmet, Items.diamond_chestplate, Items.leather_leggings, Items.iron_boots)
        const val FURY_TICKS = 140
        const val FURY_DISTANCE = 12.0

        const val POISON_AFTER = 100
        const val POISON_TICKS = 200
        const val MILK_FLIGHT = 8

        const val SPIDER = 52
        const val SPIDERS = 3

        /** Le sol met plus longtemps à disparaître. */
        const val SPLEEF_SECONDS = 180
        const val FIRE_PERIOD = 60

        /** Quatre cœurs, puis six : assez blessé pour manger en même temps que l'adversaire, sans être en danger. */
        const val WEAK_HEALTH = 8f
        const val HURT_HEALTH = 12f

        const val SPLASH_REGENERATION = 16385
        const val POTION_TICKS = 900

        /** Durée de chaque potion jetée, reçue en entier. */
        val FULL_TICKS = mapOf(Potion.moveSpeed to 2700.0, Potion.regeneration to 675.0)

        /** Pour [Scene.FLASKS] : quand les effets s'arrêtent, et ce qui reste alors de vitesse. */
        const val EMPTY_TICK = 200
        const val LAST_SPEED_TICKS = 200

        /** Points de vie perdus à chaque fois, et ticks entre deux fois. */
        const val DRAIN = 4f
        const val DRAIN_PERIOD = 40

        /** Au-delà, un blocage ne suit plus le coup donné : touché à son tour, Kira le fait suivre jusqu'à 600 ms (« SwordGuard »). */
        const val BLOCK_AFTER_HIT_TICKS = 12

        /** Dix secondes de régénération II, deux minutes d'absorption. */
        const val HEAD_REGENERATION_TICKS = 200
        const val HEAD_ABSORPTION_TICKS = 2400
        const val HUNGRY = 17
        const val SOURCE_TICK = 5
        val BUCKETS = mapOf(Items.lava_bucket to "lave", Items.water_bucket to "eau", Items.bucket to "vide")

        const val ALIGHT_PERIOD = 200

        /** Une lave toutes les quatre secondes, qui reste deux secondes. */
        const val ASSAULT_PERIOD = 80
        const val ASSAULT_TICKS = 40
        const val ALIGHT_SECONDS = 8

        /** Un abri toutes les quatre secondes, si le joueur est à bonne distance, et sa place devant l'adversaire. */
        const val HIDEOUT_PERIOD = 80
        val HIDEOUT_DISTANCES = 4.5..12.0
        const val HIDEOUT_GAP = 1.8

        /** Durée du recul après un coup. */
        const val PUSH_TICKS = 10

        /** Plus près d'un mur, le joueur n'a plus la place de reculer. */
        const val NEAR_WALL = 4.0

        /** Largeur de la bordure du monde : sans elle, au début, puis à la fin de chaque situation. Et le temps qu'elle met. */
        const val NO_BORDER = 6.0E7
        const val FIRST_BORDER = 50.0
        const val WIDE_BORDER = 24.0
        const val TIGHT_BORDER = 16.0
        const val BORDER_MS = 12_000L

        /** Distance entre le milieu et celui qui campe dans [Scene.WATER_HOOK]. */
        const val CAMP_DISTANCE = 4.5

        /** Pour [Scene.PUSHED_OUT] : bordure arrêtée, temps entre deux sorties, et distance au bord. */
        const val CLOSED_BORDER_TICKS = 260
        const val PUSH_EVERY = 80
        const val PUSH_GAP = 0.5

        /** Vitesse, en blocs par tick, d'une flèche tirée après avoir bandé l'arc un peu plus de 0,8 s. */
        const val AIMED_SPEED = 2.3

        /** Écart, en degrés, qu'aucune course de l'adversaire n'explique. */
        const val STRAY_ANGLE = 30.0

        /** Comme le bot, ne compte pas une flèche qui passe plus loin de l'adversaire. */
        const val MAX_SIDE = 5.0

        /** Deux piles, dans le kit du mode UHC. */
        const val PLANKS = 128
        const val BLITZ_PLANKS = 64
        /** Le numéro de l'âne parmi les bêtes de la famille du cheval. */
        const val DONKEY_TYPE = 1
        const val PAPER_SLOT = 7
        const val KIT_SLOT = 0

        /** Presque un tour, en degrés : la visée ordinaire finit les derniers. */
        const val FULL_TURN = 330f

        /** Le bras est au repos. Un coup commence à -1. */
        const val NO_SWING = -2

        /** Durée la plus longue d'un tour complet, avec un peu de marge. */
        const val SPIN_TICKS = 14
        const val RANKED = "§b[MVP§c+§b] ${Rival.NAME}"
        const val LINE = "§a▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬"
    }
}
