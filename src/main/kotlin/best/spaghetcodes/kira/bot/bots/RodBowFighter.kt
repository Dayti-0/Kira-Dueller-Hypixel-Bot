package best.spaghetcodes.kira.bot.bots

import best.spaghetcodes.kira.bot.Match
import best.spaghetcodes.kira.bot.Strategy
import best.spaghetcodes.kira.bot.features.Approach
import best.spaghetcodes.kira.bot.features.ArrowDefence
import best.spaghetcodes.kira.bot.features.BowShooter
import best.spaghetcodes.kira.bot.features.Chase
import best.spaghetcodes.kira.bot.features.OpponentWatch
import best.spaghetcodes.kira.bot.features.RodDefence
import best.spaghetcodes.kira.bot.features.RodParams
import best.spaghetcodes.kira.bot.features.RodTactics
import best.spaghetcodes.kira.bot.features.Side
import best.spaghetcodes.kira.bot.features.SideShot
import best.spaghetcodes.kira.bot.features.Strafe
import best.spaghetcodes.kira.bot.features.SwordParry
import best.spaghetcodes.kira.bot.player.Aim
import best.spaghetcodes.kira.bot.player.Inventory
import best.spaghetcodes.kira.bot.player.Mouse
import best.spaghetcodes.kira.bot.player.Movement
import best.spaghetcodes.kira.bot.tuning.ParamValues
import best.spaghetcodes.kira.utils.EntityUtils
import best.spaghetcodes.kira.utils.RandomUtils
import best.spaghetcodes.kira.utils.WorldUtils
import net.minecraft.entity.player.EntityPlayer

/**
 * Façon de jouer Classic : canne à moyenne distance, arc de loin, épée au contact. Esquive les flèches, et
 * ne les pare à l'épée que s'il n'a ni le temps ni la place de les éviter.
 *
 * [Classic] et [ClassicV2] partagent tout le combat et ne diffèrent que par leurs réglages, leur
 * début de partie et leurs sauts.
 *
 * @param chase la poursuite d'un adversaire qui refuse le contact
 * @param sideShotFrom distance où tirer en saut de côté sur un adversaire sans arc en main
 */
abstract class RodBowFighter(
    match: Match,
    values: ParamValues,
    protected val chase: Chase = Chase(),
    sideShotFrom: Float = SideShot.CALM_DISTANCE
) : Strategy(match) {

    private val params = ClassicParams(values)
    private val rodParams = RodParams(values)
    protected val opponentWatch = OpponentWatch(values)
    protected val bow = BowShooter()
    protected val parry = SwordParry()
    protected val rod = RodTactics(rodParams, opponentWatch, bow)
    private val arrows = ArrowDefence(bow, opponentWatch, parry)
    private val approach = Approach(opponentWatch)
    private val sideShot = SideShot(bow, opponentWatch, sideShotFrom)
    private val defence = RodDefence(match, rod, opponentWatch)

    protected var hurtAt = 0L
        private set

    // Arc
    private val openVolleySize = if (params.openVolleyMax > 1) RandomUtils.randomIntInRange(1, params.openVolleyMax) else 1
    private var openVolleyShots = 0
    private var openFrom = 0L
    private var openUntil = 0L
    private var openShotAt = 0L
    private var reactiveShotAt = 0L

    // --- Ce qui change d'une version à l'autre

    /** Appelé à chaque passage avant tout le reste. Faux tant que le combat ne doit pas commencer. */
    protected open fun isReady(player: EntityPlayer): Boolean = true

    protected abstract fun updateJump(player: EntityPlayer, distance: Float)

    protected abstract fun jumpToClose(player: EntityPlayer, opponent: EntityPlayer, distance: Float)

    /** Vrai si l'adversaire bande ou va sans doute bander son arc. */
    protected open val isBowThreat: Boolean
        get() = opponentWatch.isAiming

    protected open fun onBowDrawn() {}

    protected open fun onArrowShot() {}

    /** Faux si mieux vaut courir sur l'adversaire que lui tirer dessus. Répondre à son arc reste permis. */
    protected open val isBowWorthIt: Boolean
        get() = true

    /** Vrai s'il faut rendre ses flèches à un archer qui refuse le contact, avant même de s'abriter ou de les esquiver. */
    protected open fun answersArcher(distance: Float): Boolean = false

    /** Vrai s'il faut tirer, même de près, sur celui que le bot n'arrive pas à rejoindre sous ses hameçons. */
    protected open fun shootsCamper(distance: Float): Boolean = false

    /** Vrai si la vie remonte assez pour qu'il vaille la peine de se tenir à l'écart. */
    protected open val canWaitForHealth: Boolean
        get() = true

    /** Un danger du terrain ou une pluie de flèches passe avant le combat. Vrai si le bot s'en occupe. */
    protected open fun avoidHazards(player: EntityPlayer, opponent: EntityPlayer, distance: Float): Boolean = false

    /** Un adversaire hors d'atteinte ne se poursuit pas. Vrai si le bot attend qu'il revienne. */
    protected open fun waitsForOpponent(player: EntityPlayer, opponent: EntityPlayer, distance: Float): Boolean = false

    /** Faux si tirer ne servirait à rien, par exemple dans un mur. */
    protected open fun canShoot(player: EntityPlayer, opponent: EntityPlayer): Boolean = true

    /** Faux si l'hameçon n'arriverait pas jusqu'à l'adversaire. */
    protected open fun canThrow(player: EntityPlayer, opponent: EntityPlayer): Boolean = true

    /** Vrai pour lancer la canne sur un archer tout en zigzaguant sous ses flèches, et même s'il refuse le contact depuis longtemps. */
    protected open val castsAtArcher: Boolean
        get() = false

    /** Distances où tirer même sur un adversaire qui fait face et n'a pas sorti son arc. */
    protected open val freeShotDistance: ClosedFloatingPointRange<Float>
        get() = FREE_SHOT_DISTANCE

    protected val isRodReady: Boolean
        get() = rod.isReady && Inventory.has("rod")

    protected fun castRod(opponent: EntityPlayer, distance: Float) = rod.cast(opponent, distance)

    /** Rend le regard et les touches avant un autre geste. */
    protected fun standDown() {
        sideShot.stop()
        chase.stop()
        approach.stop()
        Strafe.stop()
        Movement.stopJumping()
    }

    // --- Déroulement

    protected fun startFight() {
        Aim.start()
        Movement.startForward()
        Mouse.startClicking()
    }

    override fun onStart() {
        openUntil = now() + 4500
        openFrom = now() + RandomUtils.randomIntInRange(700, 1100)
    }

    override fun onTick(player: EntityPlayer, opponent: EntityPlayer, distance: Float) {
        if (!isReady(player)) return
        val now = now()

        if (!player.isSprinting) Movement.startSprinting()
        Mouse.startClicking()
        approach.stop()
        opponentWatch.update(opponent)
        rod.observe(opponent, distance)
        if (player.hurtTime > 0) hurtAt = now
        chase.observe(player, opponent, distance)
        parry.update()
        if (chase.isKeptAway && answersArcher(distance) && !isBusy() && !Mouse.isRightDown && Inventory.count("arrow") > 0 && canShoot(player, opponent)) {
            return shoot(player, opponent, distance) {}
        }
        if (sideShot.tick(player)) return
        if (shootsCamper(distance) && !isBusy() && !Mouse.isRightDown && Inventory.count("arrow") > 0 && canShoot(player, opponent)) {
            return shoot(player, opponent, distance) {}
        }
        if (avoidHazards(player, opponent, distance)) return
        if (arrows.tick(player, distance, isRodOut = rod.isBusy, keepsAway = defence.isHolding)) {
            if (castsAtArcher && !isBusy() && !parry.isActive && canThrow(player, opponent)) rod.castAtArcher(opponent, distance)
            return
        }
        if (waitsForOpponent(player, opponent, distance)) return
        if (canWaitForHealth && defence.tick(player, opponent, distance)) return chase.stop()
        val turnsAway = EntityUtils.entityFacingAway(player, opponent)
        val canShoot = canShoot(player, opponent)
        // Tenu à distance, il n'a pas l'épée à portée : ses flèches et son hameçon passent avant la poursuite
        if (chase.isKeptAway && canShoot && tryBow(player, opponent, distance, turnsAway)) return
        if (chase.isKeptAway && tryRod(player, opponent, distance)) return
        if (chase.tick(player, opponent, distance, canRun = !isBusy() && !Mouse.isRightDown)) return

        updateJump(player, distance)
        Movement.startForward()
        if (distance < 1.5f && !isBusy() && !Inventory.isHolding("sword")) Inventory.select("sword")
        if (bow.isDrawing && distance < params.bowCancelCloseDist) bow.cancel()
        if (!isBusy() && !Mouse.isRightDown && now - hurtAt > 260) jumpToClose(player, opponent, distance)

        if (tryRod(player, opponent, distance)) return
        if (canShoot && tryBow(player, opponent, distance, turnsAway)) return
        if (sideShot.keepsSide()) return
        if (!approach.tick(player, opponent, distance, canLookAway = !isBusy() && !turnsAway)) strafe(player, opponent, distance, turnsAway)
    }

    /** Un projectile est en route : ni canne, ni arc, ni parade pour l'instant. */
    protected fun isBusy(): Boolean = bow.isBusy || rod.isBusy || sideShot.isActive

    override fun gestures() = ongoing(
        "canne" to rod.isBusy, "arc" to bow.isBusy, "élan-de-côté" to sideShot.isActive, "pare" to parry.isActive, "esquive-flèche" to arrows.isActive,
        "poursuite" to chase.isRunning, "tenu-à-distance" to chase.isKeptAway,
        "approche-en-biais" to approach.isRunning, "recul-pour-la-vie" to defence.isHolding
    )

    override val areHandsFree: Boolean
        get() = !bow.isBusy && !sideShot.isActive && !rod.holdsHands && !parry.isActive

    /** Lance la canne si la situation s'y prête. */
    protected fun tryRod(player: EntityPlayer, opponent: EntityPlayer, distance: Float): Boolean =
        (chase.letsRod || castsAtArcher && opponentWatch.usedBowWithin(ARCHER_MS)) && canThrow(player, opponent) && rod.tryCast(player, opponent, distance, isBowThreat)

    // --- Arc

    private fun tryBow(player: EntityPlayer, opponent: EntityPlayer, distance: Float, turnsAway: Boolean): Boolean {
        val now = now()
        if (isBusy() || Mouse.isRightDown || distance < params.bowMinUseDist) return false

        if (Inventory.count("arrow") == 0) return false
        // Un adversaire arrêté à cette distance se prend mieux avec la canne
        if (opponentWatch.isStill && distance in rodParams.rodMidInstant) return false
        if (isBowThreat && distance <= 10f) return false

        val isOpening = isBowWorthIt && openVolleyShots < openVolleySize && now in openFrom until openUntil &&
            distance >= params.openShotMinDist &&
            now - openShotAt >= RandomUtils.randomIntInRange(params.openSpacing)
        if (isOpening) {
            shoot(player, opponent, distance) { openVolleyShots++; openShotAt = now() }
            return true
        }
        val isReply = isBowThreat && distance >= REPLY_DISTANCE && now - reactiveShotAt >= params.reactiveCdMs &&
            WorldUtils.isPathClear(player, distance)
        if (isReply) {
            shoot(player, opponent, distance) { reactiveShotAt = now() }
            return true
        }
        val isFreeShot = isBowWorthIt && if (turnsAway || chase.isKeptAway) distance <= 30f else distance in freeShotDistance
        if (isFreeShot) shoot(player, opponent, distance) {}
        return isFreeShot
    }

    private fun shoot(player: EntityPlayer, opponent: EntityPlayer, distance: Float, onDone: () -> Unit) {
        onBowDrawn()
        // Un geste qui regardait ailleurs, comme contourner un mur, garderait le regard pendant tout le tir
        Aim.heldYaw = null
        Aim.heldPitch = null
        sideShot.start(player, opponent, distance) {
            bow.shoot {
                onArrowShot()
                onDone()
            }
        }
    }

    // --- Pas de côté

    private fun strafe(player: EntityPlayer, opponent: EntityPlayer, distance: Float, turnsAway: Boolean) {
        when {
            turnsAway -> Strafe.towards(Side.left(WorldUtils.leftOrRightToPoint(player, WorldUtils.CENTER)))
            // Sans canne, comme avec beaucoup de kits du Blitz, l'épée décide de tout : se décaler fait perdre
            distance < Strafe.MIN_DISTANCE && !Inventory.has("rod") -> Strafe.stop()
            else -> Strafe.around(opponent, distance)
        }
    }

    protected companion object {
        val FREE_SHOT_DISTANCE = 28f..33f

        /** Pour un adversaire qui arrive en courant, la flèche part juste avant le contact. */
        val EARLY_SHOT_DISTANCE = 14f..33f

        /** L'adversaire a eu son arc en main depuis moins longtemps : il se bat de loin, et la canne est tout ce qui l'atteint. */
        private const val ARCHER_MS = 3000L

        /** De plus près, sa flèche arrive avant que le bot ait fini de bander son arc : autant l'esquiver. */
        private const val REPLY_DISTANCE = 18f
    }
}
