// Forge déconseille ItemCameraTransforms, mais le nom de chaque vue n'existe que là
@file:Suppress("DEPRECATION")

package best.spaghetcodes.kira.gametest

import best.spaghetcodes.kira.core.mc
import net.minecraft.client.renderer.block.model.BakedQuad
import net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType
import net.minecraft.client.resources.model.ModelResourceLocation
import net.minecraftforge.client.event.ModelBakeEvent
import net.minecraftforge.client.model.IFlexibleBakedModel
import net.minecraftforge.client.model.IPerspectiveAwareModel
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent
import org.apache.commons.lang3.tuple.Pair
import org.lwjgl.BufferUtils
import org.lwjgl.opengl.GL11
import javax.vecmath.Matrix4f
import javax.vecmath.Vector3f

/**
 * Note où la carte graphique dessine vraiment l'épée. Le jeu demande ses faces au tout dernier moment, quand
 * sa place est décidée : c'est là qu'elle est lue.
 */
object SwordProbe {

    /** Place de la dernière épée dessinée dans chaque vue. */
    val places = HashMap<TransformType, Matrix4f>()

    /** Images de la vue du joueur où il pare, et parmi elles, celles où un coup est vraiment visible. */
    var blockingFrames = 0
        private set
    var blockHitFrames = 0
        private set

    fun reset() {
        blockingFrames = 0
        blockHitFrames = 0
    }

    @SubscribeEvent
    fun onModelsReady(event: ModelBakeEvent) {
        for (sword in listOf("iron_sword", "diamond_sword")) {
            val name = ModelResourceLocation(sword, "inventory")
            event.modelRegistry.putObject(name, Watched(event.modelRegistry.getObject(name) as IPerspectiveAwareModel))
        }
    }

    private fun onDrawn(view: TransformType) {
        val buffer = BufferUtils.createFloatBuffer(16)
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, buffer)
        val matrix = Matrix4f(FloatArray(16) { buffer.get(it) })
        // OpenGL range ses matrices colonne par colonne
        matrix.transpose()
        places[view] = matrix

        if (view != TransformType.FIRST_PERSON || !mc.thePlayer.isBlocking) return
        blockingFrames++
        // La marche et les coups reçus font aussi bouger la main, mais de bien moins que cela
        if (blade(matrix).angle(blade(OldSwordPlaces.stillBlock)) > Math.toRadians(25.0)) blockHitFrames++
    }

    /** De la garde vers la pointe. */
    private fun blade(matrix: Matrix4f) = Vector3f(1f, 1f, 0f).also { matrix.transform(it) }

    private class Watched(private val model: IPerspectiveAwareModel) : IPerspectiveAwareModel by model {

        private var view = TransformType.NONE

        override fun handlePerspective(cameraTransformType: TransformType): Pair<out IFlexibleBakedModel, Matrix4f> {
            view = cameraTransformType
            return Pair.of(this, model.handlePerspective(cameraTransformType).right)
        }

        override fun getGeneralQuads(): MutableList<BakedQuad> {
            if (view == TransformType.FIRST_PERSON || view == TransformType.THIRD_PERSON) onDrawn(view)
            return model.generalQuads
        }
    }
}
