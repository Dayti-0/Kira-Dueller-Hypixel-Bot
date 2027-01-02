package simulateur

import best.spaghetcodes.kira.bot.features.PotionSwirls
import net.minecraft.client.multiplayer.WorldClient
import net.minecraft.init.Blocks
import net.minecraft.item.Item
import net.minecraft.potion.Potion
import net.minecraft.util.BlockPos
import net.minecraft.util.MathHelper
import net.minecraft.util.Vec3
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

/** Façon de jouer d'un adversaire. Distances en blocs et durées en ticks, telles qu'il les voit sur son écran. */
data class Style(
    val name: String,
    val delayMs: Double = 55.0,

    /** Chance, à chaque décision à portée de canne, de la lancer plutôt que d'avancer. */
    val rodShare: Double = 0.3,

    /** Chance de relancer aussitôt, sans attendre de voir si l'hameçon a touché. */
    val chain: Double = 0.2,
    val castDistance: ClosedFloatingPointRange<Double> = 3.6..8.5,

    /** Chance de foncer à l'épée après un lancer de près, et de lancer la canne dès qu'un coup l'a repoussé. */
    val rush: Double = 0.5,
    val counter: Double = 0.3,

    /** Temps qu'il laisse à l'hameçon après son arrivée, avant de reprendre l'épée. */
    val patience: Double = 1.0,

    /** Écart type de sa visée, en degrés. */
    val aim: Double = 4.0,

    /** Ce qu'il prévoit de la course de Kira quand il lance : 1 pour viser juste là où Kira sera s'il ne tourne pas. */
    val lead: Double = 0.7,
    val cps: Double = 9.0,

    /** Ce qu'il fait de ses jambes à portée de canne : part du temps à avancer, puis à reculer. Le reste, il tourne sur place. */
    val advance: Double = 0.7,
    val retreat: Double = 0.1,

    /** Chance de relâcher « avancer » après un coup, pour repousser plus fort le suivant. */
    val tap: Double = 0.5,

    /** Il tire à l'arc au-delà de cette distance. */
    val bowFrom: Double = 99.0,
    val headAt: Double = 12.0,
    val appleAt: Double = 11.0,

    /** Chance de s'enfuir en courant avant de manger une pomme, au lieu de reculer devant Kira. */
    val flee: Double = 0.0,

    /** Il refuse le combat : il reste à huit blocs de Kira, et ne fait que lancer sa canne. */
    val refuses: Boolean = false,

    /** Il campe derrière une eau qu'il a versée, sans jamais en bouger. */
    val camps: Boolean = false,

    /** Sources d'eau versées au hasard autour de lui, en plus des deux qui le séparent de Kira. */
    val pools: Int = 0,

    /** Il passe le duel en haut d'une tour de cette hauteur, au milieu du terrain. */
    val tower: Int = 0,

    /** Blocs de chaque côté de lui, là-haut. */
    val towerReach: Int = 0,

    /** Chance, quand Kira arrive sur lui, de lui barrer la route avec des planches. Il reste ensuite derrière. */
    val planks: Double = 0.0,

    /** Secondes qu'il reste derrière ses planches quand Kira n'y vient pas. */
    val stay: Double = 6.0,

    /** Ce que valent ses coups par rapport à ceux de Kira : pour comparer deux façons de jouer, rien ne vaut un duel serré. */
    val strength: Double = 1.0,

    /** Et ce qu'il encaisse : 1,2 divise par 1,2 les dégâts que Kira lui fait. */
    val toughness: Double = 1.0,

    /** Il enchaîne les flèches à moitié bandées, même de près. */
    val spam: Boolean = false,

    /** Vrai pour rejouer de vrais adversaires, voir [GhostRival]. [ghost] en choisit un seul, ou -1 pour les prendre tous à tour de rôle. */
    val isGhost: Boolean = false,
    val ghost: Int = -1
) {
    /** Le même, avec d'autres valeurs : « aim=3,advance=0.8 ». */
    fun with(changes: String): Style = changes.split(",").filter { it.isNotBlank() }.fold(this) { style, change ->
        val (key, text) = change.split("=")
        val value = text.toDouble()
        when (key) {
            "delay" -> style.copy(delayMs = value)
            "rod" -> style.copy(rodShare = value)
            "chain" -> style.copy(chain = value)
            "rush" -> style.copy(rush = value)
            "counter" -> style.copy(counter = value)
            "near" -> style.copy(castDistance = value..style.castDistance.endInclusive)
            "far" -> style.copy(castDistance = style.castDistance.start..value)
            "aim" -> style.copy(aim = value)
            "lead" -> style.copy(lead = value)
            "patience" -> style.copy(patience = value)
            "cps" -> style.copy(cps = value)
            "advance" -> style.copy(advance = value)
            "retreat" -> style.copy(retreat = value)
            "tap" -> style.copy(tap = value)
            "pools" -> style.copy(pools = value.toInt())
            "tower" -> style.copy(tower = value.toInt())
            "reach" -> style.copy(towerReach = value.toInt())
            "planks" -> style.copy(planks = value)
            "stay" -> style.copy(stay = value)
            "bow" -> style.copy(bowFrom = value)
            "flee" -> style.copy(flee = value)
            "spam" -> style.copy(spam = value > 0)
            "strength" -> style.copy(strength = value)
            "toughness" -> style.copy(toughness = value)
            "ghost" -> style.copy(ghost = value.toInt())
            else -> error("Réglage inconnu : $key")
        }
    }
}

object Styles {
    /** Celui qui bat Kira dans les duels enregistrés : 45 à 60 lancers par minute, et il avance. */
    val rodder = Style("canne", rodShare = 1.0, chain = 0.85, castDistance = 3.0..9.5, aim = 2.0, lead = 0.9, cps = 11.0, advance = 0.55, retreat = 0.2, tap = 0.9)
    val standard = Style("normal", rodShare = 0.35, chain = 0.15, castDistance = 3.8..7.5, aim = 5.0, cps = 9.0, advance = 0.75, retreat = 0.05, bowFrom = 16.0)
    val kiter = Style("fuyard", rodShare = 0.8, chain = 0.4, castDistance = 3.4..9.0, aim = 5.0, cps = 9.0, advance = 0.1, retreat = 0.65, bowFrom = 12.0)
    val rusher = Style("fonceur", rodShare = 0.05, chain = 0.0, aim = 3.5, cps = 12.0, advance = 0.95, retreat = 0.0, tap = 0.8)
    val archer = Style("archer", rodShare = 0.3, chain = 0.2, castDistance = 3.8..7.0, aim = 4.5, cps = 8.0, advance = 0.3, retreat = 0.4, bowFrom = 9.0)

    val dodger = Style("esquiveur", rodShare = 1.0, chain = 1.0, rush = 0.0, counter = 0.0, castDistance = 0.0..9.5, aim = 1.5, lead = 1.0, refuses = true)

    /** Il lance sa canne sans arrêt de derrière son eau, comme dans un duel perdu du 2 janvier : neuf hameçons sur dix y touchaient. */
    val camper = Style("campeur", rodShare = 1.0, chain = 1.0, rush = 0.0, counter = 0.0, castDistance = 3.4..9.5, aim = 1.5, lead = 0.9, camps = true)

    /** Celui qui attend sur sa tour que la bordure fasse le travail. */
    val percher = Style("tour", rodShare = 0.5, aim = 4.0, tower = 9)

    /** Il tire du bord de sa tour, et n'en descend qu'une fois son carquois vide, comme dans un duel de Blitz perdu le 2 janvier. */
    val sniper = Style("guetteur", rodShare = 0.0, aim = 2.0, lead = 0.9, tower = 8, bowFrom = 0.0)

    /** Il pose ses planches devant Kira, l'attend au coin et le frappe quand il en sort. Lancer avec « -Dplanks=true ». */
    val builder = Style("planches", rodShare = 0.5, chain = 0.3, castDistance = 3.4..8.5, aim = 3.5, cps = 11.0, advance = 0.6, retreat = 0.2, tap = 0.8, bowFrom = 9.0, planks = 0.5)
    /** Les vrais adversaires des duels enregistrés. Rejoués, ils touchent un peu moins souvent qu'en vrai : chaque coup compte davantage. */
    val ghosts = Style("fantomes", cps = 14.0, tap = 0.85, isGhost = true, strength = if (Kit.isClassic) 1.2 else if (Kit.isOp) 1.1 else 1.5, toughness = if (Kit.isOp) 1.0 else 1.2)
    val spammer = Style("mitrailleur", rodShare = 0.15, chain = 0.1, castDistance = 3.8..7.0, aim = 4.0, cps = 9.0, advance = 0.3, retreat = 0.5, bowFrom = 3.8, spam = true)
    val all = listOf(ghosts, spammer, builder, rodder, standard, kiter, rusher, archer, dodger, camper, percher, sniper)
}

/** Un adversaire qui joue comme un humain : il vise un peu à côté, réagit en retard et voit Kira là où il était. */
class Rival(server: Server, self: ServerPlayer, world: WorldClient, private val style: Style) : Client(server, self, world) {

    private enum class Act { FREE, CAST, FLY, HEAD, FLEE, APPLE, BOW, WALL }

    private var act = Act.FREE
    private var step = 0
    private var ends = 0
    private var ticks = 0
    private var holdsUse = false

    private var nextDecision = 0
    private var fightsUntil = 0
    private var mealAfter = 0
    private var hasOpened = false

    private var errorYaw = 0.0
    private var errorPitch = 0.0
    private var lead = 0.7
    private var speedX = 0.0
    private var speedZ = 0.0

    private var drive = 1
    private var driveUntil = 0
    private var side = 1
    private var sideUntil = 0
    private var tapFrom = 0
    private var tapUntil = 0
    private var isHopping = true
    private var retreatTo = 0.0

    // Ses planches : cases à poser, milieu de son abri, et moment où il en sort
    private val cells = ArrayDeque<BlockPos>()
    private var home: Vec3? = null
    private var homeUntil = 0
    private var wallAfter = 0
    private var wasHidden = false
    private var eatsNext = false
    private val sees get() = seenSide != null

    /** Côté de Kira qui dépasse des planches : 0 pour son milieu, ou null s'il est caché. */
    private var seenSide: Double? = 0.0

    private fun findSide(): Double? {
        val across = atan2(him.posZ - me.posZ, him.posX - me.posX) + Math.PI / 2
        return SIDES.firstOrNull {
            world.rayTraceBlocks(Vec3(me.posX, me.posY + 1.62, me.posZ), Vec3(him.posX + cos(across) * it, him.posY + 1.3, him.posZ + sin(across) * it)) == null
        }
    }

    /** Encore en haut de sa tour. Une fois tombé, il se bat comme les autres. */
    private val isUp get() = style.tower > 0 && me.posY - him.posY > 2.4 && me.onGround

    private val life get() = me.health + me.absorptionAmount
    private fun count(slot: Int) = me.inventory.mainInventory[slot]?.stackSize ?: 0
    private fun hold(slot: Int) { me.inventory.currentItem = slot }
    private fun between(a: Int, b: Int) = a + Chance.nextInt(b - a + 1)

    override fun tick() {
        ticks++
        val distance = hypot(him.posX - me.posX, him.posZ - me.posZ)
        speedX += (him.posX - him.prevPosX - speedX) * 0.35
        speedZ += (him.posZ - him.prevPosZ - speedZ) * 0.35
        look(distance)
        act(distance)
        if (act == Act.FREE || act == Act.FLY && me.inventory.currentItem == Kit.SWORD) strikeIfAimed()
        val (forward, strafe) = steer(distance)
        if (distance > 9 && ticks % 30 == 0) isHopping = Chance.nextDouble() < 0.5
        val hops = act == Act.FLEE || !isUp && isHopping && distance > 9 && forward > 0 && act == Act.FREE
        // Accroupi au bord, il ne glisse pas dans le vide
        if (isUp && forward < 1 && isAtEdge()) { me.motionX = 0.0; me.motionZ = 0.0 }
        play(holdsUse, holdsSprint = true) { moveForward = forward.toFloat(); moveStrafe = strafe.toFloat(); jump = hops }
    }

    // --- Regard

    private fun flight(distance: Double) = -ln((1 - distance * 0.08 / 1.5).coerceAtLeast(0.05)) / 0.0834

    private fun look(distance: Double) {
        // Aveuglé, ou face à un joueur invisible, il ne vise plus qu'à peu près
        val aim = style.aim * if (me.isPotionActive(Potion.blindness)) BLIND_AIM else if (PotionSwirls.INVISIBILITY in PotionSwirls.of(him)) UNSEEN_AIM else 1.0
        errorYaw = errorYaw * SWAY + Chance.nextGaussian() * aim * sqrt(1 - SWAY * SWAY)
        errorPitch = errorPitch * SWAY + Chance.nextGaussian() * aim * 0.6 * sqrt(1 - SWAY * SWAY)
        if (home != null && ticks > homeUntil) home = null
        val isThrowing = act == Act.CAST
        val isShooting = act == Act.BOW
        val ahead = when {
            isThrowing -> (flight(distance) + style.delayMs * 2 / 50 + 2) * lead
            isShooting -> (distance / (if (style.spam) 2.0 else 2.8) + style.delayMs * 2 / 50 + 2) * lead
            else -> 1.0
        }
        if (style.planks > 0) seenSide = findSide()
        val across = atan2(him.posZ - me.posZ, him.posX - me.posX) + Math.PI / 2
        val x = him.posX + speedX * ahead - me.posX + cos(across) * (seenSide ?: 0.0)
        val z = him.posZ + speedZ * ahead - me.posZ + sin(across) * (seenSide ?: 0.0)
        val drop = if (isThrowing) 0.018 * flight(distance).let { it * it } else if (isShooting) (if (style.spam) 0.0068 else 0.0035) * distance * distance else 0.0
        val y = him.posY + 1.1 + drop - (me.posY + 1.62)
        // De près, la même erreur de main vise encore le corps : il est plus large à l'écran
        val yaw = Math.toDegrees(atan2(z, x)) - 90 + errorYaw
        val pitch = -Math.toDegrees(atan2(y, hypot(x, z))) + errorPitch
        val turn = MathHelper.wrapAngleTo180_double((if (act == Act.FLEE) awayYaw() else yaw) - me.rotationYaw)
        me.rotationYaw += (turn * FOLLOW).coerceIn(-MAX_TURN, MAX_TURN).toFloat()
        me.rotationPitch += ((pitch - me.rotationPitch) * FOLLOW).coerceIn(-MAX_TURN, MAX_TURN).toFloat()
    }

    /** Le dos tourné à Kira, ou de côté quand le bord du terrain est juste derrière. */
    private fun awayYaw(): Double {
        val yaw = Math.toDegrees(atan2(me.posZ - him.posZ, me.posX - him.posX))
        val turned = listOf(0.0, 50.0, -50.0, 100.0, -100.0).firstOrNull {
            val way = Math.toRadians(yaw + it)
            abs(me.posX + cos(way) * 8) + abs(me.posZ + sin(way) * 8) <= EDGE
        } ?: 0.0
        return yaw + turned - 90
    }

    // --- Gestes

    private fun start(next: Act) { act = next; step = 0 }

    private fun act(distance: Double) {
        holdsUse = false
        step++
        when (act) {
            Act.FREE -> decide(distance)
            Act.CAST -> if (step == 1) hold(Kit.ROD) else {
                rightClick()
                start(Act.FLY)
                ends = (ceil(flight((distance - 0.5).coerceAtLeast(1.0))) + Chance.nextDouble() * style.patience * 2).toInt().coerceIn(2, 11)
            }
            Act.FLY -> if (step == ends) {
                hold(Kit.SWORD)
                act = Act.FREE
                // De près, l'hameçon ouvre la porte au coup d'épée ; de plus loin, mieux vaut relancer
                val chains = Chance.nextDouble() < if (distance < RUSH_RANGE) style.chain * (1 - style.rush) else style.chain
                fightsUntil = ticks + if (chains) 0 else between(12, 24)
                nextDecision = ticks + between(1, 3)
            }
            Act.HEAD -> when (step) {
                1 -> hold(Kit.HEADS)
                2 -> rightClick()
                in 4..9 -> { hold(Kit.SWORD); act = Act.FREE; mealAfter = ticks + between(70, 110) }
            }
            // Ses planches derrière lui, il se retourne et mange
            Act.FLEE -> if (distance >= SAFE_RANGE || step > 60) {
                if (style.planks > 0 && count(Kit.PLANKS) > 4) { planWall(); start(Act.WALL); eatsNext = true } else start(Act.APPLE)
            }
            Act.APPLE -> {
                hold(Kit.APPLES)
                if (step == 1) ends = count(Kit.APPLES)
                holdsUse = step > 1
                if (count(Kit.APPLES) < ends || step > 60) { holdsUse = false; hold(Kit.SWORD); act = Act.FREE; mealAfter = ticks + between(70, 110) }
            }
            Act.WALL -> {
                hold(Kit.PLANKS)
                if (step % PLANK_TICKS == 0) cells.removeFirstOrNull()?.let(::lay)
                if (cells.isEmpty() || distance < AMBUSH_RANGE) { hold(Kit.SWORD); act = Act.FREE; if (eatsNext) start(Act.APPLE); eatsNext = false }
            }
            Act.BOW -> {
                hold(Kit.BOW)
                if (step == 1) drawEnd = if (style.spam) between(10, 19) else 23
                holdsUse = step in 2..drawEnd
                if (step >= drawEnd + 2 || distance < (if (isUp) 0.0 else if (style.spam) 2.8 else 6.0)) { hold(Kit.SWORD); act = Act.FREE; nextDecision = ticks + if (style.spam) between(1, 8) else between(5, 20) }
            }
        }
    }

    private var drawEnd = 23

    private fun decide(distance: Double) {
        if (isUp && style.bowFrom == 0.0) {
            if (ticks < nextDecision || count(Kit.ARROWS) == 0) return
            lead = 0.9 + Chance.nextGaussian() * 0.2
            return start(Act.BOW)
        }
        if (!hasOpened && distance > 20 && count(Kit.APPLES) > 0) { hasOpened = true; return start(Act.APPLE) }
        if (ticks >= mealAfter) {
            if (life <= style.headAt && count(Kit.HEADS) > 0) return start(Act.HEAD)
            val isCalm = distance > 5.5 || him.hurtTime > 5 || home != null && !sees
            if (count(Kit.APPLES) > 0 && (life <= style.appleAt && isCalm || life <= 5)) return start(if (Chance.nextDouble() < style.flee) Act.FLEE else Act.APPLE)
        }
        if (style.planks > 0 && ticks >= wallAfter && distance in WALL_RANGE && sees && count(Kit.PLANKS) > 4 && isComing(distance)) {
            wallAfter = ticks + between(15, 45)
            if (Chance.nextDouble() < style.planks) { planWall(); return start(Act.WALL) }
        }
        // Derrière ses planches, il garde l'épée en main, et lance sa canne dès que Kira en sort
        if (home != null) {
            if (!sees) { wasHidden = true; return }
            if (wasHidden && distance < HOME_RANGE) {
                wasHidden = false
                if (distance > 3.6 && Chance.nextDouble() < AMBUSH_ROD) { lead = 0.3; return start(Act.CAST) }
                fightsUntil = ticks + between(12, 20)
            }
        }
        // Touché, il casse l'enchaînement d'un coup de canne avant que Kira ne revienne
        val hasRod = count(Kit.ROD) > 0
        if (hasRod && me.hurtTime == COUNTER_TIME && distance > COUNTER_RANGE && Chance.nextDouble() < style.counter) { lead = 0.5; return start(Act.CAST) }
        if (distance < SWORD_RANGE && !style.refuses) { fightsUntil = maxOf(fightsUntil, ticks + 8); return }
        if (ticks < nextDecision || ticks < fightsUntil && distance < 4.5) return
        nextDecision = ticks + between(2, 6)
        if (hasRod && distance in style.castDistance && Chance.nextDouble() < style.rodShare) {
            lead = style.lead + Chance.nextGaussian() * 0.25
            return start(Act.CAST)
        }
        if (distance > style.bowFrom && count(Kit.ARROWS) > 0 && Chance.nextDouble() < (if (style.spam) 0.85 else 0.3)) { lead = 0.9 + Chance.nextGaussian() * 0.2; start(Act.BOW) }
    }

    private fun isComing(distance: Double) = (speedX * (me.posX - him.posX) + speedZ * (me.posZ - him.posZ)) / distance > 0.1

    /** Une ou deux colonnes de deux planches, à un bloc et demi devant lui. */
    private fun planWall() {
        val toward = atan2(him.posZ - me.posZ, him.posX - me.posX)
        cells.clear()
        fun column(x: Double, z: Double) { for (y in 0..1) cells += BlockPos(Math.floor(x).toInt(), FLOOR + y, Math.floor(z).toInt()) }
        val x = me.posX + cos(toward) * WALL_AHEAD
        val z = me.posZ + sin(toward) * WALL_AHEAD
        column(x, z)
        if (Chance.nextDouble() < 0.6) { val to = if (Chance.nextDouble() < 0.5) 1 else -1; column(x - sin(toward) * to, z + cos(toward) * to) }
        home = Vec3(me.posX, me.posY, me.posZ)
        homeUntil = ticks + (style.stay * 20).toInt()
    }

    private fun lay(cell: BlockPos) {
        if (world.getBlockState(cell).block !== Blocks.air) return
        me.swingItem()
        lays(Item.getItemFromBlock(Blocks.planks), cell)
    }

    private fun strikeIfAimed() {
        if (me.inventory.currentItem != Kit.SWORD || Chance.nextDouble() > style.cps / 20) return
        me.swingItem()
        val seen = lookedAt(me, him, 1f, donkey)?.entityHit ?: return
        if (seen === donkey) return strike(isHim = false)
        if (seen !== him) return
        val wasFresh = him.hurtResistantTime <= 10
        strike()
        // Pas dans le même tick : le serveur lui enlèverait l'élan de ce coup, comme à Kira
        if (wasFresh && Chance.nextDouble() < style.tap) { tapFrom = ticks + between(2, 4); tapUntil = tapFrom + between(1, 3) }
    }

    // --- Jambes

    private fun steer(distance: Double): Pair<Double, Double> {
        if (isUp) return (if (style.bowFrom > 0) 0.0 else if (count(Kit.ARROWS) == 0) 1.0 else if (isAtEdge()) 0.0 else 0.3) to 0.0
        if (style.camps) return 0.0 to 0.0
        if (style.refuses) return keepAway(distance)
        if (ticks >= sideUntil) { side = between(-1, 1); sideUntil = ticks + between(6, 18) }
        if (act == Act.FLEE) return 1.0 to 0.0
        home?.let { return holdHome(it, distance) }
        if (style.planks > 0 && !sees && act != Act.APPLE && act != Act.WALL) return aroundWall(distance)
        // Au bord du vide, il revient vers le milieu, sauf si Kira est de l'autre côté
        if (Kit.isPlatform && hypot(me.posX, me.posZ) > NEAR_VOID) return (if (me.posX * (him.posX - me.posX) + me.posZ * (him.posZ - me.posZ) < 0) 1.0 else -1.0) to 0.0
        if (act == Act.APPLE) return -1.0 to side.toDouble()
        if (ticks in tapFrom until tapUntil) return 0.0 to side.toDouble()
        if (distance > 9.5 || distance < 3.6 || ticks < fightsUntil) return 1.0 to side.toDouble()
        if (ticks >= driveUntil) {
            val luck = Chance.nextDouble()
            drive = if (luck < style.advance) 1 else if (luck < style.advance + style.retreat) -1 else 0
            driveUntil = ticks + between(8, 20)
        }
        if (drive < 0 && abs(me.posX) + abs(me.posZ) > EDGE) drive = 1
        return drive.toDouble() to (if (drive == 0 && side == 0) 1 else side).toDouble()
    }

    /** Plus près du bord, du côté de Kira, il tomberait. De là, il tire jusqu'au pied de sa tour. */
    private fun isAtEdge(): Boolean = maxOf(abs(me.posX - 0.5), abs(me.posZ - 0.5)) > style.towerReach + EDGE_OF_TOWER

    /** Derrière ses planches, il attend Kira, lui saute dessus à portée d'épée, et revient. */
    private fun holdHome(home: Vec3, distance: Double): Pair<Double, Double> {
        if (act != Act.WALL && act != Act.APPLE && sees && distance < AMBUSH_RANGE) {
            this.home = null
            fightsUntil = maxOf(fightsUntil, ticks + 15)
            return 1.0 to side.toDouble()
        }
        if (distance < HOME_RANGE) homeUntil = maxOf(homeUntil, ticks + (style.stay * 20).toInt())
        // De l'autre côté de ses planches, par rapport à Kira
        val away = atan2(home.zCoord - him.posZ, home.xCoord - him.posX)
        val dx = home.xCoord + cos(away) * 0.8 - me.posX
        val dz = home.zCoord + sin(away) * 0.8 - me.posZ
        if (hypot(dx, dz) < 0.5) return 0.0 to side.toDouble()
        val turn = atan2(dz, dx) - Math.toRadians(me.rotationYaw + 90.0)
        return Math.round(cos(turn)).toDouble() to -Math.round(sin(turn)).toDouble()
    }

    /** Des planches lui cachent Kira : il les contourne du côté le plus court. */
    private fun aroundWall(distance: Double): Pair<Double, Double> {
        val from = atan2(me.posZ - him.posZ, me.posX - him.posX)
        val turn = (1..12).flatMap { listOf(it, -it) }.firstOrNull {
            val angle = from + it * Math.PI / 12
            world.rayTraceBlocks(Vec3(him.posX + cos(angle) * distance, me.posY + 1.3, him.posZ + sin(angle) * distance), Vec3(him.posX, him.posY + 1.3, him.posZ)) == null
        } ?: 1
        // Face à Kira, aller à gauche augmente l'angle
        return 1.0 to (if (turn > 0) 1.0 else -1.0)
    }

    /** Recule vers là où il reste de la place, sans tourner le dos à Kira. */
    private fun keepAway(distance: Double): Pair<Double, Double> {
        if (distance >= KEPT_FROM) return (if (distance > KEPT_TO) 1.0 else 0.0) to 0.0
        val away = atan2(me.posZ - him.posZ, me.posX - him.posX)
        retreatTo = (0 until 16).map { away + it * Math.PI / 8 }.maxByOrNull {
            val space = roomTowards(it)
            if (space < 2) -99.0 else 6 * cos(it - away) + minOf(space, 8.0) + 2 * cos(it - retreatTo)
        } ?: away
        val turn = retreatTo - Math.toRadians(me.rotationYaw + 90.0)
        return Math.round(cos(turn)).toDouble() to -Math.round(sin(turn)).toDouble()
    }

    /** Blocs libres dans cette direction, jusqu'au mur. */
    private fun roomTowards(heading: Double): Double =
        (1..8).firstOrNull { abs(me.posX + cos(heading) * it) >= WALL || abs(me.posZ + sin(heading) * it) >= WALL }?.toDouble() ?: 9.0

    private companion object {
        /** Distances entre lesquelles reste celui qui refuse le combat. */
        const val KEPT_FROM = 7.5
        const val KEPT_TO = 9.5
        val WALL = HALF - 1

        /** Distances où il pose ses planches, place de la première devant lui, et ticks entre deux planches. */
        val WALL_RANGE = 6.5..11.0
        const val WALL_AHEAD = 1.5
        const val PLANK_TICKS = 3

        /** Distance où il sort frapper Kira, et où il l'attend encore ; part des sorties de Kira qu'il reçoit à la canne. */
        const val AMBUSH_RANGE = 5.5
        const val HOME_RANGE = 7.0
        const val AMBUSH_ROD = 0.3

        /** Milieu et bords du corps de Kira. */
        val SIDES = listOf(0.0, 0.3, -0.3)

        /** Du milieu de sa tour jusqu'à la place d'où il voit le pied. */
        const val EDGE_OF_TOWER = 0.5

        const val SWAY = 0.85
        const val FOLLOW = 0.55
        const val MAX_TURN = 35.0
        const val BLIND_AIM = 2.0
        const val UNSEEN_AIM = 1.3
        const val SWORD_RANGE = 3.4
        const val RUSH_RANGE = 4.8
        const val COUNTER_RANGE = 2.6

        /** Assez loin pour manger tranquille quand il s'enfuit. */
        const val SAFE_RANGE = 10.0

        /** Le terrain est un losange : au-delà, il tourne le dos au bord. */
        val EDGE = HALF * 1.3

        /** Sur la plateforme, place où il pense d'abord à ne pas tomber. */
        const val NEAR_VOID = 5.5

        /** Le temps de réagir au coup reçu. */
        const val COUNTER_TIME = 6
    }
}
