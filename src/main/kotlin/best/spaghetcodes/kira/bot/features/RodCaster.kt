package best.spaghetcodes.kira.bot.features

import best.spaghetcodes.kira.bot.Bot
import best.spaghetcodes.kira.bot.Script
import best.spaghetcodes.kira.bot.pause
import best.spaghetcodes.kira.bot.player.Aim
import best.spaghetcodes.kira.bot.player.Inventory
import best.spaghetcodes.kira.bot.player.Mouse
import best.spaghetcodes.kira.bot.waitUntil
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.utils.Clock
import best.spaghetcodes.kira.utils.EntityUtils
import best.spaghetcodes.kira.utils.RandomUtils
import net.minecraft.entity.player.EntityPlayer

/**
 * Lance la canne à pêche pour repousser l'adversaire, puis reprend l'épée. Sans canne, une boule de neige : voir [Thrower].
 *
 * Quand les derniers lancers ont manqué leur cible, les suivants sont espacés ; quand ils touchent,
 * ils se rapprochent.
 *
 * @param cooldownMs temps minimal entre deux lancers
 * @param maxBias allongement maximal de ce temps après plusieurs échecs
 */
class RodCaster(private val cooldownMs: Int, private val maxBias: Float) {

    private val gesture = Script()
    private var castAt = 0L
    private var bias = 1.0f
    private var isWatching = false
    private var hurtTimeAtCast = 0
    private var flightAtCast = 0

    /** Le serveur n'a pas encore montré l'hameçon du dernier lancer. */
    private var awaitsHook = false

    private var hits = 0
    private var misses = 0

    val isBusy: Boolean
        get() = gesture.isRunning

    /** Le lancer attend que le regard soit en place. */
    var isAiming = false
        get() = field && isBusy
        private set

    private var isSwordBack = false

    /** La canne est en main, ou va l'être. Faux dès que l'épée est reprise, même si [isBusy] dure encore un peu. */
    val holdsHands: Boolean
        get() = isBusy && !isSwordBack

    val isReady: Boolean
        get() = Clock.now() - castAt >= (cooldownMs * bias).toLong()

    fun cast(opponent: EntityPlayer, thrower: Thrower) = gesture.run {
        isSwordBack = false
        Mouse.releaseRight()
        Aim.projectile = thrower.projectile
        isAiming = true
        // L'hameçon part là où le serveur a vu le bot regarder au tick d'avant : lancer trop tôt le perd à côté
        waitUntil(MAX_AIM_MS) { Aim.isSettled }
        Inventory.selectSlot(thrower.slot())
        castAt = Clock.now()
        isWatching = true
        hurtTimeAtCast = opponent.hurtTime
        flightAtCast = Aim.flightMs
        // Celui du lancer d'avant est peut-être encore affiché : il fausserait la mesure
        awaitsHook = thrower == Thrower.ROD && mc.thePlayer?.fishEntity == null
        val before = thrower.count()
        Mouse.rightClick(RandomUtils.randomIntInRange(70, 95))
        if (thrower == Thrower.BALL) {
            // Une seule : la suivante n'aurait aucun effet tant que l'adversaire recule de celle-ci
            waitUntil(MAX_THROW_MS) { thrower.count() < before }
            isAiming = false
            if (thrower.isChosen()) Inventory.select("sword")
            isSwordBack = true
            return@run
        }
        yield(CLICK_MS)
        isAiming = false
        // Changer d'objet fait disparaître l'hameçon : on attend qu'il soit arrivé
        val flight = Aim.flightMs.coerceAtMost(MAX_FLIGHT_MS)
        waitUntil(RandomUtils.randomIntInRange(flight, flight + 50)) { isInSwordReach(opponent) }
        // Le bot a pu se mettre à manger entre-temps : l'épée lui prendrait la place, et resterait levée
        if (Inventory.hasChosen("rod")) Inventory.select("sword")
        isSwordBack = true
        yield(SWAP_BACK_MS)
    }

    /** L'adversaire est arrivé sur le bot avant l'hameçon : un coup d'épée vaut mieux. */
    private fun isInSwordReach(opponent: EntityPlayer): Boolean =
        mc.thePlayer?.let { EntityUtils.getDistanceNoY(it, opponent) < SWORD_REACH } ?: false

    /** À appeler à chaque passage : devine si le dernier lancer a touché. */
    fun watch(opponent: EntityPlayer) {
        val elapsed = Clock.now() - castAt
        if (awaitsHook && mc.thePlayer?.fishEntity != null) {
            awaitsHook = false
            Bot.onHookSeen(elapsed)
        }
        if (!isWatching) return
        // Le temps que l'hameçon arrive, et que le serveur le dise
        val latest = flightAtCast + Bot.serverDelayMs + MARGIN_MS
        if (elapsed in EARLIEST_HIT_MS..latest && opponent.hurtTime > 0 && opponent.hurtTime != hurtTimeAtCast) {
            isWatching = false
            hits++
            bias = maxOf(0.85f, bias * 0.92f)
        } else if (elapsed > latest) {
            isWatching = false
            misses++
            if (misses - hits >= 2) bias = minOf(maxBias, bias * 1.10f)
        }
    }

    private companion object {
        /** Un adversaire qui change sans cesse de direction ne se laisse jamais viser : au bout d'un moment, on tente. */
        const val MAX_AIM_MS = 150

        /** Un hameçon n'a plus rien à toucher après ça. Un adversaire qui s'enfuit ferait attendre jusqu'à trois secondes. */
        const val MAX_FLIGHT_MS = 650

        /** Distance à laquelle un coup d'épée porte au clic suivant. */
        const val SWORD_REACH = 3.3f

        /** Le jeu ne lit les clics qu'une fois par tick. */
        const val CLICK_MS = 50L

        /** Une boule part au tick qui suit le clic. Au-delà, le jeu ne l'a pas lu. */
        const val MAX_THROW_MS = 150

        /**
         * Temps minimal passé l'épée en main. Si le serveur n'a pas le temps de la voir, l'hameçon reste lancé :
         * le clic suivant le ramène au lieu de le relancer, et use la canne jusqu'à la casser.
         */
        const val SWAP_BACK_MS = 100L

        const val EARLIEST_HIT_MS = 80L
        const val MARGIN_MS = 150L
    }
}
