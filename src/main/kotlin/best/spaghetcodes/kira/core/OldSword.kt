// Forge déconseille ItemCameraTransforms, mais le nom de chaque vue n'existe que là
@file:Suppress("DEPRECATION")

package best.spaghetcodes.kira.core

import best.spaghetcodes.kira.Kira
import net.minecraft.client.renderer.GlStateManager.rotate
import net.minecraft.client.renderer.GlStateManager.scale
import net.minecraft.client.renderer.GlStateManager.translate
import net.minecraft.client.renderer.block.model.BakedQuad
import net.minecraft.client.renderer.block.model.FaceBakery
import net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType
import net.minecraft.client.resources.model.IBakedModel
import net.minecraft.client.resources.model.ModelResourceLocation
import net.minecraft.entity.EntityLivingBase
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemStack
import net.minecraft.item.ItemSword
import net.minecraft.potion.Potion
import net.minecraft.util.MovingObjectPosition.MovingObjectType
import net.minecraftforge.client.ForgeHooksClient
import net.minecraftforge.client.event.ModelBakeEvent
import net.minecraftforge.client.model.IFlexibleBakedModel
import net.minecraftforge.client.model.IPerspectiveAwareModel
import net.minecraftforge.client.model.TRSRTransformation
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent
import net.minecraftforge.fml.common.gameevent.TickEvent
import org.apache.commons.lang3.tuple.Pair
import javax.vecmath.Matrix4f
import javax.vecmath.Vector3f

/**
 * L'épée comme en 1.7 : son « block hit », et sa place dans la main.
 *
 * Depuis la 1.8, une épée qui pare reste figée, même si elle vient de frapper. Elle est aussi plus grande et
 * tenue autrement, à la première personne comme chez les autres joueurs. Les nombres ci-dessous sont ceux du
 * code de la 1.7.10, dans le même ordre.
 *
 * Seule l'image change : ni la portée, ni les dégâts, ni ce qui part au serveur.
 */
object OldSword {

    private val isOn: Boolean
        get() = Kira.settings.oldSword

    /** Où la 1.8 tient l'épée. C'est écrit dans ses modèles, comme `models/item/diamond_sword.json`. */
    private val newPlaces = mapOf(
        TransformType.FIRST_PERSON to Place(up = 4f / 16, forward = 2f / 16, turn = -135f, tilt = 25f, size = 1.7f),
        TransformType.THIRD_PERSON to Place(up = 1.25f / 16, forward = -3.5f / 16, turn = 90f, tilt = -35f, size = 0.85f)
    )

    /** Avancée du coup à montrer à la première personne, de 0 à 1. Pendant une parade, la 1.8 demande toujours 0. */
    @JvmStatic
    fun swing(stack: ItemStack?, swing: Float, partialTicks: Float): Float {
        val player = mc.thePlayer
        return if (isOn && stack?.item is ItemSword && player.isBlocking) player.getSwingProgress(partialTicks) else swing
    }

    /** Angle du bras qui pare. La 1.8 le rentre vers le corps, la 1.7 le laissait droit. */
    @JvmStatic
    fun blockingArmTurn(turn: Float): Float = if (isOn) 0f else turn

    /**
     * Un joueur accroupi est dessiné plus bas depuis la 1.8. Son épée, elle, descend dans le sens du bras : bras
     * levé, elle quitte la main. Ici, elle descend avec la main.
     */
    @JvmStatic
    fun lowerWithHand(holder: EntityLivingBase) {
        if (holdsOldSword(holder) && holder.isSneaking) translate(0f, 0.2f, 0f)
    }

    @JvmStatic
    fun dropAlongArm(holder: EntityLivingBase, drop: Float): Float = if (holdsOldSword(holder)) 0f else drop

    private fun holdsOldSword(holder: EntityLivingBase) = isOn && holder is EntityPlayer && holder.heldItem?.item is ItemSword

    /** Appelé juste avant que le jeu ne dessine ce que tient [holder]. */
    @JvmStatic
    fun place(holder: EntityLivingBase?, stack: ItemStack, view: TransformType) {
        if (!isOn || holder !is EntityPlayer || stack.item !is ItemSword) return
        val newPlace = newPlaces[view] ?: return
        // Un pack de ressources peut choisir lui-même la place de l'épée
        if (!newPlace.isOf(mc.renderItem.itemModelMesher.getItemModel(stack), view)) return

        if (view == TransformType.THIRD_PERSON) placeInHand(holder.isBlocking)
        translate(0f, -0.3f, 0f)
        scale(1.5f, 1.5f, 1.5f)
        rotate(50f, 0f, 1f, 0f)
        rotate(335f, 0f, 0f, 1f)
        translate(-0.9375f, -0.0625f, 0f)

        // La 1.7 voyait l'image de l'épée depuis l'autre côté
        translate(1f, 0f, 0.46875f)
        rotate(180f, 0f, 1f, 0f)
        newPlace.undo()
    }

    /** Dans la main d'un joueur vu de l'extérieur. */
    private fun placeInHand(isBlocking: Boolean) {
        if (isBlocking) {
            translate(0.05f, 0f, -0.1f)
            rotate(-50f, 0f, 1f, 0f)
            rotate(-10f, 1f, 0f, 0f)
            rotate(-60f, 0f, 0f, 1f)
        }
        translate(0f, 0.1875f, 0f)
        scale(0.625f, -0.625f, 0.625f)
        rotate(-100f, 1f, 0f, 0f)
        rotate(45f, 0f, 1f, 0f)
    }

    private class Place(
        private val up: Float, private val forward: Float, private val turn: Float, private val tilt: Float, private val size: Float
    ) {
        private val matrix = TRSRTransformation(
            Vector3f(0f, up, forward), TRSRTransformation.quatFromYXZDegrees(Vector3f(0f, turn, tilt)), Vector3f(size, size, size), null
        ).matrix

        fun isOf(model: IBakedModel, view: TransformType): Boolean =
            model is IPerspectiveAwareModel && !model.isGui3d && model.handlePerspective(view).right?.epsilonEquals(matrix, 0.001f) == true

        /** Défait d'avance ce que la 1.8 s'apprête à faire. */
        fun undo() {
            translate(0.5f, 0.5f, 0.5f)
            scale(1 / size, 1 / size, 1 / size)
            rotate(-tilt, 0f, 0f, 1f)
            rotate(-turn, 0f, 1f, 0f)
            translate(0f, -2 * up, -2 * forward)
        }
    }

    /** Le jeu vient de préparer ses modèles, au démarrage ou après un changement de pack de ressources. */
    @SubscribeEvent
    fun onModelsReady(event: ModelBakeEvent) {
        for (material in listOf("wooden", "stone", "iron", "golden", "diamond")) {
            val name = ModelResourceLocation("${material}_sword", "inventory")
            val model = event.modelRegistry.getObject(name) as? IPerspectiveAwareModel ?: continue
            event.modelRegistry.putObject(name, LitSword(model))
        }
    }

    /**
     * Depuis la 1.8, Forge éclaire la tranche des objets à l'envers : ce qui regarde vers le haut est dans l'ombre.
     * Ici, chaque face de l'épée reçoit la lumière du côté où on la voit, comme en 1.7.
     */
    private class LitSword(private val model: IPerspectiveAwareModel) : IPerspectiveAwareModel by model {

        private val faces = model.generalQuads.map { lightFromOutside(it) }

        override fun getGeneralQuads(): List<BakedQuad> = if (isOn) faces else model.generalQuads

        override fun handlePerspective(view: TransformType): Pair<out IFlexibleBakedModel, Matrix4f> {
            val placed = model.handlePerspective(view)
            // Dans l'inventaire, Forge prend un modèle plus simple, sans tranche
            return if (placed.left === model) Pair.of(this, placed.right) else placed
        }
    }

    private fun lightFromOutside(face: BakedQuad): BakedQuad {
        val corners = face.vertexData.clone()
        // Avec les shaders d'OptiFine, les coins sont décrits autrement : la face reste telle quelle
        if (corners.size != FACE_SIZE) return face
        val side = FaceBakery.getFacingFromVertexData(corners)
        // Pour éclairer une face, Forge lit ce qui est écrit dans ses coins, et OptiFine le côté où elle regarde
        ForgeHooksClient.fillNormal(corners, side)
        return BakedQuad(corners, face.tintIndex, side)
    }

    /**
     * En 1.7, tenir le clic gauche face à un bloc agitait l'épée même pendant la parade. La 1.8 l'interdit :
     * ce geste n'existe donc que sur cet écran.
     */
    @SubscribeEvent
    fun onPlayerTick(event: TickEvent.PlayerTickEvent) {
        val player = event.player
        if (!isOn || event.phase != TickEvent.Phase.START || player !== mc.thePlayer) return
        val isPunching = mc.currentScreen == null && mc.gameSettings.keyBindAttack.isKeyDown &&
            mc.objectMouseOver?.typeOfHit == MovingObjectType.BLOCK
        if (!isPunching || !player.isBlocking || !player.capabilities.allowEdit) return
        if (player.isSwingInProgress && player.swingProgressInt in 0 until swingTicks(player) / 2) return
        player.swingProgressInt = -1
        player.isSwingInProgress = true
    }

    /** Durée d'un coup : la hâte l'accélère, la fatigue le ralentit. */
    private fun swingTicks(player: EntityPlayer): Int {
        val haste = player.getActivePotionEffect(Potion.digSpeed)
        val fatigue = player.getActivePotionEffect(Potion.digSlowdown)
        return when {
            haste != null -> 5 - haste.amplifier
            fatigue != null -> 8 + 2 * fatigue.amplifier
            else -> 6
        }
    }

    /** Une face a quatre coins, décrits chacun par sept nombres. */
    private const val FACE_SIZE = 4 * 7
}
