package best.spaghetcodes.kira.bot.bots

import best.spaghetcodes.kira.bot.BlitzKit
import best.spaghetcodes.kira.bot.BlitzPlan
import best.spaghetcodes.kira.bot.Bot
import best.spaghetcodes.kira.bot.Match
import best.spaghetcodes.kira.bot.Script
import best.spaghetcodes.kira.bot.ScriptScope
import best.spaghetcodes.kira.bot.features.Beasts
import best.spaghetcodes.kira.bot.features.Breach
import best.spaghetcodes.kira.bot.features.Cover
import best.spaghetcodes.kira.bot.features.Detour
import best.spaghetcodes.kira.bot.features.EFFECT_DELAY_MS
import best.spaghetcodes.kira.bot.features.Evasion
import best.spaghetcodes.kira.bot.features.FlaskThrow
import best.spaghetcodes.kira.bot.features.FlaskWatch
import best.spaghetcodes.kira.bot.features.HotbarSetup
import best.spaghetcodes.kira.bot.features.KitPicker
import best.spaghetcodes.kira.bot.features.Perch
import best.spaghetcodes.kira.bot.features.PotionSwirls
import best.spaghetcodes.kira.bot.features.Potions
import best.spaghetcodes.kira.bot.features.SplashHealing
import best.spaghetcodes.kira.bot.features.Standoff
import best.spaghetcodes.kira.bot.features.consume
import best.spaghetcodes.kira.bot.features.lookDown
import best.spaghetcodes.kira.bot.pause
import best.spaghetcodes.kira.bot.player.Aim
import best.spaghetcodes.kira.bot.player.Inventory
import best.spaghetcodes.kira.bot.player.Mouse
import best.spaghetcodes.kira.bot.player.Movement
import best.spaghetcodes.kira.bot.player.Projectile
import best.spaghetcodes.kira.bot.tuning.ParamValues
import best.spaghetcodes.kira.bot.waitUntil
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.utils.Clock
import best.spaghetcodes.kira.utils.Extensions.getVelocity
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemAppleGold
import net.minecraft.item.ItemFishingRod
import net.minecraft.item.ItemFood
import net.minecraft.item.ItemMonsterPlacer
import net.minecraft.item.ItemPotion
import net.minecraft.item.ItemStack
import net.minecraft.item.ItemSword
import net.minecraft.potion.Potion
import net.minecraft.potion.PotionEffect
import kotlin.math.abs
import kotlin.math.atan2

/**
 * Blitz : le contenu de la barre dépend du kit choisi.
 *
 * Se bat comme en Classic, avec la meilleure arme du kit. Chaque objet est reconnu à ce qu'il fait, jamais à son nom : une
 * potion à ses effets, un œuf à son monstre. Le [plan] du kit dit quand s'en servir.
 */
class Blitz(match: Match, values: ParamValues) : RodBowFighter(match, values) {

    private val params = BlitzParams(values)
    private val plan: BlitzPlan
        get() = BlitzPlan.of(match.kit)
    private val healing = SplashHealing(*HEALING, isHasty = true) { !isMilk(it) }

    /** Le même soin, avec le geste de l'OP : courir, jeter devant soi, sauter dedans. */
    private val leapHealing = SplashHealing(*HEALING, isLeaping = true) { !isMilk(it) }
    private val boosting = SplashHealing(*BOOSTS, isLeaping = true, accepts = ::isUsefulBoost)

    // Tout le monde reçoit des planches : certains s'enferment derrière pour reprendre de la vie
    private val detour = Detour()
    private val breach = Breach()
    private val cover = Cover(opponentWatch)
    private val perch = Perch()
    private val standoff = Standoff(bow, rod, opponentWatch)
    private val beasts = Beasts()
    private val evasion = Evasion()
    private val flaskWatch = FlaskWatch()
    private val setup = HotbarSetup(NEEDED)

    /** Boire, manger, jeter ou poser : une seule chose à la fois, et sans frapper pendant ce temps. */
    private val action = Script()
    private var retryAt = 0L
    private var boostAgainAt = 0L
    private var flaskLandsAt = 0L
    private var poisonedAt = 0L
    private var eggFailures = 0
    private var milkAt = 0L
    private var comingAt = Clock.now()
    private var trapAt = -TNT_MS
    private var burnAt = 0L
    private var tntDuds = 0
    private var arrowAt = 0L

    // Les potions de force de l'adversaire
    private var furies = 0
    private var wasFurious = false
    private var waryFury = -1
    private var warySince = 0L

    override fun onStart() {
        super.onStart()
        startFight()
        Movement.startSprinting()
    }

    override fun onEnd(won: Boolean?) = setup.close()

    override fun onSearch(player: EntityPlayer) = updateJump(player, Float.MAX_VALUE)

    private val isUsingItems: Boolean
        get() = action.isRunning || setup.isActive || healing.isActive || leapHealing.isActive || boosting.isActive || cover.isBuilding

    override fun gestures() = super.gestures() + ongoing(
        "soin" to (healing.isActive || leapHealing.isActive), "renfort" to boosting.isActive, "objet" to action.isRunning,
        "détour" to detour.isRunning, "saut-de-lave" to detour.isLeaping, "casse-un-bloc" to breach.isActive, "fuite" to evasion.isRunning,
        "attend-qu'il-descende" to (perch.isOccupied && !standoff.isBesieging && !standoff.isFleeing), "assiège-sa-tour" to standoff.isBesieging,
        "s'éloigne-de-sa-tour" to standoff.isFleeing, "pose-un-mur" to cover.isBuilding, "derrière-son-mur" to cover.isHiding, "range-la-barre" to setup.isActive
    )

    override val areHandsFree: Boolean
        get() = super.areHandsFree && !isUsingItems && !breach.isActive

    /** Vrai si l'adversaire ne vient pas vers le bot, depuis un moment : il a le temps pour un geste, et besoin d'aller vite. */
    private val isIdle: Boolean
        get() = now() - comingAt >= IDLE_MS

    override fun onTick(player: EntityPlayer, opponent: EntityPlayer, distance: Float) {
        if (closingOf(player, opponent, distance) > COMING || distance < CONTACT) comingAt = now()
        flaskWatch.tick(player, opponent)
        watchPerch(player, opponent)
        if (isUsingItems) return
        if (!isBusy() && !parry.isActive && usesMilk(player, opponent, distance)) return
        if (evade(player, opponent, distance)) return
        if (!isBusy() && !parry.isActive) {
            if (useItems(player, opponent, distance)) return
            if (!perch.isOccupied && !detour.isRunning && breach.tick(player, opponent)) return
        }
        super.onTick(player, opponent, distance)
        // Foncer maintenant ferait se battre loin de sa TNT : l'adversaire vient à lui
        if (!perch.isOccupied && plan.trapDistance != null && now() - trapAt < TNT_MS && distance > CONTACT && !isBusy()) Movement.stopForward()
    }

    // --- L'adversaire est monté sur ses blocs

    private fun watchPerch(player: EntityPlayer, opponent: EntityPlayer) {
        val wasPerched = perch.isOccupied
        perch.update(player, opponent)
        if (!perch.isOccupied) {
            standoff.stop()
            cover.stop()
        } else if (!wasPerched) {
            standDown()
            breach.stop()
            detour.stop()
        }
    }

    /** L'épée ne l'atteint pas : le bot reste loin de ses flèches, lui rend les siennes s'il en a, et attend qu'il redescende. */
    override fun waitsForOpponent(player: EntityPlayer, opponent: EntityPlayer, distance: Float): Boolean {
        if (!perch.isOccupied) return false
        standoff.tick(player, opponent, distance)
        return true
    }

    // --- Mieux vaut s'éloigner

    /** Vrai si le bot court se mettre à l'abri : d'un adversaire dopé, le temps que sa potion passe, ou de ses monstres. */
    private fun evade(player: EntityPlayer, opponent: EntityPlayer, distance: Float): Boolean {
        val swirls = PotionSwirls.of(opponent)
        val isFurious = PotionSwirls.STRENGTH in swirls && !player.isPotionActive(Potion.damageBoost)
        // Le poison travaille tout seul : se battre pendant ce temps ne ferait que donner des coups à prendre. Le wither, lui,
        // passe trop vite, et le kit qui l'a frappe fort
        val isSuffering = PotionSwirls.POISON in swirls && now() - poisonedAt <= POISON_MS && (evasion.isRunning || distance >= CONTACT) ||
            now() < flaskLandsAt
        if (isFurious && !wasFurious) furies++
        wasFurious = isFurious
        if (now() >= flaskLandsAt) flaskLandsAt = 0L
        val wantsToRun = evasion.isWanted(player, distance, isFurious || isSuffering, isWary(player, opponent, distance), beasts.hostile(player, isBlastProof = plan.trapDistance != null))
        if (!wantsToRun) {
            evasion.stop()
            return false
        }
        if (!evasion.isRunning) {
            detour.stop()
            breach.stop()
            standDown()
            standoff.stop()
            cover.stop()
            if (bow.isDrawing) bow.cancel()
        }
        evasion.run(player, opponent)
        return true
    }

    /**
     * Vrai face à un Démoniste qui a encore de quoi se doper : s'approcher lui offrirait deux coups terribles. Le bot
     * l'attend donc à distance, mais pas indéfiniment.
     */
    private fun isWary(player: EntityPlayer, opponent: EntityPlayer, distance: Float): Boolean {
        if (furies >= WARLOCK_POTIONS || distance > WARY_DISTANCE || !BlitzKit.WARLOCK.isWornBy(KitPicker.armorOf(opponent))) return false
        if (player.isPotionActive(Potion.damageBoost)) return false
        val now = now()
        if (waryFury != furies || wasFurious) {
            waryFury = furies
            warySince = now
        }
        return now - warySince < WARY_MS
    }

    // --- Le lait

    /** Le Laitier a des potions de lait : elles portent un effet de soin, mais ne font qu'enlever ceux des autres. */
    private fun isMilk(stack: ItemStack): Boolean = match.kit == BlitzKit.MILKMAN && stack.item is ItemPotion || MILK.containsMatchIn(BlitzKit.simplify(stack.displayName))

    private fun milkSlot(): Int = Inventory.find { it.item is ItemPotion && ItemPotion.isSplash(it.itemDamage) && isMilk(it) }

    /** Vrai si le bot se lave d'un effet qui le gêne, ou enlève à l'adversaire celui qui l'aide. */
    private fun usesMilk(player: EntityPlayer, opponent: EntityPlayer, distance: Float): Boolean {
        if (now() < milkAt || !flaskWatch.isReady) return false
        if (milkSlot() < 0) {
            // Le seau se boit en 1,6 s : seulement loin, et pour un effet qui dure encore assez
            if (distance < DRINK_DISTANCE || !Inventory.has("milk") || player.activePotionEffects.none { it.potionID in SICKNESS && it.duration > LONG_SICK_TICKS }) return false
            begin { drink { Inventory.find { it.item === Items.milk_bucket } } }
            return true
        }
        val isSick = player.activePotionEffects.any { it.potionID in (if (distance > CONTACT) SICKNESS else URGENT) && it.duration > SICK_TICKS }
        val isStrong = !perch.isOccupied && PotionSwirls.of(opponent).any { it in STRENGTHS }
        if (isSick || isStrong && distance <= MILK_REACH) begin { splashDown(::milkSlot) }
        else if (isStrong && canShoot(player, opponent) && flaskThrow(player, opponent, distance).let { it.onHim >= MILK_SHARE }) begin { throwAtHim(::milkSlot) }
        else return false
        return true
    }

    /** Jette la potion à ses pieds, sans tourner le dos : tous ceux qui sont à moins de quatre blocs la reçoivent. */
    private fun splashDown(slot: () -> Int) = action.run {
        milkAt = now() + MILK_PAUSE_MS
        Mouse.stopClicking()
        Mouse.releaseRight()
        Aim.heldPitch = DOWN_PITCH
        Inventory.selectSlot(slot())
        waitUntil(MAX_AIM_MS) { (mc.thePlayer?.prevRotationPitch ?: 0f) >= LOW_PITCH }
        val before = flasks()
        Inventory.selectSlot(slot())
        Mouse.rightClick(EGG_CLICK_MS)
        waitUntil(EGG_CLICK_MS) { flasks() < before }
        Mouse.releaseRight()
        Aim.heldPitch = null
        Inventory.select("sword")
    }

    /** La résistance au feu du Dragon rouge ne sert qu'une fois en flammes : elle les rend inoffensives. */
    private fun fireproofSlot(): Int =
        if (mc.thePlayer?.isPotionActive(Potion.fireResistance) == true) -1 else Potions.find(Potion.fireResistance, splash = true)

    // --- Objets du kit

    /** Vrai si un geste commence. */
    private fun useItems(player: EntityPlayer, opponent: EntityPlayer, distance: Float): Boolean {
        val health = player.health + player.absorptionAmount
        val isHurt = health <= params.healHealth && !player.isPotionActive(Potion.regeneration)
        // Ces potions se jettent en une seconde : autant s'en servir dès qu'elles ne débordent plus, avant d'être en danger
        val isScratched = health <= player.maxHealth - healingPower() && !player.isPotionActive(Potion.regeneration)
        val isCalm = distance >= DRINK_DISTANCE
        // Là-haut, ni les potions ni ce qui se pose au sol ne l'atteignent : les garder pour quand il redescendra
        val isPerched = perch.isOccupied
        when {
            isScratched && healing.has() && !healing.isHealing && !leapHealing.isHealing && canThrow(distance) -> begin { heal(player, opponent) }
            player.isBurning && fireproofSlot() >= 0 -> begin { splashDown(::fireproofSlot) }
            isCalm && now() >= retryAt && (isScratched && healSlot(Potion.heal) >= 0 || isHurt && healSlot(Potion.regeneration) >= 0) -> begin { sip() }
            isHurt && now() >= retryAt && Inventory.has("appleGold") && isMealTime(opponent, distance) -> begin { eat(opponent, distance) }
            !isPerched && wantsBoost(distance) && now() >= boostAgainAt && boosting.has() && !boosting.isHealing && boosting.isSafe(player, opponent) -> begin {
                boostAgainAt = now() + RETRY_MS
                boosting.start(player, opponent, 1)
            }
            !isPerched && distance >= DRINK_BOOST_DISTANCE && now() >= retryAt && boostToDrink() >= 0 -> begin { drink(::boostToDrink) }
            !isPerched && flaskWatch.isReady && harmfulSlot() >= 0 && isFreshEffect(opponent) && (!plan.harmsIdleOnly || isIdle) && isGoodThrow(player, opponent, distance) -> begin { throwAtHim(::harmfulSlot) }
            !isPerched && burns(player, opponent, distance) -> begin { burnAt = now() + FIRE_MS; place(::fireSlot) { groundPitch(distanceToOpponent() - AHEAD) } }
            !isPerched && explodes(distance) -> begin { layTnt() }
            distance >= SETUP_DISTANCE && setup.isIncomplete() -> begin { setup.start { distanceToOpponent() < SETUP_CLOSE_DISTANCE } }
            !isPerched && distance in eggDistance && eggFailures < MAX_EGG_FAILURES && eggSlot() >= 0 -> begin { hatch() }
            now() >= retryAt && isSteakTime(player, distance) -> begin { eatSteak() }
            distance in BALL_DISTANCE && ballSlot() >= 0 && canShoot(player, opponent) -> begin { throwBalls() }
            else -> return false
        }
        return true
    }

    private inline fun begin(gesture: () -> Unit) {
        detour.stop()
        // Avant le geste : il reprend l'épée
        breach.stop()
        standDown()
        gesture()
    }

    /** Hors de portée seulement : au contact, se tourner pour jeter une potion coûte plus de vie qu'elle n'en rend. */
    private fun canThrow(distance: Float): Boolean = distance >= SAFE_DISTANCE

    /** Le geste de l'OP si l'adversaire est assez loin pour ne pas frapper pendant ce temps, sinon le plus rapide : le soin presse. */
    private fun heal(player: EntityPlayer, opponent: EntityPlayer) = (if (leapHealing.isSafe(player, opponent)) leapHealing else healing).start(player, opponent, 1)

    /** Vrai pour une potion qui renforce, et dont le bot n'a encore aucun des effets : sinon elle repartirait seulement du début. */
    private fun isUsefulBoost(stack: ItemStack): Boolean {
        val player = mc.thePlayer ?: return false
        val boosts = BOOSTS.filter { boost -> effectsOf(stack).any { it.potionID == boost.id } }
        return boosts.isNotEmpty() && boosts.none(player::isPotionActive) && (!isFast(stack) || isIdle)
    }

    /** Vitesse II et plus : en plein échange elle fait perdre ses distances au bot. Elle sert à rattraper qui ne vient pas. */
    private fun isFast(stack: ItemStack): Boolean = effectsOf(stack).any { it.potionID == Potion.moveSpeed.id && it.amplifier > 0 }

    private fun effectsOf(stack: ItemStack?): List<PotionEffect> = (stack?.item as? ItemPotion)?.getEffects(stack).orEmpty()

    /** Près de l'adversaire, il faudrait lui tourner le dos pour jeter la potion ; trop loin, elle serait finie avant le contact. */
    private fun wantsBoost(distance: Float): Boolean =
        distance in plan.boostDistance && !(plan.isArcherFirst && Inventory.count("arrow") > 0)

    private fun boostToDrink(): Int =
        Inventory.find { it.item is ItemPotion && !ItemPotion.isSplash(it.itemDamage) && isUsefulBoost(it) }

    /** Ce que rend en tout la prochaine potion de soin du kit : huit points pour un soin II, quatre pour un soin I. */
    private fun healingPower(): Float {
        val stack = mc.thePlayer?.inventory?.getStackInSlot(Inventory.find { !isMilk(it) && effectsOf(it).any { e -> e.potionID == Potion.heal.id } }.takeIf { it >= 0 } ?: return FLASK_HEALTH)
        return FLASK_HEALTH * (1 shl (effectsOf(stack).firstOrNull { it.potionID == Potion.heal.id }?.amplifier ?: 0))
    }

    private fun drink(slot: () -> Int) = action.run {
        val isDrunk = consume { Inventory.selectSlot(slot()) }
        retryAt = now() + if (isDrunk) EFFECT_DELAY_MS else RETRY_MS
    }

    private fun healSlot(effect: Potion): Int = Potions.find(effect, splash = false)

    /** Boit un soin en reculant : avancer pendant ces 1,6 s amènerait l'adversaire au contact avant la fin. */
    private fun sip() = action.run {
        Movement.stopForward()
        Movement.startBackward()
        val isDrunk = consume { Inventory.selectSlot(healSlot(Potion.heal).takeIf { it >= 0 } ?: healSlot(Potion.regeneration)) }
        retryAt = now() + if (isDrunk) EFFECT_DELAY_MS else RETRY_MS
        Movement.stopBackward()
        Movement.startForward()
    }

    /** Une pomme prend 1,6 s : il faut que l'adversaire soit loin, repoussé, ou qu'on puisse l'arrêter à la canne. */
    private fun isMealTime(opponent: EntityPlayer, distance: Float): Boolean =
        distance >= MEAL_DISTANCE || opponent.hurtTime >= JUST_HIT || isRodReady && distance in ROD_DISTANCE

    private fun eat(opponent: EntityPlayer, distance: Float) = action.run {
        if (isRodReady && distance in ROD_DISTANCE) {
            castRod(opponent, distance)
            waitUntil(ROD_TIMEOUT_MS) { !isBusy() }
        }
        Movement.stopForward()
        Movement.startBackward()
        val isEaten = consume { Inventory.select("appleGold") }
        retryAt = now() + if (isEaten) EFFECT_DELAY_MS else RETRY_MS
        Movement.stopBackward()
        Movement.startForward()
    }

    /** Le meilleur lancer sur l'adversaire, s'il continue comme maintenant et que le bot recule. */
    private fun flaskThrow(player: EntityPlayer, opponent: EntityPlayer, distance: Float, delay: Double = DECISION_TICKS): FlaskThrow.Throw =
        FlaskThrow.best(distance.toDouble(), closingOf(player, opponent, distance), BACKING, delay + Bot.serverDelayMs / 50.0)

    /** Blocs que l'adversaire parcourt vers le bot à chaque tick, négatif s'il s'éloigne. */
    private fun closingOf(player: EntityPlayer, opponent: EntityPlayer, distance: Float): Double {
        val velocity = opponent.getVelocity()
        val closing = ((player.posX - opponent.posX) * velocity.xCoord + (player.posZ - opponent.posZ) * velocity.zCoord) / distance.coerceAtLeast(0.1f)
        return closing.coerceIn(-FASTEST, FASTEST)
    }

    private fun harmfulSlot(): Int = Potions.find(*HARMFUL, splash = true)

    /** Faux tant que ses volutes montrent que l'adversaire a déjà cet effet : une potion jetée par-dessus serait perdue. */
    private fun isFreshEffect(opponent: EntityPlayer): Boolean {
        val stack = mc.thePlayer?.inventory?.getStackInSlot(harmfulSlot().takeIf { it >= 0 } ?: return false)
        val swirls = PotionSwirls.of(opponent)
        return effectsOf(stack).none { it.potionID in swirls }
    }

    /**
     * Vrai si la potion atteindrait l'adversaire, et lui seul. Repoussé ou en l'air, l'un des deux ne sera plus au même
     * endroit quand elle éclatera, et une flèche encore en vol le repousserait ; derrière des planches, elle éclaterait dessus.
     */
    private fun isGoodThrow(player: EntityPlayer, opponent: EntityPlayer, distance: Float): Boolean =
        distance in HARM_DISTANCE && now() - arrowAt > ARROW_MS && player.onGround && player.hurtTime == 0 && opponent.hurtTime == 0 &&
            canShoot(player, opponent) && flaskThrow(player, opponent, distance).worth >= GOOD_THROW

    /** Jette la potion sur l'adversaire, sans avancer : de trop près, le bot la prendrait aussi. */
    private fun throwAtHim(slot: () -> Int) = action.run {
        val player = mc.thePlayer ?: return@run
        val opponent = match.opponent ?: return@run
        flaskWatch.onAim()
        milkAt = now() + MILK_PAUSE_MS
        Mouse.stopClicking()
        Mouse.releaseRight()
        Movement.stopForward()
        Aim.projectile = null
        Movement.startBackward()
        val isPoison = Potions.find(Potion.poison, splash = true) == slot()
        val drains = isPoison || Potions.find(Potion.wither, splash = true) == slot()
        Inventory.selectSlot(slot())
        var flask = flaskThrow(player, opponent, distanceToOpponent())
        Aim.heldPitch = flask.pitch
        waitUntil(MAX_AIM_MS) {
            flask = flaskThrow(player, opponent, distanceToOpponent(), delay = THROW_TICKS)
            Aim.heldPitch = flask.pitch
            abs(player.prevRotationPitch - flask.pitch) <= PITCH_TOLERANCE
        }
        Inventory.selectSlot(slot())
        val before = flasks()
        Mouse.rightClick(EGG_CLICK_MS)
        if (waitUntil(EGG_CLICK_MS) { flasks() < before }) {
            flaskWatch.onThrow(flask.ticks)
            // Un poison ou un wither travaille seul : le bot s'en va sans attendre de voir s'il a pris
            if (drains) flaskLandsAt = now() + FLASK_ANSWER_MS
            if (isPoison) poisonedAt = now()
        }
        Mouse.releaseRight()
        Aim.heldPitch = null
        Inventory.select("sword")
        // Courir vers l'adversaire pendant que la potion vole pourrait mener le bot dedans : il attend alors qu'elle éclate
        val isTooClose = FlaskThrow.onMeIfRushing(flask.pitch, distanceToOpponent().toDouble(), closingOf(player, opponent, distanceToOpponent()), RUSH) > SPILL
        if (isTooClose) waitUntil(flask.ticks * 50 + Bot.serverDelayMs.toInt()) { distanceToOpponent() < CONTACT }
        Movement.stopBackward()
        Movement.startForward()
    }

    override fun onArrowShot() {
        arrowAt = now()
    }

    private fun flasks(): Int = Inventory.count(Inventory.HOTBAR) { it.item is ItemPotion }

    /** Case d'un œuf dont le monstre se bat. Les vaches, poules, chevaux et autres ne feraient que perdre du temps. */
    private fun eggSlot(): Int = Inventory.find { it.item is ItemMonsterPlacer && (it.metadata !in PEACEFUL || match.kit == BlitzKit.JOCKEY) }

    /**
     * Pose tous ses monstres devant lui dès le départ : ils s'en prennent à l'adversaire. Bouton tenu, le jeu en pose cinq
     * par seconde.
     */
    private fun hatch() = action.run {
        Mouse.stopClicking()
        Mouse.releaseRight()
        if (!Inventory.selectSlot(eggSlot())) return@run
        lookDown(EGG_PITCH)
        pause(110..160)
        Inventory.selectSlot(eggSlot())
        val before = Inventory.count(EGG)
        beasts.onHatch()
        Mouse.rightClick(HATCH_MS)
        waitUntil(HATCH_MS) { eggSlot() < 0 || Inventory.count(EGG) < before && distanceToOpponent() < EGG_DISTANCE.start }
        if (Inventory.count(EGG) >= before) eggFailures++
        Mouse.releaseRight()
        Aim.heldPitch = null
        Inventory.select("sword")
    }

    /** Un kit à arc tire d'abord : ses propres monstres gêneraient ses flèches. */
    private val eggDistance: ClosedFloatingPointRange<Float>
        get() = if (Inventory.count("arrow") > 0) LATE_EGG_DISTANCE else EGG_DISTANCE

    private fun ballSlot(): Int = Inventory.find { it.item === Items.snowball || it.item === Items.egg }

    /** Une boule de neige ou un œuf ne blesse pas, mais repousse comme la canne, cinq fois par seconde. */
    private fun throwBalls() = action.run {
        Mouse.stopClicking()
        Mouse.releaseRight()
        if (!Inventory.selectSlot(ballSlot())) return@run
        Aim.projectile = Projectile.SNOWBALL
        waitUntil(AIM_MS) { Aim.isSettled }
        Inventory.selectSlot(ballSlot())
        Mouse.rightClick(BALLS_MS)
        waitUntil(BALLS_MS) { ballSlot() < 0 || distanceToOpponent() !in BALL_DISTANCE }
        Mouse.releaseRight()
        Aim.projectile = null
        Inventory.select("sword")
    }

    /** Le plat qui nourrit le plus : pas les dix biscuits tant qu'il reste du bœuf. */
    private fun foodSlot(): Int {
        val inventory = mc.thePlayer?.inventory ?: return -1
        return Inventory.HOTBAR.filter { slot -> inventory.getStackInSlot(slot)?.let(::isFood) == true }
            .maxByOrNull { slot -> inventory.getStackInSlot(slot).let { (it.item as ItemFood).getHealAmount(it) } } ?: -1
    }

    /** À moins de 18 points de faim, la vie ne remonte plus. À 6, le bot ne peut plus courir : il mange dès qu'il peut. */
    private fun isSteakTime(player: EntityPlayer, distance: Float): Boolean {
        val food = player.foodStats.foodLevel
        return (food <= CANNOT_RUN && distance >= MEAL_DISTANCE || food < HEALING_FOOD && player.health < player.maxHealth && distance >= STEAK_DISTANCE) && foodSlot() >= 0
    }

    private fun eatSteak() = action.run {
        Movement.stopForward()
        Movement.startBackward()
        val isEaten = consume { Inventory.selectSlot(foodSlot()) }
        retryAt = now() + if (isEaten) EFFECT_DELAY_MS else RETRY_MS
        Movement.stopBackward()
        Movement.startForward()
    }

    // --- Feu et TNT

    /** Arrêté pour de bon, à manger ou derrière ses planches : un simple changement de sens ne dure pas si longtemps. */
    private val isStopped: Boolean
        get() = opponentWatch.stillFor >= STOPPED_PASSES

    private fun fireSlot(): Int = Inventory.find { it.item === Items.flint_and_steel || it.item === Items.fire_charge }

    private fun tntSlot(): Int = Inventory.find { it.item === TNT }

    /**
     * Vrai si l'adversaire est arrêté assez près : il faut une demi-seconde dans les flammes pour prendre feu. Contre un
     * adversaire qui se bat, ce geste coûterait un coup pour presque rien.
     */
    private fun burns(player: EntityPlayer, opponent: EntityPlayer, distance: Float): Boolean =
        now() >= burnAt && isStopped && distance in FIRE_DISTANCE && !opponent.isBurning && fireSlot() >= 0 && canShoot(player, opponent)

    /**
     * Vrai s'il est temps de poser une TNT : devant lui pour un adversaire qui arrive, si le kit protège des explosions, ou
     * au pied de celui qui s'est arrêté ou enfermé.
     */
    private fun explodes(distance: Float): Boolean {
        if (now() - trapAt < (if (plan.trapDistance == null) TNT_MS else TRAP_MS) || tntDuds >= MAX_TNT_DUDS || tntSlot() < 0) return false
        return plan.trapDistance?.contains(distance) == true || isStopped && distance in TNT_DISTANCE
    }

    private fun layTnt() {
        val isTrap = plan.trapDistance?.contains(distanceToOpponent()) == true
        trapAt = now()
        place(::tntSlot, onPlaced = {
            // Sur Hypixel, la TNT posée s'allume toute seule. Si ce serveur-ci ne le fait pas, en poser d'autres ne sert à rien
            if (waitUntil(LIT_TIMEOUT_MS) { beasts.isTntNear(mc.thePlayer ?: return@waitUntil false) }) return@place
            tntDuds++
            trapAt = -TNT_MS
        }) { if (isTrap) TRAP_PITCH else groundPitch(distanceToOpponent() - BESIDE) }
    }

    /** Hauteur du regard qui vise le sol à [distance] blocs. */
    private fun groundPitch(distance: Float): Float = Math.toDegrees(atan2(EYES, distance.coerceAtLeast(MIN_PLACE).toDouble())).toFloat()

    /** Pose au sol ce que tient [slot], là où mène le regard [pitch]. */
    private fun place(slot: () -> Int, onPlaced: suspend ScriptScope.() -> Unit = {}, pitch: () -> Float) = action.run {
        val player = mc.thePlayer ?: return@run
        Mouse.stopClicking()
        Mouse.releaseRight()
        Aim.projectile = null
        if (!Inventory.selectSlot(slot())) return@run
        waitUntil(MAX_AIM_MS) {
            Aim.heldPitch = pitch()
            abs(player.prevRotationPitch - pitch()) <= PLACE_TOLERANCE
        }
        Inventory.selectSlot(slot())
        Mouse.rightClick(PLACE_CLICK_MS)
        pause(60..90)
        Mouse.releaseRight()
        Aim.heldPitch = null
        Inventory.select("sword")
        onPlaced()
    }

    // --- Les planches de l'adversaire

    /** Une flèche dans ses planches est perdue. */
    override fun canShoot(player: EntityPlayer, opponent: EntityPlayer): Boolean =
        player.canEntityBeSeen(opponent) && (!perch.isOccupied || standoff.isInView(player, opponent))

    override fun canThrow(player: EntityPlayer, opponent: EntityPlayer): Boolean = player.canEntityBeSeen(opponent)

    /** Contourne son mur. Le bot le casse seulement s'il n'y a pas d'autre chemin : taper dessus à l'épée ne sert à rien. */
    override fun avoidHazards(player: EntityPlayer, opponent: EntityPlayer, distance: Float): Boolean {
        if (isBusy() || parry.isActive || Mouse.isRightDown) return false
        // Le chemin mènerait à ses pieds, sous ses flèches
        if (perch.isOccupied) return !cover.isHiding && standoff.flees(player, opponent, distance) || cover.tick(player, opponent, distance, isPerched = true)
        return detour.tick(player, opponent, distance)
    }

    override val freeShotDistance: ClosedFloatingPointRange<Float>
        get() = when {
            Inventory.count("arrow") <= SPARE_ARROWS -> FREE_SHOT_DISTANCE
            opponentWatch.isStill -> STILL_SHOT_DISTANCE
            else -> EARLY_SHOT_DISTANCE
        }

    // --- Déplacements

    override fun updateJump(player: EntityPlayer, distance: Float) {
        if (distance > JUMP_DISTANCE && !bow.isDrawing) Movement.startJumping() else Movement.stopJumping()
    }

    override fun jumpToClose(player: EntityPlayer, opponent: EntityPlayer, distance: Float) {}

    private companion object {
        fun isFood(stack: ItemStack): Boolean =
            stack.item is ItemFood && stack.item !is ItemAppleGold && stack.item !== Items.rotten_flesh && stack.item !== Items.fish

        val HEALING = arrayOf(Potion.heal, Potion.regeneration)
        val BOOSTS = arrayOf(Potion.absorption, Potion.damageBoost, Potion.resistance, Potion.moveSpeed, Potion.invisibility, Potion.healthBoost, Potion.saturation)
        val TNT: Item? by lazy { Item.getItemFromBlock(Blocks.tnt) }
        val MILK = Regex("\\b(milk|lait)\\b")

        /**
         * Cécité, faim, faiblesse, poison et wither : ce que le lait enlève au bot. Pas la lenteur : le geste coûte plus cher
         * qu'elle, surtout que l'adversaire vient de toute façon au contact.
         */
        val SICKNESS = setOf(15, 17, 18, 19, 20)

        /** Ce qu'il enlève à l'adversaire. */
        val STRENGTHS = setOf(PotionSwirls.STRENGTH, PotionSwirls.RESISTANCE)
        const val SICK_TICKS = 50

        /** Ceux-là font perdre de la vie ou empêchent de courir : même au contact, mieux vaut s'en laver. */
        val URGENT = setOf(15, 17, 19, 20)
        const val IDLE_MS = 1500L
        const val COMING = 0.1
        const val LONG_SICK_TICKS = 80
        const val MILK_REACH = 3.4f
        const val MILK_SHARE = 0.3
        const val MILK_PAUSE_MS = 1500L
        const val DOWN_PITCH = 88f
        const val LOW_PITCH = 60f
        const val MAX_AIM_MS = 400
        const val PITCH_TOLERANCE = 6f

        /** Ce que le bot parcourt en reculant, en blocs par tick. */
        const val BACKING = 0.12
        val HARMFUL = arrayOf(Potion.poison, Potion.wither, Potion.harm, Potion.blindness, Potion.hunger, Potion.weakness, Potion.moveSlowdown, Potion.confusion)

        const val JUMP_DISTANCE = 9f
        const val CONTACT = 3.4f
        const val FASTEST = 0.35

        /** Potions de force d'un Démoniste, et temps laissé pour qu'il boive chacune avant d'aller quand même au combat. */
        const val WARLOCK_POTIONS = 3
        const val WARY_MS = 8000L
        const val WARY_DISTANCE = 16f

        /** Au-delà, les flèches ne se comptent plus : le bot tire dès qu'il a le temps de bander son arc. */
        const val SPARE_ARROWS = 5

        /** Celui qui pose ses planches ou mange n'avance pas. */
        val STILL_SHOT_DISTANCE = 9f..33f

        /** Distance où l'adversaire ne touchera pas avant que la potion éclate, et ticks rouges restants d'un coup tout juste reçu. */
        const val SAFE_DISTANCE = 4.3f
        const val JUST_HIT = 8

        /** Ce que rend une potion de soin I. */
        const val FLASK_HEALTH = 4f
        const val DRINK_DISTANCE = 8f

        /** Boire prend 1,6 s : l'adversaire, qui avance pendant ce temps, ne doit pas arriver avant la fin. */
        const val DRINK_BOOST_DISTANCE = 14f
        const val MEAL_DISTANCE = 7f
        val ROD_DISTANCE = 3.5f..7f
        const val ROD_TIMEOUT_MS = 500

        /** Ticks jusqu'au départ de la potion, sans la connexion : au moment de la décision, puis une fois en main. */
        const val DECISION_TICKS = 8.0
        const val THROW_TICKS = 4.0

        /** Part de la potion qui compte comme un bon lancer, et distances où il vaut la peine d'y penser. */
        const val GOOD_THROW = 0.6
        val HARM_DISTANCE = 6f..18f

        /** Course du bot, en blocs par tick, et part de sa propre potion qu'il accepte de prendre. */
        const val RUSH = 0.28
        const val SPILL = 0.05

        /** Vol d'une flèche, et recul de celui qu'elle touche. */
        const val ARROW_MS = 900L

        /** Le temps que la potion éclate et que le jeu montre son effet. */
        const val FLASK_ANSWER_MS = 900L
        const val POISON_MS = 6000L

        /** Le nom interne des œufs qui font apparaître un monstre. */
        const val EGG = "monsterPlacer"

        /** Pendant l'approche : au contact, chaque œuf posé coûterait des coups. */
        val EGG_DISTANCE = 7f..60f
        val LATE_EGG_DISTANCE = 7f..18f
        const val HATCH_MS = 2000

        /** De plus près, l'épée ; de plus loin, trop de boules manqueraient. */
        val BALL_DISTANCE = 4.2f..13f
        const val AIM_MS = 250
        const val BALLS_MS = 1500

        const val CANNOT_RUN = 6
        const val HEALING_FOOD = 18
        const val STEAK_DISTANCE = 14f

        /** Le Train de la Hype a sa canne dans son inventaire, pas dans sa barre. */
        val NEEDED = listOf<(ItemStack) -> Boolean>(
            { it.item is ItemSword }, { it.item is ItemFishingRod }, { "hatchet" in it.unlocalizedName }, { isFood(it) }
        )
        const val SETUP_DISTANCE = 13f
        const val SETUP_CLOSE_DISTANCE = 8f

        /** Cochon, vache, poule, vache champignon, ocelot, cheval ou âne, lapin. */
        val PEACEFUL = setOf(90, 92, 93, 96, 98, 100, 101)
        val EGG_PITCH = 42..50
        const val EGG_CLICK_MS = 250

        /** Le serveur peut refuser les monstres : inutile d'insister. */
        const val MAX_EGG_FAILURES = 3
        const val RETRY_MS = 1500L

        /** À cette distance seulement le bot sort son briquet : de plus près, il serait pris dans ses propres flammes. */
        val FIRE_DISTANCE = 2.2f..4.2f
        const val FIRE_MS = 4000L
        const val STOPPED_PASSES = 20

        /** Le feu doit toucher le corps de l'adversaire, pas le bloc où il regarde. */
        const val AHEAD = 0.5f
        val TNT_DISTANCE = 3.5f..4.8f
        const val BESIDE = 0.9f

        /** Le temps qu'une TNT explose, à peu près. */
        const val TNT_MS = 4200L

        /** D'une TNT piège à la suivante : trois ou quatre sont posées le temps que l'adversaire arrive. */
        const val TRAP_MS = 900L
        const val LIT_TIMEOUT_MS = 500
        const val MAX_TNT_DUDS = 2

        /** La TNT piège se pose juste devant les pieds du bot. */
        const val TRAP_PITCH = 50f
        const val EYES = 1.62
        const val MIN_PLACE = 0.3f
        const val PLACE_TOLERANCE = 4f
        const val PLACE_CLICK_MS = 80
    }
}
