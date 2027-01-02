package simulateur

import net.minecraft.block.material.Material
import net.minecraft.entity.Entity
import net.minecraft.entity.EntityLivingBase
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.potion.Potion
import net.minecraft.util.AxisAlignedBB
import net.minecraft.util.MovementInput
import net.minecraft.util.MovingObjectPosition
import net.minecraft.util.Vec3
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Un tick de la vie d'un joueur sur son propre écran, recopié du jeu : le même calcul pour Kira et pour son adversaire. */
fun EntityPlayer.live(input: MovementInput, holdsSprint: Boolean, readKeys: MovementInput.() -> Unit) {
    age()
    if (itemInUse != null) if (heldItem === itemInUse) tickItemInUse() else clearItemInUse()

    input.readKeys()
    if (isUsingItem) {
        input.moveStrafe *= 0.2f
        input.moveForward *= 0.2f
    }
    val canSprint = input.moveForward >= 0.8f && !isUsingItem && !isPotionActive(Potion.blindness) && foodStats.foodLevel > 6
    if (!isSprinting && canSprint && holdsSprint) isSprinting = true
    if (isSprinting && (input.moveForward < 0.8f || isCollidedHorizontally)) isSprinting = false
    isSneaking = input.sneak
    if (ridingEntity != null) return sit()

    if (jumpTicks > 0) jumpTicks--
    if (abs(motionX) < 0.005) motionX = 0.0
    if (abs(motionY) < 0.005) motionY = 0.0
    if (abs(motionZ) < 0.005) motionZ = 0.0
    if (!input.jump) jumpTicks = 0 else if (isInWater || isInLava) motionY += 0.04 else if (onGround && jumpTicks == 0) {
        motionY = 0.42
        if (isSprinting) {
            motionX -= sin(Math.toRadians(rotationYaw.toDouble())) * 0.2
            motionZ += cos(Math.toRadians(rotationYaw.toDouble())) * 0.2
        }
        jumpTicks = 10
    }
    walk(input.moveStrafe * 0.98, input.moveForward * 0.98)
}

/** En selle, sa place est celle de sa bête. */
fun EntityPlayer.sit() {
    val mount = ridingEntity ?: return
    motionX = 0.0; motionY = 0.0; motionZ = 0.0
    onGround = false
    isCollidedHorizontally = false
    setPosition(mount.posX, mount.posY + Donkey.SEAT, mount.posZ)
}

/** Ce qui change tout seul à chaque tick : places précédentes, rougeur, bras. */
fun EntityLivingBase.age() {
    ticksExisted++
    lastTickPosX = posX; lastTickPosY = posY; lastTickPosZ = posZ
    prevPosX = posX; prevPosY = posY; prevPosZ = posZ
    prevRotationYaw = rotationYaw; prevRotationPitch = rotationPitch
    if (hurtTime > 0) hurtTime--
    if (hurtResistantTime > 0) hurtResistantTime--
    if (isSwingInProgress && ++swingProgressInt >= 6) { swingProgressInt = 0; isSwingInProgress = false }
    for (effect in activePotionEffects.toList()) { effect.tick(); if (effect.duration <= 0) removePotionEffect(effect.potionID) }
    soak()
}

/** L'eau pousse celui qui s'y trouve, et le jeu retient s'il est dans un liquide. */
private fun EntityLivingBase.soak() {
    val current = Fluids.current(worldObj, entityBoundingBox)
    isInWater = current != null
    if (current != null) { motionX += current.xCoord; motionY += current.yCoord; motionZ += current.zCoord; fallDistance = 0f }
    isInLava = Fluids.isInLava(worldObj, entityBoundingBox)
}

private fun EntityPlayer.walk(strafe: Double, forward: Double) {
    if (isInWater || isInLava) return wade(strafe, forward, if (isInWater) 0.8 else 0.5)
    val friction = if (onGround) 0.546 else 0.91
    fun level(potion: Potion) = (getActivePotionEffect(potion)?.amplifier ?: -1) + 1
    val pace = (1 + 0.2 * maxOf(level(Potion.moveSpeed), Kit.speed)) * (1 - 0.15 * level(Potion.moveSlowdown)).coerceAtLeast(0.0)
    val push = if (onGround) pace * (if (isSprinting) 0.13 else 0.1) else if (isSprinting) 0.026 else 0.02
    accelerate(strafe, forward, push)
    push(motionX, motionY, motionZ)
    motionY = (motionY - 0.08) * 0.98
    motionX *= friction
    motionZ *= friction
}

private fun Entity.accelerate(strafe: Double, forward: Double, push: Double) {
    val length = sqrt(strafe * strafe + forward * forward)
    if (length < 0.01) return
    val scale = push / maxOf(length, 1.0)
    val s = sin(Math.toRadians(rotationYaw.toDouble()))
    val c = cos(Math.toRadians(rotationYaw.toDouble()))
    motionX += (strafe * c - forward * s) * scale
    motionZ += (forward * c + strafe * s) * scale
}

/** Dans l'eau ou la lave : presque aucune prise, et un petit saut pour sortir au bord. */
private fun Entity.wade(strafe: Double, forward: Double, drag: Double) {
    val from = posY
    accelerate(strafe, forward, 0.02)
    push(motionX, motionY, motionZ)
    motionX *= drag; motionY = motionY * drag - 0.02; motionZ *= drag
    val exit = entityBoundingBox.offset(motionX, motionY + 0.6 - posY + from, motionZ)
    val isFree = worldObj.getCollidingBoundingBoxes(this, exit).isEmpty() && !worldObj.isMaterialInBB(exit, Material.water) && !worldObj.isMaterialInBB(exit, Material.lava)
    if (isCollidedHorizontally && isFree) motionY = 0.3
}

/** Avance en s'arrêtant contre les blocs : d'abord la hauteur, puis les deux côtés. */
fun Entity.push(dx: Double, dy: Double, dz: Double) {
    val blocks = worldObj.getCollidingBoundingBoxes(this, entityBoundingBox.addCoord(dx, dy, dz))
    var box: AxisAlignedBB = entityBoundingBox
    var y = dy
    for (b in blocks) y = b.calculateYOffset(box, y)
    box = box.offset(0.0, y, 0.0)
    var x = dx
    for (b in blocks) x = b.calculateXOffset(box, x)
    box = box.offset(x, 0.0, 0.0)
    var z = dz
    for (b in blocks) z = b.calculateZOffset(box, z)
    setPosition(posX + x, posY + y, posZ + z)
    isCollidedHorizontally = x != dx || z != dz
    isCollidedVertically = y != dy
    onGround = y != dy && dy < 0
    if (onGround) fallDistance = 0f else if (y < 0) fallDistance -= y.toFloat()
    if (x != dx) motionX = 0.0
    if (z != dz) motionZ = 0.0
    if (y != dy) motionY = 0.0
}

/** L'autre joueur à l'écran : le jeu le fait glisser en trois ticks vers la dernière place donnée par le serveur. */
class Glide(private val body: EntityLivingBase) {
    private var x = 0.0
    private var y = 0.0
    private var z = 0.0
    private var yaw = 0f
    private var pitch = 0f
    private var steps = 0

    fun to(x: Double, y: Double, z: Double, yaw: Float, pitch: Float, onGround: Boolean) {
        this.x = Math.round(x * 32) / 32.0; this.y = Math.round(y * 32) / 32.0; this.z = Math.round(z * 32) / 32.0
        this.yaw = yaw; this.pitch = pitch
        steps = 3
        body.onGround = onGround
    }

    fun tick() {
        body.age()
        if (steps == 0) return
        var turn = (yaw - body.rotationYaw) % 360
        if (turn >= 180) turn -= 360 else if (turn < -180) turn += 360
        body.rotationYaw += turn / steps
        body.rotationPitch += (pitch - body.rotationPitch) / steps
        body.setPosition(body.posX + (x - body.posX) / steps, body.posY + (y - body.posY) / steps, body.posZ + (z - body.posZ) / steps)
        steps--
    }
}

/** Ce que vise le joueur : l'autre à moins de trois blocs des yeux, sinon un bloc à moins de quatre et demi. */
fun lookedAt(me: EntityPlayer, other: EntityPlayer, partial: Float, beast: Entity? = null): MovingObjectPosition? {
    val straight = lookedAt(me, other, partial)
    if (beast == null || beast === me.ridingEntity) return straight
    val eyes = me.getPositionEyes(partial)
    val look = me.getLook(partial)
    val box = beast.entityBoundingBox.expand(0.1, 0.1, 0.1)
    val hit = (if (box.isVecInside(eyes)) eyes else box.calculateIntercept(eyes, eyes.addVector(look.xCoord * 3.0, look.yCoord * 3.0, look.zCoord * 3.0))?.hitVec) ?: return straight
    return if (straight != null && straight.hitVec.distanceTo(eyes) < hit.distanceTo(eyes)) straight else MovingObjectPosition(beast, hit)
}

private fun lookedAt(me: EntityPlayer, other: EntityPlayer, partial: Float): MovingObjectPosition? {
    val eyes = me.getPositionEyes(partial)
    val look = me.getLook(partial)
    val end = eyes.addVector(look.xCoord * 4.5, look.yCoord * 4.5, look.zCoord * 4.5)
    val block = me.worldObj.rayTraceBlocks(eyes, end, false, false, true)
    val limit = block?.hitVec?.distanceTo(eyes) ?: 4.5
    if (!other.isEntityAlive) return block
    val box = other.entityBoundingBox.expand(0.1, 0.1, 0.1)
    val hit: Vec3? = if (box.isVecInside(eyes)) eyes else box.calculateIntercept(eyes, end)?.hitVec
    val distance = hit?.distanceTo(eyes) ?: return block
    return if (distance <= 3.0 && distance < limit) MovingObjectPosition(other, hit) else block
}
