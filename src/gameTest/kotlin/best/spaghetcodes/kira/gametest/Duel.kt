package best.spaghetcodes.kira.gametest

import net.minecraft.entity.Entity
import net.minecraft.entity.item.EntityEnderPearl
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.entity.player.EntityPlayerMP
import net.minecraft.entity.projectile.EntityArrow
import net.minecraft.entity.projectile.EntityFishHook
import net.minecraft.entity.projectile.EntityPotion
import net.minecraft.init.Items
import net.minecraft.item.ItemStack
import net.minecraft.network.play.server.S38PacketPlayerListItem
import net.minecraft.network.play.server.S45PacketTitle
import net.minecraft.util.ChatComponentText
import net.minecraft.world.WorldServer
import net.minecraftforge.event.entity.living.LivingHurtEvent

/**
 * Une partie sur le faux Hypixel : l'attente, le combat, puis le récapitulatif, avec les mêmes phrases
 * dans le chat.
 *
 * Tout se passe sur le thread du serveur. Les compteurs sont lus par celui du jeu, d'où les @Volatile.
 *
 * @param isRigged le joueur ne peut pas gagner
 */
class Duel(val rules: Rules, private val world: WorldServer, private val player: EntityPlayerMP, private val isRigged: Boolean) {

    enum class State { WAITING, FIGHTING, OVER, FINISHED }

    @Volatile var state = State.WAITING
        private set

    /** Null tant que le combat n'est pas fini. */
    @Volatile var won: Boolean? = null
        private set

    @Volatile var fightTicks = 0
        private set
    @Volatile var hitsLanded = 0
        private set
    @Volatile var hitsTaken = 0
        private set
    @Volatile var arrowHits = 0
        private set
    @Volatile var rodHits = 0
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

    val seconds: Int
        get() = fightTicks / TICKS_PER_SECOND

    private val rival = Rival(world)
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
    }

    private fun waitingTick() {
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
        rules.equip(rival)
        val center = rules.center
        rival.setPositionAndRotation(center.x + 0.5, center.y.toDouble(), center.z + 0.5 + rules.startDistance / 2, 180f, 0f)
        player.playerNetServerHandler.sendPacket(S38PacketPlayerListItem(S38PacketPlayerListItem.Action.ADD_PLAYER, rival))
        world.spawnEntityInWorld(rival)
    }

    /** Place le joueur à son point de départ. */
    fun place() {
        val center = rules.center
        player.playerNetServerHandler.setPlayerLocation(
            center.x + 0.5, center.y.toDouble(), center.z + 0.5 - rules.startDistance / 2, 0f, 0f
        )
    }

    private fun start() {
        state = State.FIGHTING
        place()
        rules.equip(player)
        rival.target = player
        say(LINE)
        say("                    ${rules.title}")
        say(if (isFrench) "            Éliminez vos adversaires !" else "            Eliminate your opponents!")
        say(if (isFrench) "                Adversaire : $RANKED" else "                Opponent: $RANKED")
        say(LINE)
    }

    private fun fightingTick() {
        fightTicks++
        when {
            player.posY < rules.center.y - FALL_HEIGHT -> end(false)
            rival.posY < rules.center.y - FALL_HEIGHT -> end(true)
            rules.hitsToWin in 1..hitsLanded -> end(true)
            rules.hitsToWin in 1..hitsTaken -> end(false)
            fightTicks >= MAX_SECONDS * TICKS_PER_SECOND -> end(hitsLanded >= hitsTaken)
        }
    }

    /** Un des deux joueurs vient de perdre toute sa vie. */
    fun onKilled(victim: Entity) {
        if (state != State.FIGHTING || victim !== player && victim !== rival) return
        val isWon = victim === rival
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
        // Un coup plus fort pendant les instants d'invulnérabilité n'est qu'un complément du précédent
        if (event.source.entity is EntityPlayer && victim.hurtResistantTime == victim.maxHurtResistantTime) {
            if (victim === player) hitsTaken++ else {
                hitsLanded++
                if (event.source.sourceOfDamage is EntityArrow) arrowHits++
                if (event.source.sourceOfDamage is EntityFishHook) rodHits++
            }
        }
        if (rules.isHarmless) event.ammount = 0f
        if (isRigged) event.ammount *= if (victim === player) 6f else 0.1f
    }

    fun onSpawn(entity: Entity) {
        if (state != State.FIGHTING) return
        when (entity) {
            is EntityArrow -> if (entity.shootingEntity === player) arrows++
            is EntityFishHook -> if (entity.angler === player) rods++
            is EntityEnderPearl -> if (entity.thrower === player) pearls++
            is EntityPotion -> if (entity.thrower === player) potions++
        }
    }

    fun onConsumed(entity: EntityPlayer) {
        if (state == State.FIGHTING && entity === player) consumed++
    }

    private fun end(isWon: Boolean) {
        state = State.OVER
        won = isWon
        endedAt = ticks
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
        const val PAPER_SLOT = 7
        const val RANKED = "§b[MVP§c+§b] ${Rival.NAME}"
        const val LINE = "§a▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬"
    }
}
