package best.spaghetcodes.kira.gui.render

import java.awt.image.BufferedImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Les briques du dessin, vérifiées au pixel près. */
class RenderTest {

    private val white = 0xFFFFFFFF.toInt()
    private val style = TextStyle(FontFace.MEDIUM, 13f)

    private fun render(width: Int, height: Int, scale: Float = 1f, atlas: Atlas = Atlas(), draw: Canvas.() -> Unit): BufferedImage {
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until height) for (x in 0 until width) image.setRGB(x, y, 0xFF000000.toInt())
        val canvas = Canvas(atlas)
        canvas.begin(width, height, scale)
        canvas.draw()
        SoftwareRenderer(atlas).draw(canvas.list, image)
        return image
    }

    private fun BufferedImage.gray(x: Int, y: Int) = getRGB(x, y) and 0xFF

    // --- Formes

    @Test
    fun `a rectangle fills exactly its pixels`() {
        val image = render(20, 10) { rect(Box(3f, 2f, 5f, 4f), white) }
        for (y in 0 until 10) for (x in 0 until 20) {
            assertEquals(if (x in 3..7 && y in 2..5) 255 else 0, image.gray(x, y), "$x, $y")
        }
    }

    @Test
    fun `edges stay on whole pixels at any scale`() {
        val image = render(40, 40, scale = 1.25f) { rect(Box(3.3f, 3.3f, 10.1f, 10.1f), white) }
        val values = (0 until 40).flatMap { y -> (0 until 40).map { x -> image.gray(x, y) } }.toSet()
        assertEquals(setOf(0, 255), values)
    }

    @Test
    fun `a round rectangle has four identical smooth corners`() {
        val image = render(40, 30) { roundRect(Box(0f, 0f, 40f, 30f), 10f, white) }
        assertEquals(0, image.gray(0, 0))
        assertEquals(255, image.gray(20, 0))
        assertEquals(255, image.gray(0, 15))
        var smooth = 0
        for (y in 0 until 15) for (x in 0 until 20) {
            val value = image.gray(x, y)
            if (value in 1..254) smooth++
            for (other in listOf(image.gray(39 - x, y), image.gray(x, 29 - y), image.gray(39 - x, 29 - y))) assertEquals(value, other, "$x, $y")
        }
        assertTrue(smooth in 5..30, "$smooth pixels intermédiaires")
    }

    @Test
    fun `an outline leaves the middle empty`() {
        val image = render(30, 30) { outline(Box(2f, 2f, 26f, 26f), 8f, white, thickness = 2f) }
        assertEquals(0, image.gray(15, 15))
        assertEquals(listOf(0, 255, 255, 0), (1..4).map { image.gray(15, it) })
    }

    @Test
    fun `nothing leaves a clipped area`() {
        val image = render(20, 20) {
            clip(Box(5f, 5f, 10f, 10f)) {
                clip(Box(0f, 0f, 8f, 20f)) { rect(Box(0f, 0f, 20f, 20f), white) }
            }
            rect(Box(19f, 19f, 1f, 1f), white)
        }
        for (y in 0 until 20) for (x in 0 until 20) {
            val expected = (x in 5..7 && y in 5..14) || (x == 19 && y == 19)
            assertEquals(if (expected) 255 else 0, image.gray(x, y), "$x, $y")
        }
    }

    @Test
    fun `opacity applies to everything drawn after it`() {
        val image = render(4, 1) {
            opacity = 0.5f
            rect(Box(0f, 0f, 2f, 1f), white)
            opacity = 1f
            rect(Box(2f, 0f, 2f, 1f), white)
        }
        assertEquals(128, image.gray(0, 0), "à moitié")
        assertEquals(255, image.gray(3, 0))
    }

    // --- Textes

    @Test
    fun `text is drawn inside its line`() {
        val image = render(120, 40) { text("Épée", 10f, 20f, style, white) }
        val rows = (0 until 40).filter { y -> (0 until 120).any { image.gray(it, y) > 40 } }
        val columns = (0 until 120).filter { x -> (0 until 40).any { image.gray(x, it) > 40 } }
        assertTrue(rows.first() in 9..13 && rows.last() in 23..29, "$rows")
        assertTrue(columns.first() in 10..12 && columns.last() < 50, "$columns")
    }

    @Test
    fun `a text too long ends with three dots and fits`() {
        lateinit var shown: String
        val atlas = Atlas()
        val canvas = object : Canvas(atlas) {
            fun shortened(text: String, width: Float) = shorten(text, style, width)
        }
        canvas.begin(200, 20, 1f)
        shown = canvas.shortened("Temps entre deux lancers de canne", 100f)
        assertTrue(shown.endsWith("…") && shown.length > 8, shown)
        assertTrue(canvas.textWidth(shown, style) <= 100f)
        assertEquals("…", canvas.shortened("Temps", 1f))
    }

    @Test
    fun `a wrapped text keeps all its words`() {
        val canvas = Canvas(Atlas()).apply { begin(200, 20, 1f) }
        val text = "Le bot range son épée, sort la canne puis\nrevient au corps à corps"
        val lines = canvas.wrap(text, style, 90f)
        assertEquals(text.replace("\n", " "), lines.joinToString(" "))
        assertTrue(lines.all { canvas.textWidth(it, style) <= 90f }, "$lines")
        assertEquals(listOf("Anticonstitutionnellement"), canvas.wrap("Anticonstitutionnellement", style, 20f))
    }

    // --- Lettres

    @Test
    fun `the coverage of a pixel is exact`() {
        val raster = Rasterizer(4, 3, scaleX = 1f, scaleY = 1f, originX = 0f, originY = 0f)
        fun square(x0: Float, y0: Float, x1: Float, y1: Float) = raster.run {
            moveTo(x0, y0)
            lineTo(x1, y0)
            lineTo(x1, y1)
            lineTo(x0, y1)
            lineTo(x0, y0)
        }
        square(0.5f, 0f, 3f, 2.25f)
        val coverage = raster.coverage().map { it.toInt() and 0xFF }
        val expected = listOf(128, 255, 255, 0, 128, 255, 255, 0, 32, 64, 64, 0)
        expected.zip(coverage).forEachIndexed { i, (a, b) -> assertEquals(a.toFloat(), b.toFloat(), 1f, "pixel $i") }
    }

    // --- Texture

    @Test
    fun `images never overlap in the texture`() {
        val atlas = Atlas(128)
        val taken = Array(128) { BooleanArray(128) }
        for (i in 0 until 200) {
            val width = 3 + i * 7 % 17
            val height = 4 + i * 5 % 13
            val sprite = atlas.sprite(i) { add(width, height, 0, 0) { -1 } }
            if (atlas.isFull) break
            for (y in sprite.y until sprite.y + height) for (x in sprite.x until sprite.x + width) {
                assertFalse(taken[y][x], "image $i")
                taken[y][x] = true
            }
        }
        assertTrue(atlas.isFull)
    }

    @Test
    fun `a full texture grows before the next image`() {
        val atlas = Atlas(64)
        fun big() = atlas.sprite("grand") { add(100, 100, 0, 0) { -1 } }
        assertEquals(0, big().width)
        assertTrue(atlas.isFull)

        atlas.beginFrame()
        assertEquals(128, atlas.size)
        assertFalse(atlas.isFull)
        assertEquals(100, big().width)
        assertEquals(0 to 128, atlas.dirtyFrom to atlas.dirtyTo)
    }

    @Test
    fun `a long list keeps everything`() {
        val image = render(60, 60) {
            for (y in 0 until 60) for (x in 0 until 60) if ((x + y) % 2 == 0) rect(Box(x.toFloat(), y.toFloat(), 1f, 1f), white)
        }
        for (y in 0 until 60) for (x in 0 until 60) assertEquals(if ((x + y) % 2 == 0) 255 else 0, image.gray(x, y))
    }

    // --- Taille de l'interface

    @Test
    fun `the interface grows with the screen and always fits`() {
        assertEquals(1f, ScreenScale.of(854, 480))
        assertEquals(1f, ScreenScale.of(1366, 768))
        assertEquals(1.25f, ScreenScale.of(1920, 1080))
        assertEquals(2.5f, ScreenScale.of(3840, 2160))
        for (width in 400..4000 step 250) for (height in 300..2200 step 150) for (preference in -1..1) {
            val scale = ScreenScale.of(width, height, preference)
            assertTrue(width / scale >= 853.9f && height / scale >= 479.9f, "$width×$height")
        }
    }
}
