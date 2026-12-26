package best.spaghetcodes.kira.gui.hud

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.bot.Bot
import best.spaghetcodes.kira.bot.player.Mouse
import best.spaghetcodes.kira.core.KiraLog
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.gui.Screens
import best.spaghetcodes.kira.gui.render.Box
import best.spaghetcodes.kira.gui.render.Canvas
import best.spaghetcodes.kira.gui.render.GlRenderer
import best.spaghetcodes.kira.stats.Stats
import best.spaghetcodes.kira.utils.Clock
import net.minecraftforge.client.event.RenderGameOverlayEvent
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent

/** Affiche le panneau par-dessus le jeu. */
object Hud {

    private const val UPDATE_EVERY_MS = 100L

    /** Ce qui a été dessiné la dernière fois. Tant que rien ne change, la même liste est réutilisée. */
    private data class Drawn(val content: HudContent, val box: Box, val width: Int, val height: Int, val scale: Float, val atlas: Int)

    private val canvas = Canvas(Screens.atlas)
    private var content: HudContent? = null
    private var updateAt = 0L
    private var drawn: Drawn? = null
    private var hasFailed = false

    @SubscribeEvent
    fun onRenderOverlay(event: RenderGameOverlayEvent.Post) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL || hasFailed) return
        if (!Kira.settings.showStatsOverlay || mc.gameSettings.showDebugInfo || Screens.isEditingHud) return
        try {
            draw()
        } catch (e: Exception) {
            // Mieux vaut perdre l'affichage que la partie en cours
            hasFailed = true
            KiraLog.error("Erreur d'affichage, panneau retiré jusqu'au prochain lancement", e)
        }
    }

    fun draw() {
        val now = Clock.now()
        val content = content?.takeIf { now < updateAt } ?: currentContent().also {
            content = it
            updateAt = now + UPDATE_EVERY_MS
        }
        val width = mc.displayWidth
        val height = mc.displayHeight
        val scale = HudPanel.scale(width, height, Kira.settings)
        val box = HudPanel.place(width / scale, height / scale, Kira.settings)
        val wanted = Drawn(content, box, width, height, scale, Screens.atlas.generation)
        if (wanted != drawn || Screens.atlas.isFull) {
            canvas.begin(width, height, scale)
            HudPanel.draw(canvas, box, content)
            drawn = wanted.copy(atlas = Screens.atlas.generation)
        }
        GlRenderer.draw(canvas.list, Screens.atlas)
    }

    private fun currentContent() = HudContent.of(
        Bot.isRunning, Bot.mode, Stats.session(), Bot.runningMs, Mouse.clicksPerSecond, Kira.settings.hudDetails
    )
}
