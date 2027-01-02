package simulateur

import com.mojang.authlib.GameProfile
import net.minecraft.client.entity.EntityPlayerSP
import net.minecraft.client.multiplayer.WorldClient
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.entity.item.EntityTNTPrimed
import net.minecraft.entity.passive.EntityHorse
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.inventory.GuiScreenHorseInventory
import net.minecraft.inventory.Slot
import net.minecraft.entity.projectile.EntityArrow
import net.minecraft.entity.projectile.EntityFishHook
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemFood
import net.minecraft.item.ItemPotion
import net.minecraft.item.ItemStack
import net.minecraft.item.ItemSword
import net.minecraft.potion.PotionEffect
import net.minecraft.util.AxisAlignedBB
import net.minecraft.util.BlockPos
import net.minecraft.util.MovementInput
import net.minecraft.util.MovingObjectPosition
import java.util.UUID

/** L'écran d'un joueur : son propre corps, qu'il déplace lui-même, et tout le reste tel que le serveur le lui a dit. */
abstract class Client(protected val server: Server, val self: ServerPlayer, val world: WorldClient) {

    val me = object : EntityPlayerSP(world, profile(self.name)) {
        override fun swingItem() {
            super.swingItem()
            send { swung(self) }
        }
    }
    val him = EntityPlayer(world, profile(self.other.name))
    val glide = Glide(him)
    protected val input = MovementInput()

    var donkey: EntityHorse? = null
        private set
    private var donkeyGlide: Glide? = null

    private val hooks = HashMap<Int, EntityFishHook>()
    private val arrows = HashMap<Int, EntityArrow>()
    private val blasts = HashMap<Blast, EntityTNTPrimed>()
    private var sentSlot = 0
    private var sentSprint = false
    private var rightClickPause = 0
    protected var now = 0.0

    init {
        self.client = this
        me.setPosition(self.x, self.y, self.z)
        him.setPosition(self.other.x, self.other.y, self.other.z)
        glide.to(him.posX, him.posY, him.posZ, 0f, 0f, true)
        for (i in 0 until 36) me.inventory.mainInventory[i] = self.items[i]?.copy()
        for ((body, name) in listOf(me to self.name, him to self.other.name)) for (i in 0..3) {
            body.inventory.armorInventory[i] = if (Kit.isBlitz) BlitzStock.worn(name).getOrNull(i) else ItemStack(Items.diamond_helmet)
        }
        him.inventory.mainInventory[0] = self.other.held?.copy()
        world.playerEntities += me
        world.playerEntities += him
    }

    protected fun send(action: Server.() -> Unit) = self.up.send(now) { server.action() }

    /** Les messages du serveur arrivent entre deux ticks. */
    fun receive(now: Double) {
        this.now = now
        self.down.deliver(now)
    }

    abstract fun tick()

    /** Le tick du jeu lui-même : clics, puis déplacement, puis le reste du monde. */
    protected fun play(isUseDown: Boolean, holdsSprint: Boolean, readKeys: MovementInput.() -> Unit) {
        if (rightClickPause > 0) rightClickPause--
        sendSlot()
        if (me.isUsingItem && !isUseDown) letGo()
        if (isUseDown && rightClickPause == 0 && !me.isUsingItem) rightClick()
        donkeyGlide?.tick()
        me.live(input, holdsSprint, readKeys)
        if (me.ridingEntity != null) {
            val strafe = input.moveStrafe * 0.98; val forward = input.moveForward * 0.98; val sneak = input.sneak
            send { steers(self, strafe, forward, sneak) }
        }
        if (me.isSprinting != sentSprint) {
            sentSprint = me.isSprinting
            val on = sentSprint
            send { sprints(self, on) }
        }
        val x = me.posX; val y = me.posY; val z = me.posZ; val yaw = me.rotationYaw; val pitch = me.rotationPitch; val ground = me.onGround
        send { moved(self, x, y, z, yaw, pitch, ground) }
        if (him.ridingEntity == null) glide.tick() else { him.age(); him.sit() }
        for (arrow in arrows.values) {
            arrow.ticksExisted++
            arrow.prevPosX = arrow.posX; arrow.prevPosY = arrow.posY; arrow.prevPosZ = arrow.posZ
            arrow.setPosition(arrow.posX + arrow.motionX, arrow.posY + arrow.motionY, arrow.posZ + arrow.motionZ)
            arrow.motionX *= 0.99; arrow.motionZ *= 0.99; arrow.motionY = arrow.motionY * 0.99 - 0.05
        }
    }

    private fun sendSlot() {
        val slot = me.inventory.currentItem
        if (slot == sentSlot) return
        sentSlot = slot
        send { holds(self, slot) }
    }

    fun letGo() {
        send { releases(self) }
        me.clearItemInUse()
    }

    fun rightClick() {
        rightClickPause = 4
        if (donkey != null && lookedAt(me, him, 1f, donkey)?.entityHit === donkey) {
            sendSlot()
            send { touches(self) }
            return
        }
        val stack = me.heldItem ?: return
        sendSlot()
        val block = lookedAt(me, him, 1f)?.takeIf { it.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK }
        if (block != null) send { clicksBlock(self, block.blockPos, block.sideHit) }
        send { rightClicks(self) }
        when (stack.item) {
            is ItemSword, is ItemFood, Items.milk_bucket -> me.setItemInUse(stack, stack.maxItemUseDuration)
            is ItemPotion -> if (!ItemPotion.isSplash(stack.itemDamage)) me.setItemInUse(stack, stack.maxItemUseDuration)
            Items.flint_and_steel, Items.fire_charge, Item.getItemFromBlock(Blocks.tnt), Item.getItemFromBlock(Blocks.planks) -> useOnBlock(stack)
            Items.bow -> if (Kit.arrowSlot(me.inventory.mainInventory) >= 0) me.setItemInUse(stack, stack.maxItemUseDuration)
            Items.fishing_rod -> me.swingItem()
            Items.bucket, Items.water_bucket, Items.lava_bucket -> useBucket(stack)
        }
    }

    /**
     * Un seau se sert de là où le joueur regarde, même à travers l'adversaire. Comme dans le jeu, l'écran montre le résultat
     * sans attendre le serveur, qui refait le calcul avec le dernier regard reçu : les deux peuvent différer.
     */
    private fun useBucket(stack: ItemStack) {
        val pour = Pour.find(world, me.getPositionEyes(1f), me.getLook(1f), stack.item) ?: return
        world.setBlock(pour.cell.x, pour.cell.y, pour.cell.z, pour.block)
        me.inventory.mainInventory[me.inventory.currentItem] = ItemStack(pour.item)
    }

    /** Échange une case de la réserve avec une case de la barre, comme une touche de chiffre dans l'inventaire. */
    fun swapSlots(from: Int, slot: Int) {
        val items = me.inventory.mainInventory
        items[slot] = items[from].also { items[from] = items[slot] }
        send { swapsSlots(self, from, slot) }
    }

    /** Un briquet, une boule de feu ou de la TNT ne sert que sur un bloc : un joueur devant le cache. */
    private fun useOnBlock(stack: ItemStack) {
        val hit = lookedAt(me, him, 1f)?.takeIf { it.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK } ?: return
        val spot = hit.blockPos.offset(hit.sideHit)
        me.swingItem()
        lays(stack.item, spot)
    }

    /** Le jeu montre la planche posée sans attendre le serveur, si personne ne s'y trouve. */
    protected fun lays(item: Item, spot: BlockPos) {
        val cell = AxisAlignedBB(spot.x.toDouble(), spot.y.toDouble(), spot.z.toDouble(), spot.x + 1.0, spot.y + 1.0, spot.z + 1.0)
        val isFree = !world.getBlockState(spot).block.material.isSolid && !me.entityBoundingBox.intersectsWith(cell) && !him.entityBoundingBox.intersectsWith(cell)
        if (item === Item.getItemFromBlock(Blocks.planks) && isFree) world.setBlock(spot.x, spot.y, spot.z, Blocks.planks)
        send { places(self, item, spot) }
    }

    private var dug: BlockPos? = null
    private var progress = 0f

    /** Le bouton gauche tenu sur un bloc le casse, plus vite avec le bon outil, et cinq fois moins vite en l'air. */
    protected fun dig(isHeld: Boolean) {
        val hit = (if (isHeld) lookedAt(me, him, LAST_FRAME) else null)?.takeIf { it.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK }
        val block = hit?.blockPos
        if (block != dug) progress = 0f
        dug = block
        if (block == null) return
        me.swingItem()
        progress += me.worldObj.getBlockState(block).block.getPlayerRelativeBlockHardness(me, me.worldObj, block)
        if (progress < 1) return
        progress = 0f
        me.worldObj.setBlockToAir(block)
        send { breaks(block) }
    }

    /** Se met à courir tout de suite, sans attendre le prochain pas. */
    protected fun dashes() {
        me.isSprinting = true
        sentSprint = true
        send { sprints(self, true) }
    }

    /** Frapper coupe la course de celui qui frappe, même si l'autre est encore protégé. */
    fun strike(isHim: Boolean = true) {
        sendSlot()
        send { if (isHim) attacks(self) else attacksDonkey(self) }
        if (me.isSprinting) {
            me.motionX *= 0.6
            me.motionZ *= 0.6
            me.isSprinting = false
        }
    }

    // --- Ce qu'annonce le serveur

    open fun hurt(who: ServerPlayer) {
        val body = if (who === self) me else him
        body.hurtTime = 10
        body.hurtResistantTime = 20
    }

    fun life(who: ServerPlayer, health: Double, absorption: Double) {
        val body = if (who === self) me else him
        body.health = health.toFloat()
        body.absorptionAmount = absorption.toFloat()
    }

    /** Ce que le serveur dit de l'âne, quand quelque chose change. */
    fun donkeyIs(x: Double, y: Double, z: Double, isTame: Boolean, isSaddled: Boolean, rider: ServerPlayer?, isAlive: Boolean) {
        val body = donkey ?: EntityHorse(world).also {
            it.setPosition(x, y, z)
            donkey = it
            donkeyGlide = Glide(it).apply { to(x, y, z, 0f, 0f, true) }
            world.loadedEntityList += it
        }
        body.tame = isTame
        body.saddled = isSaddled
        for (player in listOf(me to self, him to self.other)) {
            val rides = player.second === rider
            // En descendant, il se retrouve debout à côté
            if (!rides && player.first.ridingEntity != null) {
                player.first.ridingEntity = null
                player.first.setPosition(body.posX, body.posY, body.posZ)
            } else if (rides) player.first.ridingEntity = body
        }
        if (isAlive) return
        body.isDead = true
        world.loadedEntityList -= body
        donkey = null
        donkeyGlide = null
    }

    fun donkeyMoved(x: Double, y: Double, z: Double) { donkeyGlide?.to(x, y, z, 0f, 0f, true) }

    fun saddleWindow() {
        val saddle = me.inventory.mainInventory.firstOrNull { it?.item === Items.saddle } ?: return
        Minecraft.getMinecraft().currentScreen = GuiScreenHorseInventory().apply {
            inventorySlots.windowId = SADDLE_WINDOW
            inventorySlots.inventorySlots = listOf(Slot(), object : Slot() { override fun getStack() = saddle })
        }
    }

    fun slotIs(slot: Int, stack: ItemStack?) { me.inventory.mainInventory[slot] = stack }

    fun itemUsed(slot: Int, left: ItemStack?) {
        me.inventory.mainInventory[slot] = left
        me.clearItemInUse()
    }

    fun regenerates(ticks: Int) = me.addPotionEffect(PotionEffect(10, ticks, 2))

    /** Les effets d'un joueur viennent de changer : les siens avec leur durée, ceux de l'autre à la seule couleur de ses volutes. */
    fun effects(who: ServerPlayer, effects: List<PotionEffect>, color: Int, maxHealth: Float, food: Int) {
        val body = if (who === self) me else him
        body.maxHealth = maxHealth
        body.dataWatcher.setWatchableObjectInt(SWIRLS, color)
        if (who !== self) return
        me.clearActivePotions()
        effects.forEach(me::addPotionEffect)
        me.foodStats.foodLevel = food
    }

    fun otherHolds(stack: ItemStack?) {
        him.inventory.mainInventory[0] = stack
        if (him.isUsingItem) him.clearItemInUse()
    }

    fun otherUses(isOn: Boolean) {
        val stack = him.heldItem
        if (isOn && stack != null) him.setItemInUse(stack, stack.maxItemUseDuration) else him.clearItemInUse()
    }

    fun hookAppears(id: Int, owner: ServerPlayer, x: Double, y: Double, z: Double) {
        val body = if (owner === self) me else him
        val hook = EntityFishHook(world, body)
        hook.setPosition(x, y, z)
        hooks[id] = hook
        world.loadedEntityList += hook
        body.fishEntity = hook
    }

    fun hookMoved(id: Int, x: Double, y: Double, z: Double) {
        val hook = hooks[id] ?: return
        hook.prevPosX = hook.posX; hook.prevPosY = hook.posY; hook.prevPosZ = hook.posZ
        hook.setPosition(x, y, z)
    }

    fun hookGone(id: Int) {
        val hook = hooks.remove(id) ?: return
        hook.isDead = true
        world.loadedEntityList -= hook
        if (hook.angler.fishEntity === hook) hook.angler.fishEntity = null
    }

    open fun arrowAppears(id: Int, owner: ServerPlayer, x: Double, y: Double, z: Double, mx: Double, my: Double, mz: Double) {
        val arrow = EntityArrow(world)
        arrow.shootingEntity = if (owner === self) me else him
        arrow.setPosition(x, y, z)
        arrow.motionX = mx; arrow.motionY = my; arrow.motionZ = mz
        arrows[id] = arrow
        world.loadedEntityList += arrow
    }

    fun arrowGone(id: Int) {
        val arrow = arrows.remove(id) ?: return
        arrow.isDead = true
        world.loadedEntityList -= arrow
    }

    /** Une TNT s'allume, puis explose. */
    fun lit(tnt: Blast, x: Double, y: Double, z: Double) {
        val body = EntityTNTPrimed(world)
        body.setPosition(x, y, z)
        blasts[tnt] = body
        world.loadedEntityList += body
    }

    fun exploded(tnt: Blast) {
        world.loadedEntityList -= blasts.remove(tnt) ?: return
    }

    fun burns(who: ServerPlayer, isOnFire: Boolean) {
        (if (who === self) me else him).isBurning = isOnFire
    }

    fun otherSprints(isOn: Boolean) { him.isSprinting = isOn }

    private companion object {
        const val SWIRLS = 7
        const val SADDLE_WINDOW = 5

        /** L'image affichée juste avant le tick : le jeu s'en sert pour savoir ce que vise le joueur. */
        const val LAST_FRAME = 0.9f
        fun profile(name: String) = GameProfile(UUID.nameUUIDFromBytes(name.toByteArray()), name)
    }
}
