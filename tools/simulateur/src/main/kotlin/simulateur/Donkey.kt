package simulateur

import net.minecraft.entity.EntityLivingBase
import net.minecraft.init.Items
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * L'âne du Dompteur d'ânes, avec les règles de Minecraft 1.8 : c'est le serveur qui le fait avancer, d'après les touches et
 * le regard reçus du cavalier. Celui-ci voit donc chaque changement de cap avec tout le retard de sa connexion. En
 * échange, aucun coup ne repousse un cavalier.
 *
 * « -Ddonkey=ready » le donne apprivoisé et sellé, « bare » apprivoisé sans selle, « wild » sauvage : personne ne le monte alors.
 * « -Dpace=0.25 » fixe sa vitesse, tirée au hasard sinon comme celle d'un cheval : un
 * joueur qui court est à 0,13, et un âne de Minecraft à 0,175.
 */
class Donkey(private val server: Server, val owner: ServerPlayer, x: Double, y: Double, z: Double) {
    private val body = EntityLivingBase(server.world).also { it.width = 1.4f; it.height = 1.6f; it.setPosition(x, y, z); it.onGround = true }
    val x get() = body.posX
    val y get() = body.posY
    val z get() = body.posZ
    val box get() = body.entityBoundingBox
    private val isTame = STATE != "wild"
    private var isSaddled = STATE == "ready"
    private val pace = PACE ?: ((0.45 + Chance.nextDouble() * 0.3 + Chance.nextDouble() * 0.3 + Chance.nextDouble() * 0.3) * 0.25)
    private var health = 15.0 + Chance.nextInt(8) + Chance.nextInt(9)
    private var protection = 0
    private var yaw = 0.0
    private var ticks = 0
    var rider: ServerPlayer? = null
        private set
    val isAlive get() = health > 0

    // Les dernières touches reçues du cavalier
    var strafe = 0.0
    var forward = 0.0

    /** Un clic droit de son maître, avec ce qu'il tient. */
    fun touched(p: ServerPlayer) {
        if (!isAlive || rider != null) return
        when (p.held?.item) {
            Items.saddle -> if (isTame && !isSaddled) server.tell(p) { saddleWindow() }
            else -> if (isTame) { rider = p; p.tally.rides++; show() }
        }
    }

    fun saddled(p: ServerPlayer) {
        if (!isTame || isSaddled) return
        isSaddled = true
        val slot = p.items.indexOfFirst { it?.item === Items.saddle }
        p.items[slot] = null
        server.tell(p) { slotIs(slot, null) }
        show()
    }

    fun leave() {
        rider ?: return
        rider = null
        show()
    }

    fun hurt(from: ServerPlayer, amount: Double) {
        if (protection > 0 || !isAlive) return
        protection = 10
        health -= amount
        from.tally.mountHits++
        val dx = from.x - x; val dz = from.z - z
        val length = hypot(dx, dz).coerceAtLeast(1e-4)
        body.motionX = body.motionX / 2 - dx / length * 0.4
        body.motionY = minOf(0.4, body.motionY / 2 + 0.4)
        body.motionZ = body.motionZ / 2 - dz / length * 0.4
        if (from.isSprinting) {
            body.motionX -= sin(Math.toRadians(from.yaw.toDouble())) * 0.5
            body.motionZ += cos(Math.toRadians(from.yaw.toDouble())) * 0.5
            from.isSprinting = false
        }
        if (!isAlive) { rider = null; show() }
    }

    fun tick() {
        if (!isAlive) return
        ticks++
        if (protection > 0) protection--
        val rider = rider
        var s = 0.0
        var f = 0.0
        if (rider != null && isSaddled) {
            yaw = rider.yaw.toDouble()
            s = strafe * 0.5
            f = if (forward > 0) forward else forward * 0.25
        }
        move(s, f)
        rider?.let { it.x = x; it.y = y + SEAT; it.z = z; it.fall = 0.0; it.onGround = false; it.vx = 0.0; it.vy = Server.REST_SPEED; it.vz = 0.0 }
        if (ticks % 3 == 0) {
            val x = x; val y = y; val z = z
            server.tellBoth { donkeyMoved(x, y, z) }
        }
    }

    private fun move(s: Double, f: Double) {
        val length = sqrt(s * s + f * f)
        if (length >= 0.01) {
            val scale = (if (body.onGround) pace else pace * 0.1) / maxOf(length, 1.0)
            val sinus = sin(Math.toRadians(yaw)); val cosinus = cos(Math.toRadians(yaw))
            body.motionX += (s * cosinus - f * sinus) * scale
            body.motionZ += (f * cosinus + s * sinus) * scale
        }
        val friction = if (body.onGround) 0.546 else 0.91
        body.push(body.motionX, body.motionY, body.motionZ)
        body.motionY = (body.motionY - 0.08) * 0.98
        body.motionX *= friction
        body.motionZ *= friction
    }

    fun show() {
        val isTame = isTame; val isSaddled = isSaddled; val rider = rider; val isAlive = isAlive
        val x = x; val y = y; val z = z
        server.tellBoth { donkeyIs(x, y, z, isTame, isSaddled, rider, isAlive) }
    }

    companion object {
        /** Hauteur des pieds du cavalier au-dessus de ceux de la bête. */
        const val SEAT = 0.85
        private val STATE = System.getProperty("donkey") ?: "ready"
        private val PACE = System.getProperty("pace")?.toDouble()
    }
}
