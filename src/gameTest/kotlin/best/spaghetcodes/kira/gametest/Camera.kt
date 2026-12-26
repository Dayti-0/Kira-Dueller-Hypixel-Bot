package best.spaghetcodes.kira.gametest

import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.gui.Screens
import best.spaghetcodes.kira.gui.hud.Hud
import best.spaghetcodes.kira.gui.menu.MenuWindow
import best.spaghetcodes.kira.gui.render.Canvas
import best.spaghetcodes.kira.gui.ui.Ui
import net.minecraft.client.gui.GuiScreen
import net.minecraftforge.client.event.GuiScreenEvent
import net.minecraftforge.client.event.RenderGameOverlayEvent
import net.minecraftforge.fml.common.eventhandler.EventPriority
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent
import java.awt.image.BufferedImage

/** Photographie l'écran autour des dessins de Kira, et mesure le temps qu'ils prennent. */
object Camera {

    /** Durée moyenne d'un dessin, mesurée sur les images qui ne sont pas photographiées. */
    class Timer {
        private var startedAt = 0L
        private var total = 0L
        private var count = 0

        fun start() {
            startedAt = System.nanoTime()
        }

        fun stop() {
            total += System.nanoTime() - startedAt
            count++
        }

        override fun toString() = if (count == 0) "jamais affiché" else "%.2f ms en moyenne sur %d images".format(total / 1e6 / count, count)
    }

    val menuTimer = Timer()
    val hudTimer = Timer()

    /** Nom de l'image à comparer au résultat attendu. Remis à null une fois la photo prise. */
    var compared: String? = null

    /** Nom de l'image à garder telle quelle. */
    var kept: String? = null

    private var before: BufferedImage? = null

    val menuPage: String?
        get() = mc.currentScreen?.takeIf { it.javaClass.simpleName == "MenuScreen" }?.let { (read(it, "window") as MenuWindow).page.id }

    val isEditingHud: Boolean
        get() = Screens.isEditingHud

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    fun beforeScreen(event: GuiScreenEvent.DrawScreenEvent.Pre) {
        if (canvasOf(event.gui) == null) return
        if (compared != null) before = ScreenCheck.read() else menuTimer.start()
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    fun afterScreen(event: GuiScreenEvent.DrawScreenEvent.Post) {
        val canvas = canvasOf(event.gui) ?: return
        // L'éditeur affiche d'abord le panneau qu'il permet de déplacer
        if (compared != null) compare(listOfNotNull(if (isEditingHud) hudCanvas else null, canvas)) else menuTimer.stop()
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    fun beforeHud(event: RenderGameOverlayEvent.Post) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL || mc.currentScreen != null) return
        if (compared != null) before = ScreenCheck.read() else hudTimer.start()
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    fun afterHud(event: RenderGameOverlayEvent.Post) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL || mc.currentScreen != null) return
        if (compared != null) compare(listOf(hudCanvas)) else hudTimer.stop()
        kept?.let { ScreenCheck.save(it, ScreenCheck.read()) }
        kept = null
    }

    private fun compare(canvases: List<Canvas>) {
        val name = compared ?: return
        val before = before ?: return
        compared = null
        ScreenCheck.compare(name, canvases.map { it.list }, Screens.atlas, before, ScreenCheck.read())
    }

    private val hudCanvas: Canvas
        get() = read(Hud, "canvas") as Canvas

    private fun canvasOf(screen: GuiScreen): Canvas? =
        if (screen.javaClass.name.startsWith("best.spaghetcodes.kira.gui.")) (read(screen, "ui") as Ui).canvas else null

    /** Lit un champ privé : l'essai regarde Kira de l'extérieur, sans rien y ajouter. */
    private fun read(owner: Any, field: String): Any? {
        val classes = generateSequence<Class<*>>(owner.javaClass) { it.superclass }
        val found = classes.flatMap { it.declaredFields.asSequence() }.first { it.name == field }
        found.isAccessible = true
        return found.get(owner)
    }
}
