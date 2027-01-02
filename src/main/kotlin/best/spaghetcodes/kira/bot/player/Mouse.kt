package best.spaghetcodes.kira.bot.player

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.core.Simulation
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.utils.Clock
import best.spaghetcodes.kira.utils.EntityUtils
import best.spaghetcodes.kira.utils.RandomUtils
import best.spaghetcodes.kira.utils.Task
import best.spaghetcodes.kira.utils.Tasks
import net.minecraft.client.settings.KeyBinding
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemFishingRod
import net.minecraft.item.ItemStack
import kotlin.math.roundToInt

/** Clics du bot. La visée est dans [Aim]. */
object Mouse {

    private const val LEFT_HOLD_TICKS_MIN = 1
    private const val LEFT_HOLD_TICKS_MAX = 3
    private const val JITTER_MS = 20
    private const val MIN_DELAY_MS = 5

    private var clicking = false
    private var leftHoldTicks = 0
    var isDigging = false
        private set

    /** Le jeu croit pour ce tick que sa fenêtre est au premier plan, voir [dig]. */
    private var fakesFocus = false
    private var nextClickAt = 0L
    private var rightRelease: Task? = null

    /** L'épée levée au tick précédent. */
    private var raisedSword: ItemStack? = null

    /** Faux tant qu'un clic ne ferait que freiner le bot. */
    private var isWorthClicking = true

    /** Élan des clics. Il survit à [stopClicking] : une interruption très courte ne fait pas tout reprendre à zéro. */
    private val cadence = ClickCadence()

    /** De quoi cliquer sans attendre quand le coup peut porter. */
    private val reserve = ClickReserve()

    /** Cadence du moment, ou 0 si le bot ne clique pas. */
    var clicksPerSecond = 0
        private set

    val isRightDown: Boolean
        get() = Keys.isHeld(Key.USE)

    fun startClicking() {
        if (Kira.settings.kiraHit) clicking = true
    }

    fun stopClicking() {
        clicking = false
        nextClickAt = 0L
        clicksPerSecond = 0
    }

    /**
     * Tient le clic gauche enfoncé, pour casser le bloc visé.
     *
     * Quand sa fenêtre n'est pas au premier plan, le jeu marche, frappe et mange, mais ne casse plus rien : [tick] lui
     * fait croire le contraire, un tick à la fois.
     */
    fun dig() {
        stopClicking()
        isDigging = true
        Keys.press(Key.ATTACK)
    }

    fun stopDigging() {
        isDigging = false
        Keys.release(Key.ATTACK)
    }

    /** Un seul clic gauche, que le jeu traite au tick suivant comme celui du joueur : dans le vide ou sur un bloc. */
    fun leftClick() = KeyBinding.onTick(Key.ATTACK.code)

    /** Un seul clic droit, que le jeu traite au tick suivant : tenu, il recommencerait tous les quatre ticks. */
    fun rightTap() = KeyBinding.onTick(Key.USE.code)

    /**
     * Clic droit maintenu [durationMs] millisecondes. Sans effet si le bouton est déjà enfoncé.
     *
     * @return de quoi reconnaître ce clic avec [isHolding], ou null s'il n'a pas eu lieu
     */
    fun rightClick(durationMs: Int): Task? {
        if (isRightDown) return null
        Keys.press(Key.USE)
        return Tasks.match.after(durationMs, ::releaseRight).also { rightRelease = it }
    }

    /** Vrai si le bouton est encore enfoncé par ce clic-là. */
    fun isHolding(click: Task?): Boolean = click != null && click === rightRelease && isRightDown

    /** Relâche tout de suite, et oublie la durée prévue : elle ne doit pas couper le clic suivant. */
    fun releaseRight() {
        rightRelease?.cancel()
        rightRelease = null
        Keys.release(Key.USE)
    }

    /** Faux derrière un menu ou le chat : le jeu n'y voit ni les clics droits, ni le bouton qui se relâche. */
    val isRightSeen: Boolean
        get() = mc.currentScreen?.allowUserInput != false

    /**
     * Le bouton a été relâché derrière un menu : c'est au bot de le dire au jeu. Sinon l'épée resterait levée, et le bot
     * ne frapperait plus, jusqu'à ce que le menu se ferme. À appeler à la fin de chaque tick.
     */
    fun letGo(player: EntityPlayer) {
        val held = player.heldItem
        if (player.isUsingItem) {
            raisedSword = if (Inventory.canBlock()) held else null
            if (isRightSeen || Keys.isDown(Key.USE)) return
        } else {
            val raised = raisedSword ?: return
            // Même épée, autre exemplaire : le serveur l'a renvoyée, par exemple usée par un coup. Le jeu l'a baissée
            // sans prévenir le serveur, pour qui elle est toujours levée.
            val isStillRaised = held != null && held !== raised && held.item === raised.item
            if (isStillRaised && Keys.isDown(Key.USE) && isRightSeen) return
            raisedSword = null
            if (!isStillRaised) return
        }
        raisedSword = null
        mc.playerController.onStoppedUsingItem(player)
    }

    /**
     * Appelé à chaque demi-tick.
     *
     * @param isWorthClicking faux pour sauter les clics de ce demi-tick, sans rien changer à la cadence
     */
    fun tick(player: EntityPlayer, target: EntityPlayer?, isEndOfTick: Boolean, isWorthClicking: Boolean) {
        this.isWorthClicking = isWorthClicking
        if (isEndOfTick) letGo(player)
        if (fakesFocus) mc.inGameHasFocus = false
        fakesFocus = !isEndOfTick && isDigging && !mc.inGameHasFocus && mc.currentScreen == null
        if (fakesFocus) mc.inGameHasFocus = true
        if (!isEndOfTick) reserve.refill(Kira.settings.clicksPerSecond)
        val canClick = clicking && target != null && canReach(player, target)
        if (canClick && !isEndOfTick) lookAgain()
        if (Kira.settings.progressiveClicks && Simulation.isActive) {
            // Une seule décision par tick, même sans attaque : c'est ainsi que l'élan redescend
            if (!isEndOfTick) clickProgressively(player, canClick)
        } else {
            cadence.reset()
            if (canClick) clickWhenDue(player)
        }
        if (leftHoldTicks > 0) leftHoldTicks-- else if (!isDigging) Keys.release(Key.ATTACK)
    }

    /** La canne en main, un clic ne ferait presque pas mal, et protégerait l'adversaire du coup d'épée suivant. */
    private fun canReach(player: EntityPlayer, target: EntityPlayer): Boolean =
        Kira.settings.kiraHit && !player.isUsingItem && player.heldItem?.item !is ItemFishingRod &&
            EntityUtils.getDistanceNoY(player, target) <= Kira.settings.maxDistanceAttack

    /** La cadence monte au début d'une attaque, au lieu d'atteindre sa cible d'un coup. */
    private fun clickProgressively(player: EntityPlayer, canClick: Boolean) {
        val isDue = cadence.update(System.nanoTime(), canClick, CadenceSettings.of(Kira.settings))
        nextClickAt = 0L
        clicksPerSecond = cadence.currentCps.roundToInt()
        if (isDue || canClick && canHitNow()) click(player)
    }

    /**
     * L'adversaire est au bout de l'épée et n'est plus protégé. Attendre ici le prochain clic de la cadence, jusqu'à
     * quatre ticks plus tard au début d'une attaque, lui laisserait le temps de frapper le premier ou de sortir de portée.
     */
    private fun canHitNow(): Boolean = isWorthClicking && reserve.isReady && mc.objectMouseOver?.entityHit != null

    /** Le clic part au plus près du moment prévu. */
    private fun clickWhenDue(player: EntityPlayer) {
        if (nextClickAt == 0L) scheduleNextClick()
        if (Clock.now() >= nextClickAt) {
            click(player)
            scheduleNextClick()
        }
    }

    /**
     * Le jeu ne cherche ce que vise le bot qu'à chaque image, avec des places d'avant ce tick : à trente images par seconde,
     * un demi-tick de retard. Il le refait lui-même avant de traiter les clics d'un joueur, mais après ceux du bot.
     */
    private fun lookAgain() = mc.entityRenderer.getMouseOver(1f)

    private fun click(player: EntityPlayer) {
        if (!isWorthClicking) return
        reserve.spend()
        player.swingItem()
        Keys.press(Key.ATTACK)
        leftHoldTicks = RandomUtils.randomIntInRange(LEFT_HOLD_TICKS_MIN, LEFT_HOLD_TICKS_MAX)
        mc.objectMouseOver?.entityHit?.let { mc.playerController.attackEntity(player, it) }
    }

    /** La cadence varie d'un clic par seconde au plus à chaque clic, sans jamais s'arrêter net. */
    private fun scheduleNextClick() {
        val range = Kira.settings.clicksPerSecond
        clicksPerSecond = if (clicksPerSecond == 0) {
            RandomUtils.randomIntInRange(range.first, range.last)
        } else {
            (clicksPerSecond + RandomUtils.randomIntInRange(-1, 1)).coerceIn(range)
        }
        val delay = 1000 / clicksPerSecond + RandomUtils.randomIntInRange(-JITTER_MS, JITTER_MS)
        nextClickAt = Clock.now() + delay.coerceAtLeast(MIN_DELAY_MS)
    }
}
