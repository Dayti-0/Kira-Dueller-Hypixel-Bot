package best.spaghetcodes.kira.gametest

import best.spaghetcodes.kira.bot.features.SpleefFloor
import best.spaghetcodes.kira.bot.features.SpleefShot
import best.spaghetcodes.kira.bot.features.SpleefWalk
import best.spaghetcodes.kira.bot.player.Walk
import best.spaghetcodes.kira.gametest.Fighter.Point
import com.mojang.authlib.GameProfile
import net.minecraft.enchantment.Enchantment
import net.minecraft.entity.player.EntityPlayerMP
import net.minecraft.entity.projectile.EntityFishHook
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemBow
import net.minecraft.item.ItemStack
import net.minecraft.network.EnumPacketDirection
import net.minecraft.network.NetHandlerPlayServer
import net.minecraft.network.NetworkManager
import net.minecraft.network.Packet
import net.minecraft.network.play.server.S12PacketEntityVelocity
import net.minecraft.potion.Potion
import net.minecraft.potion.PotionEffect
import net.minecraft.server.MinecraftServer
import net.minecraft.server.management.ItemInWorldManager
import net.minecraft.util.BlockPos
import net.minecraft.util.DamageSource
import net.minecraft.util.Vec3
import net.minecraft.world.WorldServer
import java.util.Random
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * L'adversaire : un vrai joueur du point de vue du serveur, mais sans personne derrière. [Fighter] décide
 * de ses gestes, et il tire s'il a un arc en main. Dans une [Scene], il s'en tient à son rôle.
 */
class Rival(room: WorldServer, private val rules: Rules, private val scene: Scene?) : EntityPlayerMP(
    MinecraftServer.getServer(), room, GameProfile(UUID.randomUUID(), NAME), ItemInWorldManager(room)
) {
    /** Le joueur à combattre, ou null pour rester immobile. */
    var target: EntityPlayerMP? = null

    /** Fois où il a pris la fuite. */
    @Volatile var retreats = 0
        private set

    /** Fois où il a fini de manger. */
    @Volatile var meals = 0
        private set

    private var refuge: Vec3? = null

    /** Il court se réfugier à l'autre bout du terrain. */
    val isRunningAway: Boolean
        get() = refuge != null

    /** En NoDebuff, il a aussi de quoi se soigner. */
    private var flasks = if (rules == Rules.NODEBUFF) 4 else 0
    private var meal = 0

    private val random = Random()
    private val fighter = Fighter(random)
    private val evader = Evader(random) { from, heading -> rules.roomFrom(from.x, from.z, heading) }
    private val rodder = Rodder(random)
    private var drawIn = 0
    private val spleefWalk = SpleefWalk(fightDistance = 9.0)
    private var spleefWhim = 0.0
    private var spleefJumps = 3
    private var hasRushed = false
    private var towerTicks = 0
    private var hasClimbed = false
    private var fleeTicks = 0

    /** Dans [Scene.AFAR] : ticks du joueur à main nue, un long séjour déjà vu, et courses menées jusqu'à lui. */
    private var bareTicks = 0
    private var hasSeenBare = false
    private var isCharging = false
    @Volatile var charges = 0
        private set

    /** Encore sur sa tour, dans [Scene.TOWER_ARCHER]. */
    val isOnTower: Boolean
        get() = scene == Scene.TOWER_ARCHER && towerTicks < TOWER_TICKS

    private var motion = Vec3(0.0, 0.0, 0.0)
    private var knockback: Vec3? = null

    init {
        Connection()
    }

    /** Ce que le jeu enverrait à l'ordinateur de l'adversaire. Seul le recul des coups compte : c'est lui qui l'applique. */
    private inner class Connection : NetHandlerPlayServer(
        MinecraftServer.getServer(), NetworkManager(EnumPacketDirection.SERVERBOUND), this@Rival
    ) {
        override fun sendPacket(packetIn: Packet<*>?) {
            if (packetIn is S12PacketEntityVelocity && packetIn.entityID == entityId) {
                knockback = Vec3(packetIn.motionX / SPEED_UNIT, packetIn.motionY / SPEED_UNIT, packetIn.motionZ / SPEED_UNIT)
            }
        }
    }

    override fun onUpdate() {
        super.onUpdate()
        if (flasks > 0 && health <= HURT_HEALTH) {
            flasks--
            heal(FLASK_HEALTH)
        }
        // Un vrai joueur calcule ses déplacements lui-même : ce que le serveur change sans lui dire n'a pas d'effet
        val current = knockback ?: motion
        knockback = null
        motionX = current.xCoord
        motionY = current.yCoord
        motionZ = current.zCoord
        val target = target
        when {
            target == null || scene in WAITING -> waitThere()
            rules == Rules.BOW_SPLEEF -> spleef(target)
            scene == Scene.AFAR -> surprise(target)
            scene == Scene.RUNNER || scene == Scene.POTION || scene == Scene.TROLL -> runAway(target)
            scene == Scene.EATER && (meal > 0 || ticksExisted % SNACK_PERIOD == 0 && getDistanceToEntity(target) < 5) -> snack()
            scene == Scene.FUGITIVE || scene == Scene.KITER -> avoid(target)
            scene == Scene.RODDER || scene == Scene.WATER_HOOK -> press(target)
            scene == Scene.BUILDER -> ambush(target)
            else -> fight(target)
        }
        onUpdateEntity()
        // Le serveur ne connaît pas la vitesse d'un joueur : le recul d'un coup part toujours de zéro
        motion = Vec3(motionX, motionY, motionZ)
        motionX = 0.0
        motionZ = 0.0
    }

    /** Le jeu d'origine ignore les coups sans dégâts entre joueurs. Les serveurs comme Hypixel, non : la canne repousse. */
    override fun attackEntityFrom(source: DamageSource, amount: Float): Boolean =
        super.attackEntityFrom(source, if (amount == 0f) HARMLESS_DAMAGE else amount)

    /** Attend sur place. Tombé de sa tour ou de son escalier, il y remonte. */
    private fun waitThere() {
        rest()
        if (scene == Scene.FLASKS) return stayAway()
        if (scene == Scene.CHASM || scene == Scene.CHASM_FEATHER) return stayUp()
        if (scene == Scene.CLINGY) return cling()
        if (scene == Scene.SHELTER || scene == Scene.SHELTER_LAVA) return stayAt(rules.shelterInside)
        if (scene == Scene.CORNERED) return leaveCorner(rules.cornerSpot)
        if (scene == Scene.PINNED) return stayAt(rules.againstWall)
        if (scene == Scene.TOWER_HOOK) return waitOnTower()
        val top = if (scene == Scene.PERCHED || scene == Scene.BORDER) rules.towerTop(scene) else if (scene == Scene.STAIRS) rules.stairsTop else return
        if (target != null && (posY < top.yCoord - 0.5 || posY > top.yCoord + 0.9 && onGround)) setPosition(top.xCoord, top.yCoord, top.zCoord)
    }

    /** Repart à l'autre bout du terrain dès que le joueur approche. */
    private fun stayAway() {
        val target = target ?: return
        if (getDistanceToEntity(target) < AWAY) rules.farEnd(target).let { setPosition(it.xCoord, it.yCoord, it.zCoord) }
    }

    /** Tombé de cette tour-là, il reste en bas. */
    private fun waitOnTower() {
        if (target == null || hasClimbed) return
        val top = rules.towerTop(scene)
        // Au début, la tour n'est pas encore construite
        if (posY < top.yCoord - 0.5) setPosition(top.xCoord, top.yCoord, top.zCoord) else hasClimbed = onGround
    }

    /** Dans son coin, il attend. En feu, il court dehors, d'un côté puis de l'autre, et y revient deux secondes plus tard. */
    private fun leaveCorner(corner: Vec3) {
        if (target == null) return
        if (isBurning && fleeTicks == 0) fleeTicks = FLEE_TICKS
        if (fleeTicks == 0 || --fleeTicks == 0) {
            if (hypot(posX - corner.xCoord, posZ - corner.zCoord) > 0.5) {
                extinguish()
                setPosition(corner.xCoord, corner.yCoord, corner.zCoord)
            }
            return
        }
        if (fleeTicks > FLEE_TICKS - REACTION_TICKS) return
        // Vers la droite, tout droit, ou entre les deux
        rotationYaw = floatArrayOf(-90f, -135f, 180f, -135f)[fleeTicks / 8 % 4]
        rotationYawHead = rotationYaw
        moveForward = 1f
        isSprinting = true
        setJumping(fleeTicks % 20 < 4)
    }

    private fun stayAt(inside: Vec3) {
        val target = target ?: return
        if (hypot(posX - inside.xCoord, posZ - inside.zCoord) > 0.5) setPosition(inside.xCoord, inside.yCoord, inside.zCoord)
        // Il rend les coups dès qu'il voit un bout du joueur à portée
        val eyes = Vec3(posX, posY + getEyeHeight(), posZ)
        val box = target.entityBoundingBox
        val near = Vec3(posX.coerceIn(box.minX, box.maxX), 0.0, posZ.coerceIn(box.minZ, box.maxZ))
        val isWithinReach = (0..8).map { Vec3(near.xCoord, target.posY + it * 0.2, near.zCoord) }
            .any { eyes.distanceTo(it) <= STRIKE_REACH && worldObj.rayTraceBlocks(eyes, it, false, true, false) == null }
        if (!isWithinReach || ticksExisted % STRIKE_PERIOD != 0) return
        swingItem()
        attackTargetEntityWithCurrentItem(target)
    }

    /** Sa propre chute finirait la situation avant celles du joueur. */
    private fun stayUp() {
        val center = rules.center
        if (posY < center.y - 0.5) setPosition(center.x + 0.5, center.y + 0.1, center.z + 0.5 + rules.startDistance / 2)
    }

    /** Flotte à deux blocs devant le joueur, en montant et en descendant comme s'il sautait sans arrêt. */
    private fun cling() {
        val target = target ?: return
        val yaw = Math.toRadians(target.rotationYaw.toDouble())
        val height = CLING_HEIGHT * (1 - cos(ticksExisted * CLING_PACE)) / 2
        setPosition(target.posX - sin(yaw) * CLING_DISTANCE, rules.center.y + height, target.posZ + cos(yaw) * CLING_DISTANCE)
    }

    private fun rest() {
        stand()
        if (isUsingItem) clearItemInUse()
    }

    private fun stand() {
        moveForward = 0f
        moveStrafing = 0f
        setJumping(false)
        isSprinting = false
    }

    /** Reste au loin, et accourt quand [target] range son arme. Voir [Scene.AFAR]. */
    private fun surprise(target: EntityPlayerMP) {
        val isBare = target.heldItem == null
        if (isBare) bareTicks++ else if (bareTicks > 0) {
            hasSeenBare = hasSeenBare || bareTicks >= LONG_STAY
            bareTicks = 0
        }
        if (isBare && hasSeenBare) isCharging = true
        if (!isCharging) {
            rest()
            return stayAway()
        }
        fight(target)
        if (getDistanceToEntity(target) >= CHARGE_END) return
        isCharging = false
        charges++
    }

    /** S'enfuit dès que [target] est au contact, mange une fois loin, puis revient. */
    private fun runAway(target: EntityPlayerMP) {
        val distance = getDistanceToEntity(target)
        val goal = refuge
        when {
            meal > 0 -> {
                stand()
                if (!isUsingItem) setItemInUse(hold(Items.golden_apple), MEAL_TICKS)
                if (--meal == 0) {
                    meals++
                    hold(Items.iron_sword)
                }
            }
            goal == null -> {
                fight(target)
                if (distance < 3.5f) {
                    refuge = rules.farEnd(target)
                    retreats++
                    addPotionEffect(PotionEffect(Potion.moveSpeed.id, 200, 2))
                }
            }
            distance > 13 || hypot(goal.xCoord - posX, goal.zCoord - posZ) < 2 -> {
                refuge = null
                meal = MEAL_TICKS
            }
            else -> {
                rotationYaw = Math.toDegrees(atan2(goal.zCoord - posZ, goal.xCoord - posX)).toFloat() - 90f
                rotationYawHead = rotationYaw
                moveForward = 1f
                moveStrafing = 0f
                isSprinting = true
                setJumping(false)
            }
        }
    }

    /** Mange sur place, à portée de l'épée. */
    private fun snack() {
        stand()
        if (meal == 0) meal = MEAL_TICKS
        if (!isUsingItem) setItemInUse(hold(Items.golden_apple), MEAL_TICKS)
        if (--meal == 0) hold(Items.iron_sword)
    }

    private fun avoid(target: EntityPlayerMP) {
        val me = Point(posX, posY, posZ)
        val chaser = Point(target.posX, target.posY, target.posZ)
        val isKiting = scene == Scene.KITER
        if (isKiting) evader.kite(me, chaser) else evader.run(me, chaser)
        rotationYaw = evader.yaw
        rotationYawHead = evader.yaw
        rotationPitch = evader.pitch
        moveForward = evader.forward
        moveStrafing = evader.strafe
        isSprinting = moveForward > 0
        setJumping(!isKiting)
        if (isKiting && evader.isCasting) castRod()
    }

    private fun castRod() {
        if (heldItem?.item !== Items.fishing_rod) hold(Items.fishing_rod)
        fishEntity?.setDead()
        worldObj.spawnEntityInWorld(EntityFishHook(worldObj, this))
        swingItem()
    }

    /** Derrière ses planches, il attend l'épée en main. Dès que le joueur en sort, il le presse. */
    private fun ambush(target: EntityPlayerMP) {
        if (canEntityBeSeen(target)) return press(target)
        rest()
        fishEntity?.setDead()
        hold(Items.iron_sword)
        rotationYaw = Math.toDegrees(atan2(target.posZ - posZ, target.posX - posX)).toFloat() - 90f
        rotationYawHead = rotationYaw
        rotationPitch = 0f
    }

    /** Presse le joueur à la canne, et finit à l'épée. */
    private fun press(target: EntityPlayerMP) {
        val me = Point(posX, posY, posZ)
        fighter.tick(me, Point(target.posX, target.posY, target.posZ))
        rodder.tick(fighter.distance)
        if (rodder.isCasting) {
            val distance = fighter.distance
            fighter.aimArrow(me, distance / Rodder.HOOK_SPEED, Rodder.HOOK_DROP * distance * distance)
        }
        rotationYaw = fighter.yaw
        rotationYawHead = fighter.yaw
        rotationPitch = fighter.pitch
        // Après un coup en courant, [Fighter] lâche un instant « avancer » pour repousser plus fort le suivant
        moveForward = if (fighter.forward == 0f) 0f else rodder.forward
        moveStrafing = fighter.strafe
        isSprinting = fighter.isSprinting && moveForward > 0
        if (scene == Scene.WATER_HOOK) {
            // Il campe derrière son eau
            moveForward = 0f
            moveStrafing = 0f
            isSprinting = false
        }
        setJumping(isCollidedHorizontally)
        if (rodder.isCasting) {
            rotationYaw += (random.nextGaussian() * Rodder.AIM_ERROR).toFloat()
            rotationPitch += (random.nextGaussian() * Rodder.AIM_ERROR / 2).toFloat()
            return castRod()
        }
        if (rodder.hasRod) return
        if (heldItem?.item !== Items.iron_sword) {
            // Reprendre l'épée fait disparaître l'hameçon
            fishEntity?.setDead()
            hold(Items.iron_sword)
        }
        if (fighter.isStriking && canEntityBeSeen(target)) strike(target)
    }

    private fun hold(item: Item): ItemStack = ItemStack(item).also { inventory.setInventorySlotContents(inventory.currentItem, it) }

    private fun fight(target: EntityPlayerMP) {
        if (scene == Scene.TOWER_ARCHER && ++towerTicks == TOWER_TICKS) rules.towerFoot.let { foot ->
            hold(Items.iron_sword)
            setPosition(foot.xCoord, foot.yCoord, foot.zCoord)
        }
        if ((scene in SHOOTING || isOnTower) && heldItem?.item !is ItemBow) hold(Items.bow).addEnchantment(Enchantment.infinity, 1)
        val hasBow = heldItem?.item is ItemBow
        val me = Point(posX, posY, posZ)
        fighter.tick(me, Point(target.posX, target.posY, target.posZ), keepsAway = hasBow, isSlowed = isUsingItem)
        if (hasBow) shoot(me)

        rotationYaw = fighter.yaw
        rotationYawHead = fighter.yaw
        rotationPitch = fighter.pitch
        val pace = if (isUsingItem) USING_ITEM_PACE else 1f
        moveForward = fighter.forward * pace
        moveStrafing = fighter.strafe * pace
        isSprinting = fighter.isSprinting
        // Un tir en plein saut passe au-dessus de deux planches
        val isJumpShot = isTargetHidden && isUsingItem && itemInUseDuration in FULL_DRAW_TICKS - JUMP_SHOT_TICKS until FULL_DRAW_TICKS
        setJumping(isCollidedHorizontally || isJumpShot || hasBow && random.nextInt(12) == 0)
        if (scene == Scene.RUSHER && !hasRushed && ticksExisted > RUSH_AFTER && fighter.distance > RUSH_DISTANCE) {
            hasRushed = true
            val gap = RUSH_DISTANCE / fighter.distance
            setPosition(target.posX + (posX - target.posX) * gap, target.posY, target.posZ + (posZ - target.posZ) * gap)
        }
        if (isOnTower) {
            stand()
            val top = rules.towerTop(scene)
            if (hypot(posX - top.xCoord, posZ - top.zCoord) > 0.4 || posY < top.yCoord - 0.5) setPosition(top.xCoord, top.yCoord, top.zCoord)
        } else if (scene in SHOOTING) {
            moveForward = 0f
            if (scene == Scene.SPAMMER) {
                if (fighter.distance !in SPAM_DISTANCE && !isUsingItem) rules.near(target, 8.0).let { setPosition(it.xCoord, it.yCoord, it.zCoord) }
            } else if (fighter.distance < 15 && !isUsingItem) rules.farEnd(target).let { setPosition(it.xCoord, it.yCoord, it.zCoord) }
        }

        if (!hasBow && fighter.isStriking && canEntityBeSeen(target)) strike(target)
    }

    private fun strike(target: EntityPlayerMP) {
        swingItem()
        val wasSprinting = isSprinting
        attackTargetEntityWithCurrentItem(target)
        if (!wasSprinting) return
        if (!isSprinting) return fighter.onSprintHit()
        // Le coup n'a pas compté, mais le jeu de l'attaquant ne le sait pas et le freine quand même
        motionX *= SPRINT_HIT_SLOWDOWN
        motionZ *= SPRINT_HIT_SLOWDOWN
    }

    /** En Bow Spleef : court là où il reste du sol, tire sous le joueur, et remonte d'un double saut s'il tombe. */
    private fun spleef(target: EntityPlayerMP) {
        val floor = SpleefFloor { x, y, z -> worldObj.getBlockState(BlockPos(x, y, z)).block === Blocks.tnt }
        if (floor.under(posX, posY, posZ) == SpleefFloor.NOTHING && posY < rules.center.y - 1 && spleefJumps > 0) {
            spleefJumps--
            motionY = SPLEEF_LAUNCH
        }
        val seen = SpleefShot.Seen(target.posX, target.posY, target.posZ, target.posX - target.prevPosX, 0.0, target.posZ - target.prevPosZ, isOnGround = true)
        val shot = SpleefShot.best(posX, posY + getEyeHeight(), posZ, seen, floor, drawn = 0, delay = 0, minDraw = SPLEEF_DRAW)
        if (shot != null) {
            rotationYaw = shot.yaw + (random.nextGaussian() * SPLEEF_ERROR).toFloat()
            rotationYawHead = rotationYaw
            rotationPitch = shot.pitch + (random.nextGaussian() * SPLEEF_ERROR).toFloat()
            if (--drawIn <= 0) {
                drawIn = shot.draw + random.nextInt(8)
                worldObj.spawnEntityInWorld(flamingArrow(worldObj, this, SpleefShot.speedOf(shot.draw)))
            }
        }
        if (ticksExisted % 20 == 0) spleefWhim = random.nextDouble() * 2 * Math.PI
        val way = spleefWalk.best(Walk(this, SpleefFloor.NOTHING, isUsingItem = false), floor, target.posX, target.posZ, spleefWhim, mayTurn = false)
        // Comme un vrai joueur, il ralentit pendant qu'il bande son arc
        val isDrawing = shot != null && drawIn <= shot.draw
        val pace = if (isDrawing) USING_ITEM_PACE else 1f
        moveForward = way.input.forward * pace
        moveStrafing = way.input.left * pace
        isSprinting = way.input.forward > 0 && !isDrawing
        setJumping(way.input.jumps)
    }

    /** Dans [Scene.SIEGE] : le joueur est derrière ses planches. */
    private val isTargetHidden: Boolean
        get() = scene == Scene.SIEGE && target?.let { !canEntityBeSeen(it) } == true

    private fun shoot(me: Point) {
        if (!isUsingItem) {
            if (--drawIn <= 0) setItemInUse(heldItem, heldItem.maxItemUseDuration)
            return
        }
        val isSpamming = scene == Scene.SPAMMER
        if (itemInUseDuration < if (isSpamming) SPAM_DRAW_TICKS else FULL_DRAW_TICKS) return
        val flight = fighter.distance / if (isSpamming) SPAM_ARROW_SPEED else ARROW_SPEED
        // Une cible derrière deux planches : raser le haut de sa tête
        val above = if (isTargetHidden) HEAD_AIM else 0.0
        fighter.aimArrow(me, flight, ARROW_DROP * flight * flight + above)
        rotationYaw = fighter.yaw
        rotationPitch = fighter.pitch
        stopUsingItem()
        drawIn = if (isSpamming) 2 + random.nextInt(7) else 10 + random.nextInt(25)
    }

    companion object {
        const val NAME = "Rival"

        /** Les situations où il ne fait qu'attendre. */
        private const val STRIKE_REACH = 3.0
        private const val STRIKE_PERIOD = 10

        /** Pour [Scene.FLASKS] : assez loin pour que le joueur jette ses potions. */
        private const val AWAY = 17f
        private const val LONG_STAY = 30
        private const val CHARGE_END = 3.5f

        private val WAITING = setOf(Scene.FLASKS, Scene.WALL, Scene.PLANKS, Scene.SHIELD, Scene.STAIRS, Scene.SHELTER, Scene.SHELTER_LAVA, Scene.PINNED, Scene.CORNERED, Scene.TUNNEL, Scene.HOLE, Scene.PERCHED, Scene.TOWER_HOOK, Scene.BORDER, Scene.LAVA_BARRIER, Scene.WATER, Scene.WATER_MIDDLE, Scene.WATER_WALL, Scene.OWN_SOURCE, Scene.LEDGE, Scene.WATERLESS, Scene.LAVA_WALL, Scene.LAVA_TRAP, Scene.CHASM, Scene.CHASM_FEATHER, Scene.CLINGY)

        /** La hauteur d'un saut ordinaire, en une douzaine de ticks. */
        private const val CLING_HEIGHT = 1.2
        private const val CLING_PACE = 0.5
        private const val CLING_DISTANCE = 2.0

        /** Contre une cible cachée : hauteur visée au-dessus de la poitrine, et temps de sauter avant de lâcher la flèche. */
        private const val HEAD_AIM = 0.55
        private const val JUMP_SHOT_TICKS = 5

        /** Comme les adversaires de Nix, qui lâchent la corde au bout de 0,7 s. La flèche part alors moins vite. */
        private const val SPAM_DRAW_TICKS = 14
        private const val SPAM_ARROW_SPEED = 1.9
        private val SPAM_DISTANCE = 5.0..11.0

        /** Celles où il ne fait que tirer. */
        private val SHOOTING = setOf(Scene.ARCHER, Scene.SIEGE, Scene.LOW_WALL, Scene.SPAMMER)

        /** Temps passé en haut de sa tour avant de redescendre. */
        private const val TOWER_TICKS = 500

        /** Pour [Scene.CORNERED] : temps passé à essayer de sortir, et celui de réagir. */
        private const val FLEE_TICKS = 100
        private const val REACTION_TICKS = 5

        /** Assez pour que le jeu compte un coup, trop peu pour enlever de la vie. */
        const val HARMLESS_DAMAGE = 0.0001f

        /** En Bow Spleef : élan d'un double saut, durée de tir la plus courte, et tremblement en degrés. */
        private const val SPLEEF_LAUNCH = 1.4
        private const val SPLEEF_DRAW = 8
        private const val SPLEEF_ERROR = 2.0

        private const val SNACK_PERIOD = 80
        private const val SPEED_UNIT = 8000.0
        private const val USING_ITEM_PACE = 0.2f
        private const val SPRINT_HIT_SLOWDOWN = 0.6
        private const val FULL_DRAW_TICKS = 21

        /** En ticks et en blocs, pour [Scene.RUSHER]. */
        private const val RUSH_AFTER = 60
        private const val RUSH_DISTANCE = 5.0
        private const val ARROW_SPEED = 2.85
        private const val ARROW_DROP = 0.025
        private const val MEAL_TICKS = 32

        private const val HURT_HEALTH = 8f
        private const val FLASK_HEALTH = 7f
    }
}
