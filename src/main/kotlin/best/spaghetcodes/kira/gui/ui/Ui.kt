package best.spaghetcodes.kira.gui.ui

import best.spaghetcodes.kira.gui.render.Align
import best.spaghetcodes.kira.gui.render.Box
import best.spaghetcodes.kira.gui.render.Canvas
import kotlin.math.abs
import kotlin.math.exp

/** Copier-coller du système. */
interface Clipboard {
    fun read(): String
    fun write(text: String)
}

/**
 * L'interface est redessinée en entier à chaque image, et chaque élément lit lui-même la souris au
 * moment où il s'affiche : il n'y a ni arbre de composants à tenir à jour, ni état en double.
 *
 * Ce qui doit durer d'une image à l'autre est gardé ici sous l'identifiant de l'élément : animation,
 * bouton enfoncé, texte en cours de saisie, liste ouverte.
 */
class Ui(val canvas: Canvas, val clipboard: Clipboard) {

    /** Ce que la souris fait à un élément. */
    class Touch(val isHovered: Boolean, val isHeld: Boolean, val isPressed: Boolean, val isClicked: Boolean)

    val input = Input()
    var isAnimated = true

    private class Animated(var value: Float)

    /** Position d'une zone qui défile, et hauteur de son contenu à l'image précédente. */
    internal class Scroll {
        var target = 0f
        var contentHeight = 0f
    }

    private val animations = HashMap<String, Animated>()
    internal val scrolls = HashMap<String, Scroll>()

    /** Bouton tenu d'un curseur qui en a deux. */
    internal var heldKnob = ""

    private var lastFrameAt = 0L
    private var elapsed = 0f

    /** Élément sur lequel le bouton a été enfoncé : il garde la souris jusqu'au relâchement. */
    private var active: String? = null

    /** Champ de texte en cours de modification. */
    var editor: TextEditor? = null
        private set
    private var finished: TextEditor? = null

    /** Joué à chaque clic utile : le bruit des boutons de Minecraft. */
    var clickSound: () -> Unit = {}

    private var popup: Popup? = null
    private var isMouseTaken = false

    private var tooltip: String? = null
    private var tooltipSince = 0L
    private var isTooltipInstant = false

    private var toast: String? = null
    private var toastUntil = 0L

    /** Heure de l'image en cours, en millisecondes. */
    var now = 0L
        private set

    fun begin(pixelWidth: Int, pixelHeight: Int, scale: Float, now: Long) {
        canvas.begin(pixelWidth, pixelHeight, scale)
        elapsed = if (lastFrameAt == 0L) 0f else (now - lastFrameAt).coerceIn(0, 100) / 1000f
        lastFrameAt = now
        this.now = now
        tooltip = null

        val popup = popup
        if (popup != null) {
            isMouseTaken = popup.area.contains(input.mouseX, input.mouseY)
            if (input.isPressed && !isMouseTaken) {
                this.popup = null
                input.consumePress()
            }
        }
    }

    /** Dessine ce qui passe par-dessus tout le reste, puis oublie les évènements de cette image. */
    fun end() {
        isMouseTaken = false
        popup?.draw(this)
        drawTooltip()
        drawToast()
        // Un clic à côté d'un champ termine la saisie
        if (input.isPressed) editor?.let { if (!it.wasTouched) stopEditing() }
        editor?.wasTouched = false
        if (input.isReleased || !input.isDown) active = null
        input.endFrame()
    }

    // --- Animations

    /** Valeur qui glisse vers [target] d'image en image. La première fois, elle part de [start]. */
    fun animate(id: String, target: Float, start: Float = target, speed: Float = 18f): Float {
        val animated = animations.getOrPut(id) { Animated(start) }
        val gap = target - animated.value
        animated.value = if (!isAnimated || abs(gap) < 0.002f) target else animated.value + gap * (1 - exp(-speed * elapsed))
        return animated.value
    }

    fun animate(id: String, isOn: Boolean, speed: Float = 18f): Float = animate(id, if (isOn) 1f else 0f, speed = speed)

    /** L'élément réapparaîtra comme la première fois. */
    fun forgetAnimation(id: String) {
        animations.remove(id)
    }

    // --- Souris

    fun isHovered(box: Box): Boolean {
        if (isMouseTaken || !box.contains(input.mouseX, input.mouseY)) return false
        val clip = canvas.list.clip
        val x = (input.mouseX * canvas.scale).toInt()
        val y = (input.mouseY * canvas.scale).toInt()
        return x >= clip.left && x < clip.right && y >= clip.top && y < clip.bottom
    }

    /** Rend [box] cliquable. Le clic compte au relâchement, si la souris est toujours dessus. */
    fun touch(id: String, box: Box): Touch {
        val isHovered = isHovered(box) && (active == null || active == id)
        val isPressed = isHovered && input.isPressed
        if (isPressed) active = id
        val isActive = active == id
        return Touch(
            isHovered = isHovered,
            isHeld = isActive && (input.isDown || isPressed),
            isPressed = isPressed,
            isClicked = isActive && input.isReleased && isHovered
        )
    }

    /** Comme [touch], pour ce qui n'a besoin que du clic. */
    fun isClicked(id: String, box: Box): Boolean = touch(id, box).isClicked.also { if (it) clickSound() }

    // --- Saisie de texte

    fun startEditing(id: String, text: String, maxLength: Int) {
        stopEditing()
        editor = TextEditor(id, text, maxLength).also { it.wasTouched = true }
    }

    fun stopEditing() {
        finished = editor ?: return
        editor = null
    }

    /** Texte du champ [id] s'il vient d'être terminé. Ne le donne qu'une fois. */
    fun takeFinished(id: String): String? {
        val done = finished?.takeIf { it.id == id } ?: return null
        finished = null
        return done.text
    }

    // --- Par-dessus le reste

    fun open(popup: Popup) {
        this.popup = popup
    }

    fun isOpen(id: String): Boolean = popup?.id == id

    fun closePopup() {
        popup = null
    }

    val hasPopup: Boolean
        get() = popup != null

    /**
     * Explication affichée près de la souris, à demander tant que l'élément est survolé. Elle attend un
     * peu avant d'apparaître, sauf si [isInstant] est vrai.
     */
    fun tooltip(text: String, isInstant: Boolean = false) {
        tooltip = text
        isTooltipInstant = isInstant
    }

    /** Court message en bas de l'écran. */
    fun toast(text: String) {
        toast = text
        toastUntil = now + TOAST_MS
        forgetAnimation("toast")
    }

    private fun drawTooltip() {
        val text = tooltip
        if (text == null) {
            tooltipSince = 0L
            return
        }
        if (tooltipSince == 0L) tooltipSince = now
        if (!isTooltipInstant && now - tooltipSince < TOOLTIP_DELAY_MS) return

        val lines = text.split("\n")
        val width = lines.maxOf { canvas.textWidth(it, Theme.SMALL) } + 20f
        val height = lines.size * 16f + 12f
        val x = (input.mouseX + 12f).coerceAtMost(canvas.width - width - 6f)
        val y = (input.mouseY + 18f).let { if (it + height > canvas.height - 6f) input.mouseY - height - 8f else it }
        val box = Box(x, y, width, height)
        canvas.glow(box.moved(0f, 3f), 7f, 12f, SHADOW)
        canvas.roundRect(box, 7f, Theme.POPUP)
        canvas.outline(box, 7f, Theme.TRACK)
        lines.forEachIndexed { i, line ->
            canvas.text(line, x + 10f, y + 14f + i * 16f, Theme.SMALL, if (i == 0) Theme.TEXT else Theme.TEXT_SOFT)
        }
    }

    private fun drawToast() {
        val text = toast ?: return
        val isLeaving = now > toastUntil
        val visible = animate("toast", if (isLeaving) 0f else 1f, start = 0f)
        if (isLeaving && visible < 0.02f) {
            toast = null
            return
        }
        val width = canvas.textWidth(text, Theme.LABEL) + 32f
        val box = Box(canvas.width / 2 - width / 2, canvas.height - 24f - 34f * visible, width, 34f)
        canvas.opacity = visible
        canvas.glow(box.moved(0f, 4f), 10f, 16f, SHADOW)
        canvas.roundRect(box, 10f, Theme.POPUP)
        canvas.outline(box, 10f, Theme.TRACK)
        canvas.text(text, box.centerX, box.centerY, Theme.LABEL, Theme.TEXT, Align.CENTER)
        canvas.opacity = 1f
    }

    private companion object {
        const val TOOLTIP_DELAY_MS = 350L
        const val TOAST_MS = 2_600L
        const val SHADOW = 0x99 shl 24
    }
}

/** Petite fenêtre au-dessus du reste. Un clic à côté la ferme. */
interface Popup {
    val id: String
    val area: Box
    fun draw(ui: Ui)
}
