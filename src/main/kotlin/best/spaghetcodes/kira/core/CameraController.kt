package best.spaghetcodes.kira.core

import best.spaghetcodes.kira.Kira
import net.minecraft.client.renderer.GlStateManager
import net.minecraft.entity.Entity
import net.minecraft.util.Vec3
import net.minecraftforge.client.event.EntityViewRenderEvent
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent
import net.minecraftforge.fml.common.gameevent.TickEvent
import kotlin.math.cos
import kotlin.math.sin

/**
 * Caméra cinématique : filme le combat de côté, d'un peu plus haut et de plus loin.
 *
 * Avant, elle passait par une modification du code de Minecraft que le .jar publié n'arrivait pas à
 * appliquer : seule la distance changeait. Tout passe maintenant par l'évènement prévu par Forge.
 */
object CameraController {

    private const val BEHIND_PLAYER = 1
    private const val YAW_OFFSET = 90f
    private const val PITCH = 12f
    private const val DISTANCE = 12.0
    private const val HEIGHT = 0.6
    private const val WALL_MARGIN = 0.4

    /** Distance déjà appliquée par Minecraft en troisième personne. */
    private const val VANILLA_DISTANCE = 4.0

    /** Vue choisie par le joueur, à remettre quand la caméra est désactivée. */
    private var previousView: Int? = null

    @SubscribeEvent
    fun onClientTick(event: TickEvent.ClientTickEvent) {
        if (event.phase != TickEvent.Phase.END) return
        if (Kira.settings.cinematicCamera && mc.theWorld != null) {
            if (previousView == null) previousView = mc.gameSettings.thirdPersonView
            mc.gameSettings.thirdPersonView = BEHIND_PLAYER
        } else {
            previousView?.let { mc.gameSettings.thirdPersonView = it }
            previousView = null
        }
    }

    @SubscribeEvent
    fun onCameraSetup(event: EntityViewRenderEvent.CameraSetup) {
        if (previousView == null || mc.gameSettings.thirdPersonView != BEHIND_PLAYER) return
        event.yaw += YAW_OFFSET
        event.pitch = PITCH
        val distance = freeDistance(event.entity, event.yaw, event.renderPartialTicks)
        GlStateManager.translate(0.0, -HEIGHT, VANILLA_DISTANCE - distance)
    }

    /** Recul possible sans passer derrière un mur. */
    private fun freeDistance(entity: Entity, cameraYaw: Float, partialTicks: Double): Double {
        val eye = Vec3(
            entity.prevPosX + (entity.posX - entity.prevPosX) * partialTicks,
            entity.prevPosY + (entity.posY - entity.prevPosY) * partialTicks + entity.eyeHeight,
            entity.prevPosZ + (entity.posZ - entity.prevPosZ) * partialTicks
        )
        // cameraYaw contient déjà le demi-tour de Minecraft : il pointe de la cible vers la caméra
        val yaw = Math.toRadians(cameraYaw.toDouble())
        val pitch = Math.toRadians(PITCH.toDouble())
        val camera = eye.addVector(
            -sin(yaw) * cos(pitch) * DISTANCE,
            sin(pitch) * DISTANCE + HEIGHT,
            cos(yaw) * cos(pitch) * DISTANCE
        )
        val hit = mc.theWorld?.rayTraceBlocks(eye, camera)?.hitVec ?: return DISTANCE
        return (hit.distanceTo(eye) - WALL_MARGIN).coerceIn(1.0, DISTANCE)
    }
}
