// Forge déconseille ItemCameraTransforms, mais le nom de chaque vue n'existe que là
@file:Suppress("DEPRECATION")

package best.spaghetcodes.kira.gametest

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.core.mc
import com.mojang.authlib.GameProfile
import net.minecraft.client.entity.EntityOtherPlayerMP
import net.minecraft.client.renderer.EntityRenderer
import net.minecraft.client.renderer.GlStateManager
import net.minecraft.client.renderer.OpenGlHelper
import net.minecraft.client.renderer.RenderHelper
import net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemStack
import net.minecraftforge.client.event.RenderHandEvent
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent
import net.minecraftforge.fml.relauncher.ReflectionHelper
import org.lwjgl.opengl.GL11
import org.lwjgl.util.glu.Project
import java.util.UUID
import javax.vecmath.Matrix4f
import javax.vecmath.Point3f

/** Où un vrai Minecraft 1.7.10 dessine l'épée. Voir tools/epee-1.7. */
object OldSwordPlaces {

    /** La 1.7 et la 1.8 ne regardent pas l'image de l'épée du même côté : ceci passe des repères de l'une à ceux de l'autre. */
    private val mirror = Matrix4f(
        -1f, 0f, 0f, 1f,
        0f, 1f, 0f, 0f,
        0f, 0f, -1f, 7.5f / 16,
        0f, 0f, 0f, 1f
    )

    /** Par nom : la vue, le geste et l'avancée du coup en dixièmes, comme « main-parade-4 ». */
    val all: Map<String, Matrix4f> = checkNotNull(javaClass.getResource("/epee-1.7.10.txt")).readText().lines()
        .filter { it.isNotBlank() && !it.startsWith("#") }
        .associate { line ->
            val words = line.split(' ')
            val matrix = Matrix4f(words.drop(1).map { it.toFloat() }.toFloatArray())
            matrix.transpose()
            matrix.mul(mirror)
            words.first() to matrix
        }

    /** L'épée qui pare sans bouger, à la première personne. */
    val stillBlock: Matrix4f = all.getValue("main-parade-0")
}

/** Refait dans Minecraft 1.8.9 les images prises dans Minecraft 1.7.10 : même scène, mêmes gestes, même caméra. */
object SwordStudio {

    val views = listOf("main" to "Première personne", "joueur" to "Autre joueur", "accroupi" to "Autre joueur accroupi")

    /** Écart de chaque position avec la 1.7.10, en blocs. Le remettre à null demande une nouvelle mesure. */
    var gaps: Map<String, Float>? = emptyMap()

    /** Couleur du dessus de la garde au milieu d'un coup, à la première personne. */
    var guardColor = 0
        private set

    /** Le corps d'un joueur accroupi, et donc son épée, sont dessinés plus bas depuis la 1.8. */
    private const val SNEAK_DROP = 0.1875f

    private val renderHand by lazy {
        ReflectionHelper.findMethod(
            EntityRenderer::class.java, mc.entityRenderer, arrayOf("renderHand", "func_78476_b"),
            Float::class.javaPrimitiveType, Int::class.javaPrimitiveType
        )
    }

    @SubscribeEvent
    @Suppress("UNUSED_PARAMETER")
    fun onHand(event: RenderHandEvent) {
        if (gaps != null) return
        // Dès maintenant : avec OptiFine, dessiner la main ci-dessous appelle de nouveau cette fonction
        gaps = emptyMap()
        val version = if (Kira.settings.oldSword) "1.7" else "1.8"
        gaps = OldSwordPlaces.all.mapValues { (name, expected) ->
            val found = draw(name)
            if (name.endsWith("-4")) {
                val image = ScreenCheck.read()
                ScreenCheck.save("epee-$version-$name", image)
                // Le jeu est lancé en 1280 x 720
                if (name == "main-repos-4") guardColor = image.getRGB(689, 598)
            }
            gap(expected, found, if (name.startsWith("accroupi")) SNEAK_DROP else 0f)
        }
        pose(mc.thePlayer, mc.thePlayer.heldItem, false, 0f)
    }

    /** Dessine une position sur un fond uni, et rend la place de l'épée. */
    private fun draw(name: String): Matrix4f? {
        val (view, state, step) = name.split('-')
        val sword = mc.thePlayer.heldItem
        val swing = step.toInt() / 10f
        SwordProbe.places.clear()
        GlStateManager.clearColor(1f, 0f, 1f, 1f)
        GlStateManager.clear(GL11.GL_COLOR_BUFFER_BIT or GL11.GL_DEPTH_BUFFER_BIT)
        if (view == "main") {
            pose(mc.thePlayer, sword, state == "parade", swing)
            renderHand.invoke(mc.entityRenderer, 0f, 0)
            return SwordProbe.places[TransformType.FIRST_PERSON]
        }
        val rival = EntityOtherPlayerMP(mc.theWorld, GameProfile(UUID(0, 0), "Rival"))
        rival.inventory.setInventorySlotContents(rival.inventory.currentItem, sword)
        rival.isSneaking = view == "accroupi"
        pose(rival, sword, state == "parade", swing)
        drawPlayer(rival)
        return SwordProbe.places[TransformType.THIRD_PERSON]
    }

    private fun pose(player: EntityPlayer, sword: ItemStack, isBlocking: Boolean, swing: Float) {
        if (isBlocking) player.setItemInUse(sword, sword.maxItemUseDuration) else player.clearItemInUse()
        player.swingProgress = swing
        player.prevSwingProgress = swing
        // Le balancement des bras au repos dépend de l'âge du joueur
        player.ticksExisted = 0
    }

    private fun drawPlayer(player: EntityPlayer) {
        val hidGui = mc.gameSettings.hideGUI
        mc.gameSettings.hideGUI = true
        GlStateManager.matrixMode(GL11.GL_PROJECTION)
        GlStateManager.loadIdentity()
        Project.gluPerspective(30f, mc.displayWidth / mc.displayHeight.toFloat(), 0.05f, 100f)
        GlStateManager.matrixMode(GL11.GL_MODELVIEW)
        GlStateManager.loadIdentity()
        GlStateManager.disableFog()
        GlStateManager.color(1f, 1f, 1f, 1f)
        RenderHelper.enableStandardItemLighting()
        GlStateManager.translate(0f, -1f, -4.5f)
        GlStateManager.rotate(35f, 0f, 1f, 0f)
        mc.entityRenderer.enableLightmap()
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240f, 240f)
        mc.renderManager.renderEntityWithPosYaw(player, 0.0, 0.0, 0.0, 0f, 0f)
        mc.entityRenderer.disableLightmap()
        mc.gameSettings.hideGUI = hidGui
    }

    /** La plus grande distance entre les mêmes coins des deux épées. */
    private fun gap(expected: Matrix4f, found: Matrix4f?, drop: Float): Float {
        if (found == null) return Float.MAX_VALUE
        val corners = (0..7).map { Point3f((it and 1).toFloat(), (it shr 1 and 1).toFloat(), (7.5f + (it shr 2)) / 16) }
        return corners.maxOf { corner ->
            val old = Point3f(corner).also { expected.transform(it) }
            val new = Point3f(corner).also { found.transform(it) }
            old.y -= drop
            old.distance(new)
        }
    }
}
