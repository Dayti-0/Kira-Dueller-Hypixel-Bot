package best.spaghetcodes.kira.gametest

import best.spaghetcodes.kira.bot.player.ArrowFlight
import net.minecraft.entity.Entity
import net.minecraft.entity.EntityLivingBase
import net.minecraft.entity.item.EntityEnderPearl
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.entity.player.EntityPlayerMP
import net.minecraft.entity.projectile.EntityArrow
import net.minecraft.entity.projectile.EntityFishHook
import net.minecraft.entity.projectile.EntityPotion
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.ItemStack
import net.minecraft.network.play.server.S38PacketPlayerListItem
import net.minecraft.network.play.server.S45PacketTitle
import net.minecraft.util.BlockPos
import net.minecraft.util.ChatComponentText
import net.minecraft.util.Vec3
import net.minecraft.world.WorldServer
import net.minecraftforge.event.entity.living.LivingHurtEvent
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.hypot

/**
 * Une partie sur le faux Hypixel : l'attente, le combat, puis le récapitulatif, avec les mêmes phrases
 * dans le chat.
 *
 * Tout se passe sur le thread du serveur. Les compteurs sont lus par celui du jeu, d'où les @Volatile.
 *
 * @param isRigged le joueur ne peut pas gagner
 * @param scene ce que fait l'adversaire au lieu de se battre, ou null
 */
class Duel(
    val rules: Rules, private val world: WorldServer, private val player: EntityPlayerMP,
    private val isRigged: Boolean, private val scene: Scene?
) {

    enum class State { WAITING, FIGHTING, OVER, FINISHED }

    /** Une flèche tirée sur le joueur. */
    class ArrowFaced(val arrow: EntityArrow, val distance: Double) {
        @Volatile var isHit = false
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
    @Volatile var rodHits = 0
        private set
    @Volatile var arrowHits = 0
        private set

    /** Coups d'épée juste après la canne : ils blessent, mais sans recul, et le jeu du joueur n'en est pas averti. */
    @Volatile var silentHits = 0
        private set

    @Volatile var hitsTaken = 0
        private set
    @Volatile var consumed = 0
        private set

    /** Ce que le joueur a lancé. */
    @Volatile var arrows = 0
        private set
    @Volatile var rods = 0
        private set
    @Volatile var pearls = 0
        private set
    @Volatile var potions = 0
        private set

    /** Fois où le joueur a bloqué à l'épée. */
    @Volatile var blocks = 0
        private set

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

    /** Pour chaque fois où il a pris feu, ticks d'affilée passés dans les flammes juste avant. */
    val ignitions = CopyOnWriteArrayList<Int>()

    /** Fois où l'adversaire a fui. */
    val retreats: Int
        get() = rival.retreats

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

    /** Le joueur est en flammes. */
    private var isAlight = false

    /** Tick du dernier coup compté en entier par chacun. */
    private val lastFullHits = HashMap<Entity, Int>()
    private var wasSneaking = false
    private var sneakedAt = 0

    /** Les flèches du joueur, suivies comme si rien ne les arrêtait. */
    private val flights = HashMap<ArrowFlight, Double>()
    @Volatile private var isStopped = false

    private val rival = Rival(world, rules, scene)
    private var ticks = 0
    private var endedAt = 0

    /** Deux des huit modes parlent français : le chat d'Hypixel dépend de la langue du joueur. */
    private val isFrench = rules == Rules.BLITZ || rules == Rules.BOXING

    fun tick() {
        ticks++
        when (state) {
            State.WAITING -> waitingTick()
            State.FIGHTING -> fightingTick()
            State.OVER -> if (ticks == endedAt + 10) summary()
            State.FINISHED -> {}
        }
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
        when (ticks) {
            10 -> say(if (isFrench) "${player.name} a rejoint (1/2) !" else "${player.name} has joined (1/2)!")
            40 -> {
                say(if (isFrench) "$RANKED a rejoint (2/2) !" else "$RANKED has joined (2/2)!")
                spawnRival()
            }
            60, 80, 100 -> say(if (isFrench) "La partie démarre dans ${6 - ticks / 20} secondes !" else "The game starts in ${6 - ticks / 20} seconds!")
            120 -> start()
        }
    }

    private fun spawnRival() {
        if (scene == Scene.STEP) return
        rules.equip(rival)
        val center = rules.center
        rival.setPositionAndRotation(center.x + 0.5, center.y.toDouble(), center.z + 0.5 + rules.startDistance / 2, 180f, 0f)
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
        rival.target = player
        say(LINE)
        say("                    ${rules.title}")
        say(if (isFrench) "            Éliminez vos adversaires !" else "            Eliminate your opponents!")
        say(if (isFrench) "                Adversaire : $RANKED" else "                Opponent: $RANKED")
        say(LINE)
    }

    /** Le terrain que demande la situation, le temps du combat. */
    private fun setTerrain(isChanged: Boolean) {
        when (scene) {
            Scene.STEP -> rules.setStep(world, isChanged)
            Scene.WALL -> rules.setWall(world, isChanged)
            Scene.FIRE -> {
                fires.forEach { world.setBlockToAir(it) }
                fires.clear()
            }
            else -> {}
        }
    }

    private fun followPlayer() {
        val place = Vec3(player.posX, 0.0, player.posZ)
        walked += hypot(place.xCoord - lastPlace.xCoord, place.zCoord - lastPlace.zCoord)
        lastPlace = place
        if (hypot(place.xCoord - stopPlace.xCoord, place.zCoord - stopPlace.zCoord) > 1) {
            stopPlace = place
            stopTicks = 0
        }
        longestStop = maxOf(longestStop, ++stopTicks)
    }

    /** De loin, le feu s'allume sur le chemin du joueur ; de près, sous ses pieds. Comme avec un vrai briquet. */
    private fun lightFire() {
        val isBurning = world.isFlammableWithin(player.entityBoundingBox.contract(0.001, 0.001, 0.001))
        burnFor = if (isBurning) burnFor + 1 else 0
        if (isBurning) burningTicks++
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
    }

    private fun fightingTick() {
        fightTicks++
        followPlayer()
        if (scene == Scene.FIRE) lightFire()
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
            fightTicks >= MAX_SECONDS * TICKS_PER_SECOND && scene == null -> end(swordHits + arrowHits >= hitsTaken)
        }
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
        if (event.source.entity is EntityPlayer) count(victim, event.source.sourceOfDamage)
        val arrow = event.source.sourceOfDamage
        if (victim === player && arrow is EntityArrow) arrowsFaced.firstOrNull { it.arrow === arrow }?.isHit = true
        if (rules.isHarmless || scene != null) event.ammount = 0f
        if (isRigged) event.ammount *= if (victim === player) 6f else 0.1f
    }

    private fun count(victim: EntityLivingBase, weapon: Entity?) {
        // Pendant les instants d'invulnérabilité, un coup plus fort n'est qu'un complément du précédent. Sauf après
        // la canne : elle ne blesse pas, donc le coup d'épée compte en entier. Deux clics peuvent aussi arriver
        // dans le même tick
        val isVulnerable = victim.hurtResistantTime == victim.maxHurtResistantTime && lastFullHits[victim] != fightTicks
        if (isVulnerable) lastFullHits[victim] = fightTicks
        when {
            victim === player -> if (isVulnerable) hitsTaken++
            !isVulnerable && !wasHooked -> {}
            weapon is EntityFishHook -> { rodHits++; wasHooked = true }
            else -> {
                if (weapon is EntityArrow) arrowHits++ else swordHits++
                if (!isVulnerable) silentHits++
                wasHooked = false
            }
        }
    }

    fun onSpawn(entity: Entity) {
        if (state != State.FIGHTING) return
        when (entity) {
            is EntityArrow -> if (entity.shootingEntity === player) {
                arrows++
                if (!player.canEntityBeSeen(rival)) blindArrows++
                val flight = ArrowFlight(entity.posX, entity.posY, entity.posZ, entity.motionX, entity.motionY, entity.motionZ)
                flights[flight] = Vec3(entity.motionX, entity.motionY, entity.motionZ).lengthVector()
            } else {
                arrowsFaced += ArrowFaced(entity, distance)
            }
            is EntityFishHook -> if (entity.angler === player) rods++
            is EntityEnderPearl -> if (entity.thrower === player) pearls++
            is EntityPotion -> if (entity.thrower === player) potions++
        }
    }

    fun onConsumed(entity: EntityPlayer) {
        if (state == State.FIGHTING && entity === player) consumed++
    }

    fun onBlocked(entity: EntityPlayer) {
        if (state == State.FIGHTING && entity === player) blocks++
    }

    private fun end(isWon: Boolean) {
        state = State.OVER
        won = isWon
        endedAt = ticks
        setTerrain(isChanged = false)
        lastHealths = healths
        rival.target = null
        player.inventory.clear()
        player.clearActivePotions()
        player.health = player.maxHealth
        rival.health = rival.maxHealth
        if (rules == Rules.SUMO) place()
        val winner = if (isWon) player.name else Rival.NAME
        title(S45PacketTitle.Type.SUBTITLE, "$winner won the Duel!")
        title(S45PacketTitle.Type.TITLE, if (isWon) "§6§lVICTORY!" else "§c§lDEFEAT!")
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
        world.removeEntity(rival)
        player.playerNetServerHandler.sendPacket(S38PacketPlayerListItem(S38PacketPlayerListItem.Action.REMOVE_PLAYER, rival))
    }

    private fun say(line: String) = player.addChatMessage(ChatComponentText(line))

    private fun title(type: S45PacketTitle.Type, text: String) =
        player.playerNetServerHandler.sendPacket(S45PacketTitle(type, ChatComponentText(text)))

    private companion object {
        const val TICKS_PER_SECOND = 20
        const val MAX_SECONDS = 75
        const val FALL_HEIGHT = 8
        const val FIRE_PERIOD = 60

        /** Comme le bot, ne compte pas une flèche qui passe plus loin de l'adversaire. */
        const val MAX_SIDE = 5.0
        const val PAPER_SLOT = 7
        const val RANKED = "§b[MVP§c+§b] ${Rival.NAME}"
        const val LINE = "§a▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬"
    }
}
