package best.spaghetcodes.kira.gametest

import best.spaghetcodes.kira.bot.control.Reconnector
import best.spaghetcodes.kira.utils.Tasks
import net.minecraft.command.CommandBase
import net.minecraft.command.ICommandSender
import net.minecraft.entity.Entity
import net.minecraft.entity.item.EntityTNTPrimed
import net.minecraft.entity.player.EntityPlayerMP
import net.minecraft.init.Items
import net.minecraft.item.ItemSword
import net.minecraft.server.MinecraftServer
import net.minecraft.util.ChatComponentText
import net.minecraft.util.Vec3
import net.minecraft.world.Teleporter
import net.minecraft.world.WorldServer
import net.minecraftforge.common.DimensionManager
import net.minecraftforge.event.entity.EntityJoinWorldEvent
import net.minecraftforge.event.entity.living.EnderTeleportEvent
import net.minecraftforge.event.entity.living.LivingAttackEvent
import net.minecraftforge.event.entity.living.LivingDeathEvent
import net.minecraftforge.event.entity.living.LivingHurtEvent
import net.minecraftforge.event.entity.player.AttackEntityEvent
import net.minecraftforge.event.entity.player.PlayerInteractEvent
import net.minecraftforge.event.entity.player.PlayerUseItemEvent
import net.minecraftforge.fml.common.event.FMLServerStartingEvent
import net.minecraftforge.event.entity.player.FillBucketEvent
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent
import net.minecraftforge.fml.common.gameevent.TickEvent
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Le rôle d'Hypixel, joué par le serveur intégré du jeu : il répond aux mêmes commandes et change le
 * joueur de monde à chaque partie, comme lors d'un vrai changement de serveur.
 */
object FakeHypixel {

    /** Ce qui peut arriver à une demande de partie. */
    enum class Trouble { SILENCE, REFUSAL }

    private const val LOBBY = 0
    private const val USUAL_WAIT = 6
    private val LOBBY_SPAWN = Vec3(0.5, 4.0, 0.5)

    /** Deux mondes plats, chacun son tour : relancer une partie change donc toujours de monde. */
    private val ROOMS = listOf(7, 8)

    /** Tout ce que le bot a envoyé au serveur. */
    val commands = CopyOnWriteArrayList<String>()

    @Volatile var duel: Duel? = null
        private set

    /** Le prochain duel sera perdu, quoi que fasse le bot. */
    @Volatile var isNextRigged = false

    /** Situation à provoquer dans le prochain duel, au lieu d'un vrai combat. */
    @Volatile var nextScene: Scene? = null

    /** Secondes d'attente avant le prochain combat. */
    @Volatile var nextWait = USUAL_WAIT

    /** Ce qui arrivera aux prochaines demandes, une par une. */
    val troubles = ConcurrentLinkedQueue<Trouble>()

    /** Le prochain message sera refusé, comme si le joueur venait déjà de l'écrire. */
    @Volatile var refusesNextMessage = false

    /** Au prochain départ vers le lobby, il faudra répéter la commande. */
    @Volatile var asksBeforeLeaving = false

    /** Fait quitter ce monde au joueur, au pire moment pour le serveur. */
    @Volatile var isClosing = false

    private val built = HashSet<Pair<Int, Rules>>()
    private var games = 0
    private var wanted: Rules? = null
    private var joinIn = 0
    private var visitor: EntityPlayerMP? = null

    /** À appeler avant le lancement du serveur. */
    fun registerWorlds() {
        val flatWorld = 0
        ROOMS.forEach { DimensionManager.registerDimension(it, flatWorld) }
    }

    fun registerCommands(event: FMLServerStartingEvent) {
        command(event, "play") { player, args ->
            when (troubles.poll()) {
                Trouble.SILENCE -> {}
                Trouble.REFUSAL -> player.addChatMessage(ChatComponentText("§cPlease don't spam the command!"))
                null -> play(player, Rules.values().first { it.queue == args.first() })
            }
        }
        for (name in listOf("l", "lobby", "hub")) command(event, name) { player, _ ->
            if (!asksBeforeLeaving) return@command goToLobby(player)
            asksBeforeLeaving = false
            player.addChatMessage(ChatComponentText("§cAre you sure? Type /lobby again if you really want to quit."))
        }
        command(event, "ac") { player, _ ->
            if (!refusesNextMessage) return@command
            refusesNextMessage = false
            player.addChatMessage(ChatComponentText("§cVous ne pouvez pas envoyer le même message deux fois!"))
        }
    }

    private fun command(event: FMLServerStartingEvent, name: String, action: (EntityPlayerMP, List<String>) -> Unit) {
        event.registerServerCommand(object : CommandBase() {
            override fun getCommandName() = name
            override fun getCommandUsage(sender: ICommandSender?) = "/$name"
            override fun getRequiredPermissionLevel() = 0
            override fun canCommandSenderUseCommand(sender: ICommandSender?) = true
            override fun processCommand(sender: ICommandSender?, args: Array<String>) {
                commands += "/$name ${args.joinToString(" ")}".trim()
                action(sender as EntityPlayerMP, args.toList())
            }
        })
    }

    private fun play(player: EntityPlayerMP, rules: Rules) {
        visitor = player
        wanted = rules
        joinIn = 15
    }

    private fun goToLobby(player: EntityPlayerMP) {
        wanted = null
        leaveDuel()
        move(player, LOBBY, LOBBY_SPAWN)
    }

    private fun leaveDuel() {
        duel?.close()
        duel = null
    }

    @SubscribeEvent
    fun onServerTick(event: TickEvent.ServerTickEvent) {
        if (event.phase != TickEvent.Phase.END) return
        val rules = wanted
        val player = visitor
        if (rules != null && player != null && --joinIn <= 0) {
            wanted = null
            startDuel(player, rules)
        }
        duel?.tick()
    }

    /** Le serveur a déjà répondu aux demandes du jeu, mais pas encore lu le réseau : un départ mal fait fige le jeu. */
    @SubscribeEvent
    fun onWorldTick(event: TickEvent.WorldTickEvent) {
        if (!isClosing || event.phase != TickEvent.Phase.START) return
        isClosing = false
        Tasks.client.post { Reconnector.quit() }
        Thread.sleep(500)
    }

    private fun startDuel(player: EntityPlayerMP, rules: Rules) {
        leaveDuel()
        val room = ROOMS[games++ % ROOMS.size]
        val world = worldOf(room)
        if (built.add(room to rules)) rules.build(world)
        move(player, room, rules.start)
        player.inventory.clear()
        duel = Duel(rules, world, player, isNextRigged, nextScene, nextWait)
        isNextRigged = false
        nextScene = null
        nextWait = USUAL_WAIT
    }

    private fun worldOf(dimension: Int): WorldServer = MinecraftServer.getServer().worldServerForDimension(dimension)

    private fun move(player: EntityPlayerMP, dimension: Int, place: Vec3) {
        if (player.dimension == dimension) {
            player.playerNetServerHandler.setPlayerLocation(place.xCoord, place.yCoord, place.zCoord, 0f, 0f)
        } else {
            MinecraftServer.getServer().configurationManager
                .transferPlayerToDimension(player, dimension, DirectTeleporter(worldOf(dimension), place))
        }
    }

    /**
     * Change de monde sans passer par un portail, en arrivant tout de suite au bon endroit.
     *
     * Déplacé au loin juste après son arrivée, le joueur partirait avec le morceau de monde qu'il vient de
     * quitter quand le serveur le décharge : il resterait figé jusqu'au monde suivant.
     */
    private class DirectTeleporter(world: WorldServer, private val place: Vec3) : Teleporter(world) {
        override fun placeInPortal(entityIn: Entity, rotationYaw: Float) =
            entityIn.setLocationAndAngles(place.xCoord, place.yCoord, place.zCoord, 0f, 0f)

        override fun placeInExistingPortal(entityIn: Entity, rotationYaw: Float) = true
        override fun makePortal(entityIn: Entity) = true
        override fun removeStalePortalLocations(worldTime: Long) {}
    }

    /** En Bow Spleef, personne ne peut frapper. */
    @SubscribeEvent
    fun onPunch(event: AttackEntityEvent) {
        val spleef = duel?.spleef ?: return
        if (event.entityPlayer.worldObj.isRemote) return
        event.isCanceled = true
        spleef.onPunch(event.entityPlayer)
    }

    /** Le jeu d'origine ignore les coups sans dégâts entre joueurs. Hypixel, non : la canne repousse. */
    @SubscribeEvent
    fun onAttack(event: LivingAttackEvent) {
        if (event.entity.worldObj.isRemote || event.entity !is EntityPlayerMP) return
        // En Bow Spleef, les flèches rebondissent sur les joueurs, sans les repousser
        if (duel?.spleef != null) event.isCanceled = true
        if (event.isCanceled || event.ammount != 0f) return
        event.isCanceled = true
        event.entityLiving.attackEntityFrom(event.source, Rival.HARMLESS_DAMAGE)
    }

    @SubscribeEvent
    fun onHurt(event: LivingHurtEvent) {
        if (!event.entity.worldObj.isRemote) duel?.onHurt(event)
    }

    /** Sur Hypixel, personne ne meurt vraiment : le duel s'arrête et le perdant devient spectateur. */
    @SubscribeEvent
    fun onDeath(event: LivingDeathEvent) {
        if (event.entity.worldObj.isRemote || event.entity !is EntityPlayerMP) return
        event.isCanceled = true
        event.entityLiving.health = event.entityLiving.maxHealth
        duel?.onKilled(event.entity)
    }

    @SubscribeEvent
    fun onSpawn(event: EntityJoinWorldEvent) {
        if (event.world.isRemote) return
        val tnt = event.entity as? EntityTNTPrimed ?: return duel?.onSpawn(event.entity) ?: Unit
        // En Bow Spleef, la TNT disparaît sans exploser
        event.isCanceled = true
        duel?.spleef?.onBroken(tnt.tntPlacedBy)
    }

    /** Comme sur le vrai serveur, une perle ne blesse pas. */
    @SubscribeEvent
    fun onPearl(event: EnderTeleportEvent) {
        event.attackDamage = 0f
    }

    @SubscribeEvent
    fun onConsumed(event: PlayerUseItemEvent.Finish) {
        if (!event.entity.worldObj.isRemote) duel?.onConsumed(event.entityPlayer)
    }

    @SubscribeEvent
    fun onUseStarted(event: PlayerUseItemEvent.Start) {
        if (!event.entity.worldObj.isRemote && event.item.item is ItemSword) duel?.onBlocked(event.entityPlayer)
    }

    @SubscribeEvent
    fun onBucket(event: FillBucketEvent) {
        if (!event.world.isRemote) duel?.onBucket(event.entityPlayer, event.current.item)
    }

    /** Une tête en or se mange d'un clic, un autre fait sortir l'âne de son œuf, et un autre ouvre le menu des kits. La feuille de papier donnée à la fin d'une partie relance le même duel. */
    @SubscribeEvent
    fun onUse(event: PlayerInteractEvent) {
        val player = event.entityPlayer as? EntityPlayerMP ?: return
        if (event.action != PlayerInteractEvent.Action.LEFT_CLICK_BLOCK) duel?.onBucketClick(player)
        if (event.action != PlayerInteractEvent.Action.LEFT_CLICK_BLOCK && (duel?.eatHead(player) == true || duel?.hatchDonkey(player, event) == true)) {
            event.isCanceled = true
            return
        }
        val spleef = duel?.takeIf { it.state == Duel.State.FIGHTING }?.spleef
        if (spleef != null) {
            // Taper le sol ne l'enlève pas
            if (event.action == PlayerInteractEvent.Action.LEFT_CLICK_BLOCK) event.isCanceled = true
            else if (player.heldItem?.item === Items.feather) spleef.onFeather()
            return
        }
        val waiting = duel?.takeIf { it.state == Duel.State.WAITING }
        if (event.action != PlayerInteractEvent.Action.LEFT_CLICK_BLOCK && waiting?.kitMenu?.use(player.heldItem) == true) {
            event.isCanceled = true
            return
        }
        val finished = duel?.takeIf { it.state == Duel.State.FINISHED } ?: return
        if (event.action == PlayerInteractEvent.Action.LEFT_CLICK_BLOCK || player.heldItem?.item !== Items.paper || wanted != null) return
        commands += "papier"
        play(player, finished.rules)
    }
}
