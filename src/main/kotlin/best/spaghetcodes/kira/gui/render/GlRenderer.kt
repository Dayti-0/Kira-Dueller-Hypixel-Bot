package best.spaghetcodes.kira.gui.render

import best.spaghetcodes.kira.core.mc
import net.minecraft.client.gui.ScaledResolution
import net.minecraft.client.renderer.GLAllocation
import net.minecraft.client.renderer.GlStateManager
import net.minecraft.client.renderer.Tessellator
import net.minecraft.client.renderer.vertex.DefaultVertexFormats
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL12
import java.nio.IntBuffer

/** Affiche une [DrawList] avec la carte graphique, par-dessus ce que Minecraft a déjà dessiné. */
object GlRenderer {

    /** L'image part par morceaux de cette taille : pas besoin d'en garder une seconde copie entière. */
    private const val TRANSFER_PIXELS = 1024 * 1024

    private var texture = 0
    private var textureSize = 0
    private val transfer by lazy { GLAllocation.createDirectIntBuffer(TRANSFER_PIXELS) }

    /** À appeler pendant l'affichage d'un menu ou des informations en jeu. */
    fun draw(list: DrawList, atlas: Atlas) {
        if (list.quadCount == 0) return
        prepareTexture(atlas)

        // Minecraft compte dans l'unité de son interface : on revient à celle des pixels
        val pixel = 1.0 / ScaledResolution(mc).scaleFactor
        GlStateManager.pushMatrix()
        GlStateManager.scale(pixel, pixel, 1.0)
        GlStateManager.disableLighting()
        GlStateManager.disableDepth()
        GlStateManager.disableCull()
        GlStateManager.disableAlpha()
        GlStateManager.enableTexture2D()
        GlStateManager.enableBlend()
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO)
        GlStateManager.shadeModel(GL11.GL_SMOOTH)
        GL11.glEnable(GL11.GL_SCISSOR_TEST)
        for (batch in list.batches) if (batch.quadCount > 0 && !batch.clip.isEmpty) draw(list, batch)
        GL11.glDisable(GL11.GL_SCISSOR_TEST)
        GlStateManager.shadeModel(GL11.GL_FLAT)
        GlStateManager.enableAlpha()
        GlStateManager.enableCull()
        GlStateManager.enableDepth()
        GlStateManager.color(1f, 1f, 1f, 1f)
        GlStateManager.popMatrix()
    }

    private fun draw(list: DrawList, batch: DrawList.Batch) {
        val clip = batch.clip
        // OpenGL compte la hauteur depuis le bas de la fenêtre
        GL11.glScissor(clip.left, mc.displayHeight - clip.bottom, clip.right - clip.left, clip.bottom - clip.top)
        val tessellator = Tessellator.getInstance()
        val buffer = tessellator.worldRenderer
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR)
        for (vertex in batch.firstQuad * 4 until (batch.firstQuad + batch.quadCount) * 4) {
            val at = vertex * DrawList.FLOATS_PER_VERTEX
            val color = list.colors[vertex]
            buffer.pos(list.vertices[at].toDouble(), list.vertices[at + 1].toDouble(), 0.0)
                .tex(list.vertices[at + 2].toDouble(), list.vertices[at + 3].toDouble())
                .color(color ushr 16 and 0xFF, color ushr 8 and 0xFF, color and 0xFF, color ushr 24)
                .endVertex()
        }
        tessellator.draw()
    }

    /** Envoie à la carte graphique les lignes de l'[atlas] qui ont changé depuis la dernière fois. */
    private fun prepareTexture(atlas: Atlas) {
        if (texture == 0) texture = GL11.glGenTextures()
        GlStateManager.bindTexture(texture)
        if (textureSize != atlas.size) {
            textureSize = atlas.size
            GL11.glTexImage2D(
                GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, textureSize, textureSize, 0,
                GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, null as IntBuffer?
            )
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR)
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR)
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE)
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE)
        }
        if (atlas.dirtyFrom == atlas.dirtyTo) return

        // D'autres mods peuvent laisser ces réglages modifiés
        GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0)
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0)
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0)
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4)
        var row = atlas.dirtyFrom
        while (row < atlas.dirtyTo) {
            val rows = minOf(atlas.dirtyTo - row, TRANSFER_PIXELS / atlas.size)
            transfer.clear()
            transfer.put(atlas.pixels, row * atlas.size, rows * atlas.size)
            transfer.flip()
            GL11.glTexSubImage2D(
                GL11.GL_TEXTURE_2D, 0, 0, row, atlas.size, rows,
                GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, transfer
            )
            row += rows
        }
        atlas.markUploaded()
    }
}
