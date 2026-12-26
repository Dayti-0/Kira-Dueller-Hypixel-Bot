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
import net.minecraft.entity.player.EntityPlayerMP
import net.minecraft.init.Items
import net.minecraft.item.ItemStack
import net.minecraft.server.MinecraftServer
import net.minecraft.util.BlockPos
import net.minecraftforge.client.event.RenderHandEvent
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent
import net.minecraftforge.fml.relauncher.ReflectionHelper
import org.lwjgl.opengl.GL11
import org.lwjgl.util.glu.Project
import java.util.UUID
import javax.vecmath.Matrix4f
import javax.vecmath.Point3f

/** L'épée comme en 1.7, comparée à celle d'un vrai Minecraft 1.7.10. */
suspend fun Steps.oldSword() {
    onServer { it.inventory.setInventorySlotContents(it.inventory.currentItem, ItemStack(Items.diamond_sword)) }
    expect("Le joueur tient une épée", 10) { mc.thePlayer.heldItem?.item === Items.diamond_sword }
    // Le temps de la sortir
    pause(1000)

    val gaps = measure()
    for ((view, title) in SwordStudio.views) for ((state, moment) in listOf("repos" to "un coup sans parer", "parade" to "un coup en parant")) {
        val found = gaps.filterKeys { it.startsWith("$view-$state-") }
        val worst = found.values.maxOrNull() ?: Float.MAX_VALUE
        Report.check("$title, $moment : l'épée est placée comme en 1.7.10", worst < 0.001f, "${found.size} positions, %.5f bloc d'écart au plus".format(worst))
    }

    Kira.settings.oldSword = false
    val without = measure().filterKeys { it.startsWith("main-parade-") }
    Report.check("Sans l'option, elle reste celle de la 1.8", without.isNotEmpty() && without.values.all { it > 0.1f }, "%.2f bloc d'écart au moins".format(without.values.minOrNull()))
    Kira.settings.oldSword = true

    punchGround()
    noErrors("pendant l'animation de l'épée")
}

private suspend fun Steps.measure(): Map<String, Float> {
    SwordStudio.gaps = null
    expect("Les photos sont prises", 30) { SwordStudio.gaps != null }
    return SwordStudio.gaps.orEmpty()
}

/** Clic droit puis clic gauche tenus face au sol, avec une vraie souris : en 1.7, l'épée s'agitait. */
private suspend fun Steps.punchGround() {
    val player = mc.thePlayer
    player.rotationPitch = 90f
    pause(500)
    val ground = BlockPos(player).down()
    val block = mc.theWorld.getBlockState(ground)

    RealInput.hold(RealInput.RIGHT)
    expect("Un vrai clic droit tenu fait parer l'épée", 5) { player.isBlocking }
    pause(500)
    SwordProbe.reset()
    RealInput.hold(RealInput.LEFT)
    var serverSwings = 0
    val end = System.currentTimeMillis() + 2000
    while (System.currentTimeMillis() < end) {
        if (serverPlayer().isSwingInProgress) serverSwings++
        yield(Unit)
    }
    val seen = "${SwordProbe.blockHitFrames} images sur ${SwordProbe.blockingFrames}"
    RealInput.release(RealInput.LEFT)
    Report.check("Un vrai clic gauche tenu agite l'épée sans arrêter la parade", player.isBlocking && SwordProbe.blockHitFrames > SwordProbe.blockingFrames / 4, seen)
    Report.check("Le serveur n'en sait rien", serverSwings == 0, serverSwings)
    Report.check("Et le bloc est intact", mc.theWorld.getBlockState(ground) == block && !mc.playerController.isHittingBlock)
    pause(500)
    SwordProbe.reset()
    pause(500)
    Report.check("Le clic gauche relâché, l'épée s'arrête", SwordProbe.blockingFrames > 0 && SwordProbe.blockHitFrames == 0, "${SwordProbe.blockHitFrames} images")
    RealInput.release(RealInput.RIGHT)
    expect("Le clic droit relâché, il ne pare plus", 5) { !player.isBlocking }
    player.rotationPitch = 0f
}

private fun serverPlayer(): EntityPlayerMP = MinecraftServer.getServer().configurationManager.playerEntityList.first()

private fun onServer(action: (EntityPlayerMP) -> Unit) {
    MinecraftServer.getServer().addScheduledTask { action(serverPlayer()) }
}

/** Où un vrai Minecraft 1.7.10 dessine l'épée. Voir tools/epee-1.7. */
object OldSwordPlaces {

    /** La 1.7 et la 1.8 ne regardent pas l'image de l'épée du même côté : ceci passe des repères de l'une à ceux de l'autre. */
    private val mirror = Matrix4f(
        -1f, 0f, 0f, 1f,
        0f, 1f, 0f, 0f,
        0f, 0f, -1f, 7.5f / 16,
        0f, 0f, 0f, 1f
    )

    /** Par nom : la vue, le geste et l'avancée du coup en vingtièmes, comme « main-parade-4 ». */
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

    /** Le corps d'un joueur accroupi, et donc son épée, sont dessinés plus bas depuis la 1.8. */
    private const val SNEAK_DROP = 0.1875f

    private val renderHand by lazy {
        ReflectionHelper.findMethod(
            EntityRenderer::class.java, mc.entityRenderer, arrayOf("renderHand", "func_78476_b"), Float::class.javaPrimitiveType, Int::class.javaPrimitiveType
        )
    }

    @SubscribeEvent
    @Suppress("UNUSED_PARAMETER")
    fun onHand(event: RenderHandEvent) {
        if (gaps != null) return
        dump(if (Kira.settings.oldSword) "kira" else "origine")
        gaps = OldSwordPlaces.all.mapValues { (name, expected) ->
            val found = draw(name)
            if (name.endsWith("-8")) ScreenCheck.save("epee-$name", ScreenCheck.read())
            gap(expected, found, if (name.startsWith("accroupi")) SNEAK_DROP else 0f)
        }
        pose(mc.thePlayer, mc.thePlayer.heldItem, false, 0f)
    }

    private fun dump(kind: String) {
        for ((view, _) in views) for (state in listOf("repos", "parade")) for (step in 0..20) {
            val name = "$view-$state-$step"
            val place = draw(name)
            val numbers = FloatArray(16) { place?.getElement(it % 4, it / 4) ?: Float.NaN }
            Report.note("RELEVE $kind $name ${numbers.joinToString(" ")}")
            ScreenCheck.save("releve-$kind-$name", ScreenCheck.read())
        }
    }

    /** Dessine une position sur un fond uni, et rend la place de l'épée. */
    private fun draw(name: String): Matrix4f? {
        val (view, state, step) = name.split('-')
        val sword = mc.thePlayer.heldItem
        val swing = step.toInt() / 20f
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
        val corners = listOf(0f, 1f).flatMap { x -> listOf(0f, 1f).flatMap { y -> listOf(7.5f, 8.5f).map { z -> Point3f(x, y, z / 16) } } }
        return corners.maxOf { corner ->
            val old = Point3f(corner).also { expected.transform(it) }
            val new = Point3f(corner).also { found.transform(it) }
            old.y -= drop
            old.distance(new)
        }
    }
}
