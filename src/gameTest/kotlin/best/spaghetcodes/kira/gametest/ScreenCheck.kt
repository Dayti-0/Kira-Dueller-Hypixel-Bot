package best.spaghetcodes.kira.gametest

import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.gui.render.Atlas
import best.spaghetcodes.kira.gui.render.DrawList
import best.spaghetcodes.kira.gui.render.SoftwareRenderer
import org.lwjgl.BufferUtils
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL12
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs

/**
 * Compare ce que la carte graphique a vraiment dessiné avec le résultat attendu, pixel par pixel.
 *
 * Le résultat attendu vient du moteur de dessin des tests : si les deux sont identiques, tout ce que les
 * tests vérifient sur l'interface est aussi vrai dans le jeu.
 */
object ScreenCheck {

    /** La carte graphique arrondit un peu autrement que le processeur. */
    private const val TOLERANCE = 6

    fun read(): BufferedImage {
        val width = mc.displayWidth
        val height = mc.displayHeight
        val buffer = BufferUtils.createIntBuffer(width * height)
        GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 4)
        GL11.glReadPixels(0, 0, width, height, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, buffer)
        val pixels = IntArray(width * height)
        buffer.get(pixels)
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        // OpenGL commence par la ligne du bas
        for (row in 0 until height) image.setRGB(0, row, width, 1, pixels, (height - 1 - row) * width, width)
        return image
    }

    fun save(name: String, image: BufferedImage) {
        ImageIO.write(image, "png", File(Report.folder, "$name.png"))
    }

    /** [before] et [after] : l'écran juste avant et juste après l'affichage de [lists]. */
    fun compare(name: String, lists: List<DrawList>, atlas: Atlas, before: BufferedImage, after: BufferedImage) {
        save(name, after)
        val expected = BufferedImage(before.width, before.height, BufferedImage.TYPE_INT_RGB)
        expected.graphics.drawImage(before, 0, 0, null)
        lists.forEach { SoftwareRenderer(atlas).draw(it, expected) }

        var worst = 0
        var different = 0
        var changed = 0
        for (y in 0 until after.height) for (x in 0 until after.width) {
            val gap = gap(expected.getRGB(x, y), after.getRGB(x, y))
            worst = maxOf(worst, gap)
            if (gap > TOLERANCE) different++
            if (gap(before.getRGB(x, y), after.getRGB(x, y)) > TOLERANCE) changed++
        }
        val isSame = different <= after.width * after.height / 10_000
        if (!isSame) save("$name-attendu", expected)
        Report.check(
            "Image « $name » conforme", isSame && changed > 1000,
            "$changed pixels dessinés, $different différents, écart maximal $worst sur 255"
        )
    }

    fun isSameColor(a: Int, b: Int): Boolean = gap(a, b) <= TOLERANCE

    private fun gap(a: Int, b: Int): Int = maxOf(
        abs((a shr 16 and 0xFF) - (b shr 16 and 0xFF)), abs((a shr 8 and 0xFF) - (b shr 8 and 0xFF)), abs((a and 0xFF) - (b and 0xFF))
    )
}
