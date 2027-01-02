package best.spaghetcodes.kira.gametest

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.bot.Bot
import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.bot.control.Whim
import best.spaghetcodes.kira.bot.features.ArrowWatch
import best.spaghetcodes.kira.bot.features.Potions
import best.spaghetcodes.kira.bot.player.ArrowFlight
import best.spaghetcodes.kira.bot.player.Inventory
import best.spaghetcodes.kira.bot.tuning.ArrowShot
import best.spaghetcodes.kira.bot.tuning.Learning
import best.spaghetcodes.kira.core.HitBlockMode
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.gui.menu.GameMenuHost
import net.minecraft.client.gui.GuiChat
import net.minecraft.client.gui.inventory.GuiInventory
import net.minecraft.client.settings.KeyBinding
import net.minecraft.init.Items
import net.minecraft.potion.Potion
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot

/** Le déroulé de la dernière scène jouée. */
private var lastTrace: Trace? = null

/** Joue [scene] dans le prochain duel, jusqu'à ce que [isOver] soit vrai ou que [seconds] secondes soient passées. */
private suspend fun Steps.scene(mode: BotMode, scene: Scene, seconds: Int, isOver: (Duel) -> Boolean): Duel? {
    val previous = FakeHypixel.duel
    FakeHypixel.nextScene = scene
    if (!Bot.isRunning) startBot(mode) else if (Kira.settings.mode != mode) GameMenuHost.chooseMode(mode)
    val hasStarted = expect("${mode.displayName}, $scene : le combat commence", 45) {
        FakeHypixel.duel.let { it != null && it !== previous && it.state == Duel.State.FIGHTING }
    }
    if (!hasStarted) return null
    val duel = checkNotNull(FakeHypixel.duel)
    val trace = Trace("situation-${scene.name.lowercase()}-${mode.name.lowercase()}")
    // Tombé dans le vide ou battu, le joueur ne verrait plus le temps passer
    while (duel.won == null && duel.fightTicks < seconds * 20 && !isOver(duel)) {
        trace.add(duel)
        yield(Unit)
    }
    trace.save()
    lastTrace = trace
    duel.stop()
    expect("$scene : le combat se termine", 15) { duel.state == Duel.State.FINISHED }
    noErrors("pendant $scene")
    return duel
}

/** Sans adversaire en vue, le bot doit déjà franchir les marches. */
suspend fun Steps.steps() {
    for (mode in listOf(BotMode.CLASSIC, BotMode.CLASSIC_V2, BotMode.COMBO)) {
        var isAcross = false
        val duel = scene(mode, Scene.STEP, seconds = 12) {
            isAcross = mc.thePlayer.posZ > it.rules.stepEdge + 2
            isAcross
        } ?: continue
        val seconds = duel.fightTicks / 20f
        Report.check("${mode.displayName} : il saute la marche sans attendre l'adversaire", isAcross, "%.1f s".format(seconds))
    }
}

/** De loin, il doit éviter la plupart des flèches. */
suspend fun Steps.arrowsToDodge() {
    val duel = scene(BotMode.CLASSIC, Scene.ARCHER, seconds = 70) { it.arrowsFaced.count { arrow -> arrow.isOver } >= 24 } ?: return
    val arrows = duel.arrowsFaced.filter { it.isOver }
    for ((label, range) in listOf("moins de 14" to 0.0..14.0, "14 à 20" to 14.0..20.0, "20 à 28" to 20.0..28.0, "plus de 28" to 28.0..99.0)) {
        val shot = arrows.filter { it.distance in range }
        Report.note("Flèches reçues, tirées de $label blocs : ${shot.count { it.isHit }} sur ${shot.size}")
    }
    val far = arrows.filter { it.distance >= 18 }
    val hits = far.count { it.isHit }
    val near = arrows.filter { it.distance < 14 && it.isHit }
    Report.note("Parmi celles qui l'ont touché, tirées de moins de 14 blocs : ${near.count { it.isParried }} parées sur ${near.size}")
    Report.note("Adversaire proche qui lui fait face : ${duel.lookAwayTicks} ticks à regarder ailleurs sur ${duel.facedTicks}")
    Report.check("Il esquive les flèches tirées de loin", far.size >= 8 && hits * 3 <= far.size, "touché $hits fois sur ${far.size}")
}

/** À l'arc, il se déplace sans cesse, même quand l'adversaire est loin. */
suspend fun Steps.bowFromAfar() {
    Whim.isConstant = true
    val duel = scene(BotMode.BOW, Scene.ARCHER, seconds = 60) { it.arrowsFaced.count { arrow -> arrow.isOver } >= 20 }
    Whim.isConstant = false
    if (duel == null) return
    val far = duel.arrowsFaced.filter { it.isOver && it.distance >= 18 }
    Report.note("Bow : flèches reçues, tirées de plus de 18 blocs : ${far.count { it.isHit }} sur ${far.size}")
    Report.check("Bow : il touche de loin", duel.arrowHits >= 5, "${duel.arrowHits} sur ${duel.arrows} en ${duel.seconds} s")
    Report.check("Bow : il garde sa perle", duel.pearls == 0, duel.pearls)
    val given = "${duel.droppedArrows} flèches lâchées en renonçant à un tir, ${duel.bowlessTicks} ticks sans arc"
    Report.check("Bow : il garde son arc en main pour esquiver", duel.bowlessTicks == 0, given)
    Report.check("Bow : de loin, il fait un tour complet en bandant son arc", duel.bowSpins >= 1, "${duel.bowSpins} fois pour ${duel.arrows} flèches")
    keepsMoving(duel)
}

/** Collé par un adversaire, il reprend ses distances avec sa perle. */
suspend fun Steps.bowUpClose() {
    // L'adversaire revient aussitôt : c'est l'écart atteint qui compte, pas celui d'un instant plus tard
    var farthest = 0.0
    val duel = scene(BotMode.BOW, Scene.RUSHER, seconds = 25) {
        if (it.pearls > 0) farthest = maxOf(farthest, it.distance.toDouble())
        farthest >= 18
    } ?: return
    val detail = "${duel.pearls} perle, adversaire à %.1f blocs après ${duel.seconds} s".format(farthest)
    Report.check("Bow : collé, il s'échappe avec sa perle", duel.pearls == 1 && farthest >= 18, detail)
}

/** Un mur cache l'adversaire : il va là d'où il peut tirer, sans gâcher ses flèches. */
suspend fun Steps.bowAroundWall() {
    val duel = scene(BotMode.BOW, Scene.WALL, seconds = 40) { it.arrowHits >= 4 } ?: return
    Report.check("Bow : il contourne un mur pour tirer", duel.arrowHits >= 4, "${duel.arrowHits} sur ${duel.arrows} en ${duel.seconds} s")
    Report.check("Bow : il ne tire pas dans le mur", duel.blindArrows <= 1, duel.blindArrows)
    keepsMoving(duel)
}

/** Le bond entre deux tirs le ramène parfois d'où il vient : deux tirs de suite au même endroit restent normaux. */
private fun keepsMoving(duel: Duel) {
    val detail = "%.1f s au plus sans bouger d'un bloc, %.1f blocs par seconde".format(duel.longestStop / 20f, duel.walked * 20 / duel.fightTicks)
    Report.check("Bow : il ne reste jamais sur place", duel.longestStop <= 50, detail)
}

/** Le feu posé au briquet ne doit pas l'arrêter. */
suspend fun Steps.fire() {
    val duel = scene(BotMode.OP, Scene.FIRE, seconds = 45) { it.firesLit >= 12 } ?: return
    val ticks = duel.burningTicks - duel.pushedTicks
    val detail = "$ticks ticks pour ${duel.firesLit} feux, plus ${duel.pushedTicks} où un coup l'y avait projeté"
    Report.check("OP : il évite le feu au sol", duel.firesLit >= 8 && ticks <= duel.firesLit * 5, detail)
    Report.check("OP : il sort toujours du feu", duel.longestBurn <= 30, "${duel.longestBurn} ticks de suite au plus")
    Report.check("OP : il ne prend presque jamais feu", duel.ignitions.size <= 1, "après ${duel.ignitions} ticks d'affilée dans les flammes")
}

/** Un adversaire qui fuit pour manger est nargué, mais pas à chaque fois. */
suspend fun Steps.taunts() {
    // Son salut du début serait compté parmi les accroupissements
    Kira.settings.greeting = false
    val duel = scene(BotMode.CLASSIC, Scene.RUNNER, seconds = 110) {
        it.taunts.isNotEmpty() && it.retreats >= it.taunts.size + 4
    }
    Kira.settings.greeting = true
    if (duel == null) return
    val taunts = duel.taunts
    val detail = "${taunts.size} fois pour ${duel.retreats} fuites, accroupissements : $taunts"
    Report.check("Il nargue un adversaire qui fuit, mais pas à chaque fois", taunts.isNotEmpty() && taunts.size < duel.retreats, detail)
    Report.check("Un ou deux accroupissements à chaque fois", taunts.all { it in 1..2 }, taunts)
}

/** De loin, il reste un moment à main nue. Un adversaire qui accourt à ce moment-là le trouve armé. */
suspend fun Steps.bareHand() {
    val duel = scene(BotMode.BOXING, Scene.AFAR, seconds = 75) { it.charges >= 1 } ?: return
    val stays = duel.bareStays.joinToString { (ticks, before) -> "$ticks ticks dont $before avant de taper" }
    Report.check("Il reste un moment à main nue, sans taper tout de suite", duel.bareStays.any { (ticks, before) -> ticks >= 30 && before >= 7 }, "[$stays] en ${duel.seconds} s")
    Report.check("Il tape dans le vide à main nue, de loin", duel.airPunches.size >= 2 && duel.airPunches.all { it >= 9 }, "à ${duel.airPunches.map { "%.0f".format(it) }} blocs")
    Report.check("Il reprend son arme avant le contact", duel.charges >= 1 && duel.bareTicksNear == 0, "${duel.bareTicksNear} ticks à main nue à moins de 6 blocs, ${duel.charges} adversaire accouru")
}

/** Un saut à l'instant du coup le fait moins reculer. */
suspend fun Steps.exchanges() {
    val settings = Kira.settings
    settings.recoilJump = false
    val standing = Exchanges()
    val tapping = scene(BotMode.BOXING, Scene.SPARRING, seconds = 35) { standing.isOver(it) }
    settings.wTapChance = 0
    val flat = scene(BotMode.BOXING, Scene.SPARRING, seconds = 20) { it.swordHits >= 15 }
    settings.wTapChance = 100
    settings.recoilJump = true
    // Sans rendre les coups : sinon, il en reçoit parfois trop peu pour juger ses sauts
    settings.kiraHit = false
    val jumping = Exchanges()
    scene(BotMode.BOXING, Scene.SPARRING, seconds = 35) { jumping.isOver(it) }
    settings.kiraHit = true
    if (tapping != null && flat != null) {
        val detail = "${tapping.sprintHits} coups sur ${tapping.swordHits}, contre ${flat.sprintHits} sur ${flat.swordHits} sans Z-tap"
        Report.check("Z-tap : presque tous ses coups partent en pleine course", tapping.swordHits >= 5 && tapping.sprintHits * 10 >= tapping.swordHits * 7, detail)
        Report.check("À 0 %, il ne fait plus de Z-tap", flat.sprintHits * tapping.swordHits < tapping.sprintHits * flat.swordHits, detail)
    }

    for ((label, seen) in listOf("sans rien" to standing, "avec le saut, sans frapper" to jumping)) {
        Report.note("Boxing $label : ${seen.given} coups donnés, ${seen.taken} reçus, recul de %.2f bloc par coup reçu en courant".format(seen.push))
    }
    Report.check("Sans l'option, il ne saute pas en recevant un coup", standing.jumps == 0, "${standing.jumps} sur ${standing.blows}")
    val jumped = "${jumping.jumps} sur ${jumping.blows}"
    Report.check("Il saute à l'instant même où un coup arrive", jumping.blows >= 5 && jumping.jumps * 10 >= jumping.blows * 8, jumped)
}

/**
 * L'attitude « Parer sans frapper » lève l'épée même sans « Hit & Block ». Elle le fait surtout juste après un coup, car
 * c'est à ce moment-là que ce n'est pas à lui de frapper.
 */
suspend fun Steps.idleGuard() {
    Kira.settings.hitBlock = false
    Kira.settings.idleGuard = true
    scene(BotMode.CLASSIC, Scene.SPARRING, seconds = 30) { it.blocks >= 12 }?.let {
        val detail = "${it.blocks} fois en ${it.seconds} s, dont ${it.idleBlocks} loin de tout coup donné, ${it.parriedHits} coups parés sur ${it.swordHitsTaken}"
        Report.check("« Parer sans frapper » : il lève l'épée sans l'option « Hit & Block »", it.blocks >= 3, detail)
    }
    Kira.settings.idleGuard = false
    guardAfterHit()
}

/**
 * Un serveur en ligne retire l'élan de la course au coup donné dans le tick où l'épée monte. Celui de l'essai ne le fait
 * pas, mais il voit dans quel ordre les deux arrivent. Un tick d'écart peut s'y perdre quand la machine ralentit.
 */
private suspend fun Steps.guardAfterHit() {
    Kira.settings.hitBlock = true
    Kira.settings.hitBlockMode = HitBlockMode.PREDICTION.ordinal
    scene(BotMode.CLASSIC, Scene.SPARRING, seconds = 40) { it.blocks >= 10 }?.let {
        val detail = "${it.hastyBlocks} fois en même temps sur ${it.blocks}"
        Report.check("« Prédiction » : l'épée monte après son coup, pas en même temps", it.blocks >= 3 && it.hastyBlocks * 2 <= it.blocks, detail)
    }
    Kira.settings.hitBlock = false
}

/** Le chat s'ouvre alors que l'épée est levée : le jeu ne voit plus le bouton se relâcher, mais il doit continuer à frapper. */
suspend fun Steps.guardBehindScreen() {
    val settings = Kira.settings
    settings.hitBlock = true
    settings.hitBlockMode = HitBlockMode.PREDICTION.ordinal
    var openedAt = 0
    var hits = 0
    var guardBefore = 0
    val duel = scene(BotMode.CLASSIC, Scene.SPARRING, seconds = 60) {
        if (openedAt == 0 && it.swordHits > 0 && mc.thePlayer.isBlocking) {
            mc.displayGuiScreen(GuiChat())
            openedAt = it.fightTicks
            hits = it.swordHits
            guardBefore = it.longestGuard
        }
        openedAt > 0 && it.fightTicks > openedAt + SCREEN_TICKS
    }
    mc.displayGuiScreen(null)
    settings.hitBlock = false
    if (duel == null) return
    val detail = "${duel.swordHits - hits} coups, épée levée %.1f s au plus, %.1f s avant le chat".format(duel.longestGuard / 20f, guardBefore / 20f)
    Report.check("Derrière le chat ouvert, il baisse son épée et continue à frapper", openedAt > 0 && duel.swordHits >= hits + 3 && duel.longestGuard <= 20, detail)
}

/** Un adversaire qui refuse le contact est rattrapé et coincé, au lieu d'être suivi sans fin. */
suspend fun Steps.evaders() {
    scene(BotMode.CLASSIC_V2, Scene.FUGITIVE, seconds = 75) { it.swordHits >= 12 }?.let {
        Report.check("Il rattrape un adversaire qui court sans s'arrêter", it.swordHits >= 6, "${it.swordHits} coups d'épée en ${it.seconds} s")
    }
    // Chaque contact donne plusieurs coups, mais ils sont rares : en 75 secondes, le même bot en donnait de 4 à plus de 12
    scene(BotMode.CLASSIC_V2, Scene.KITER, seconds = 120) { it.swordHits >= 12 }?.let {
        val detail = "${it.swordHits} coups d'épée en ${it.seconds} s, touché par ${it.hooksTaken} hameçons sur ${it.hooksFaced}"
        Report.check("Il rejoint un adversaire qui recule en lançant sa canne", it.swordHits >= 8, detail)
        Report.check("La canne de l'adversaire le repousse vraiment", it.hooksTaken > 0, it.hooksTaken)
        val isWatched = it.facedTicks < 20 || it.lookAwayTicks * 3 <= it.facedTicks
        Report.check("Il ne quitte pas des yeux un adversaire proche qui lui fait face", isWatched, "${it.lookAwayTicks} ticks sur ${it.facedTicks}")
    }
}

/** Retard du serveur pour Nix, à l'aller comme au retour : 200 à 250 ms en tout. */
private const val REAL_LAG_MS = 100L

/** Un adversaire qui avance en lançant sa canne sans arrêt, avec le retard d'une vraie connexion. */
suspend fun Steps.rodPressure() {
    for (mode in listOf(BotMode.UHC, BotMode.CLASSIC)) {
        val name = mode.displayName
        Lag.set(REAL_LAG_MS)
        val duel = scene(mode, Scene.RODDER, seconds = 60) { false }
        val delay = Bot.serverDelayMs
        Lag.set(0)
        if (duel == null) continue
        val taken = duel.hitsTaken + duel.comboHitsTaken
        val detail = "${duel.swordHits} coups donnés contre $taken reçus, dont ${duel.comboHitsTaken} juste après un hameçon"
        Report.note("$name : retard mesuré par le bot $delay ms, canne de Kira ${duel.rodHits} sur ${duel.rods}, ${duel.blocks} parades, ${duel.hooksFaced * 60 / duel.seconds.coerceAtLeast(1)} lancers adverses par minute")
        explain(
            Report.check("$name : l'adversaire presse vraiment à la canne", duel.hooksFaced >= 30 && duel.hooksTaken * 4 >= duel.hooksFaced, "${duel.hooksTaken} hameçons sur ${duel.hooksFaced} ont touché"),
            // Mesuré : 49 à 17, puis 51 à 41 en UHC. Sur une minute, le hasard pèse : on ne signale que s'il perd nettement
            Report.check("$name : il ne frappe jamais avec sa canne", duel.rodStrikes == 0, "${duel.rodStrikes} coups"),
            Report.check("$name : il tient tête à un adversaire agressif à la canne", duel.swordHits >= 10 && duel.swordHits * 4 >= taken * 3, detail)
        )
    }
}

/** Presque mort, il tient l'adversaire à distance avec sa canne le temps de reprendre des forces, puis y retourne. */
suspend fun Steps.recovery() {
    var seconds = 0
    var taken = 0
    var given = 0
    var walled = 0
    var cornered = 0
    val duel = scene(BotMode.CLASSIC_V2, Scene.WEAK, seconds = 90) {
        if (seconds == 0) {
            taken = it.hitsTaken
            given = it.swordHits
            walled = it.walledTicks
            cornered = it.corneredTicks
            if (it.healths.first >= 18f) seconds = it.seconds
        }
        seconds > 0 && it.swordHits >= given + 3
    } ?: return
    val health = duel.healths.first / 2
    Report.check("Presque mort, il reprend des forces", seconds > 0, if (seconds > 0) "9 cœurs en $seconds s" else "$health cœurs après ${duel.seconds} s")
    Report.check("Sa canne tient l'adversaire à distance", seconds > 0 && taken <= 5, "$taken coups reçus, ${duel.rodHits} hameçons sur ${duel.rods} ont touché")
    Report.note("Délai de réponse du serveur mesuré par le bot : ${Bot.serverDelayMs} ms")
    val walls = "%.1f s tout près d'un mur, dont %.1f s dans un coin".format(walled / 20f, cornered / 20f)
    Report.check("Il ne recule pas dans un coin", cornered <= 40, walls)
    Report.check("Il retourne ensuite se battre", seconds > 0 && duel.swordHits >= given + 3, "${duel.swordHits - given} coups d'épée")
}

/** Il perd sa vie sans arrêt : il doit la reprendre en se jetant ses potions, puis aller en chercher d'autres dans l'inventaire. */
suspend fun Steps.splashHealing() {
    var opened = 0
    var openedEarly = 0
    var potionsLeft = 0
    var wasOpen = false
    val duel = scene(BotMode.NODEBUFF, Scene.DRAINED, seconds = 75) {
        val isOpen = mc.currentScreen is GuiInventory
        if (isOpen && !wasOpen) {
            opened++
            if (potionsLeft > 0) openedEarly++
        }
        if (!isOpen) potionsLeft = Potions.count(Inventory.HOTBAR, Potion.heal)
        wasOpen = isOpen
        it.potions >= 14 && !isOpen
    } ?: return
    val average = duel.healed / duel.potions.coerceAtLeast(1)
    val detail = "${duel.potions} potions en ${duel.seconds} s, %.1f points de vie rendus par potion sur 8".format(average)
    Report.note("NoDebuff : ${duel.pearls} perles lancées")
    Report.check("NoDebuff : il jette ses potions de soin", duel.potions >= 8, detail)
    Report.check("NoDebuff : elles éclatent sur lui", average >= 5, detail)
    Report.check("NoDebuff : il remplit sa barre depuis l'inventaire", opened > 0 && duel.potions > 4, "$opened fois")
    Report.check("NoDebuff : il la remplit avant qu'elle soit vide", openedEarly > 0, "$openedEarly fois sur $opened")
    Report.check("NoDebuff : il referme toujours l'inventaire", mc.currentScreen == null, mc.currentScreen)
}

/** L'adversaire s'enfuit : il le rejoint avec une perle. */
suspend fun Steps.pearlChase() {
    val duel = scene(BotMode.NODEBUFF, Scene.FUGITIVE, seconds = 30) { it.pearls > 0 } ?: return
    Report.check("NoDebuff : il lance une perle vers un adversaire qui s'enfuit", duel.pearls > 0, "${duel.pearls} en ${duel.seconds} s")
}

/** Montre le déroulé de la scène si un des contrôles a échoué. */
private fun explain(vararg checks: Boolean) {
    if (checks.any { !it }) lastTrace?.print(TRACE_PERIOD)
}

private const val TRACE_PERIOD = 5

/** Temps passé derrière le chat ouvert. */
private const val SCREEN_TICKS = 160

private const val SWORD = 0

/** Clics avec un seau montrés dans le compte rendu. */
private const val SHOWN_CLICKS = 20

/** Temps passé l'épée en main avant la touche suivante. */
private const val STRAY_TICKS = 30

/** Il perd sa vie sans arrêt et rien ne la lui rend : il doit manger. */
suspend fun Steps.uhcMeals() {
    val duel = scene(BotMode.UHC, Scene.DRAINED, seconds = 75) { it.heads == 3 && it.consumed >= 4 } ?: return
    val detail = "${duel.heads} têtes et ${duel.consumed} pommes en ${duel.seconds} s"
    explain(
        Report.check("UHC : il mange ses têtes et ses pommes", duel.heads == 3 && duel.consumed >= 4, detail),
        Report.check("UHC : il referme toujours l'inventaire", mc.currentScreen == null, mc.currentScreen)
    )
}

/**
 * Il verse sa lave sous l'adversaire qui mange, l'y laisse trois secondes pendant qu'il le frappe, puis la reprend. L'adversaire peut l'entraîner
 * loin d'une lave avant cela : il garde alors l'autre seau.
 */
suspend fun Steps.uhcLavaTrick() {
    // L'adversaire brûle une quinzaine de secondes à chaque fois, et le bot attend qu'il soit éteint : pas plus de quatre en 90 s
    var full = 0
    var left = 0
    val duel = scene(BotMode.UHC, Scene.EATER, seconds = 90) {
        left = it.fullBuckets
        full = maxOf(full, left)
        it.lavaPoured >= 2 && left == full
    } ?: return
    val poured = duel.lavaPoured + duel.waterPoured
    val average = duel.emptyBucketTicks / 20f / poured.coerceAtLeast(1)
    duel.bucketClicks.take(SHOWN_CLICKS).forEach { Report.note("UHC : clic au $it") }
    explain(
        Report.check("UHC : il verse sa lave sous l'adversaire qui mange", duel.lavaPoured >= 2, "${duel.lavaPoured} fois en ${duel.seconds} s"),
        Report.check("UHC : il la reprend ensuite", left >= full - 1, "%.1f s au sol en moyenne, $left seaux pleins sur $full, ${duel.bucketUses}".format(average))
    )
}

/**
 * Une touche 1 à 9 enfoncée par erreur : l'épée à la place de chaque objet que le bot vient de prendre, et la hache à la
 * place de l'épée. Il doit s'en rendre compte seul, manger quand même et ne pas rester l'épée levée.
 */
suspend fun Steps.strayKeys() {
    var last = 0
    var strays = 0
    var swordSince = 0
    var lost = 0
    var longestLoss = 0
    val duel = scene(BotMode.UHC, Scene.DRAINED, seconds = 75) {
        val inventory = mc.thePlayer.inventory
        val slot = inventory.currentItem
        val axe = Inventory.find { stack -> stack.item === Items.diamond_axe }
        lost = if (axe >= 0 && slot == axe) lost + 1 else 0
        longestLoss = maxOf(longestLoss, lost)
        swordSince = if (slot == SWORD) swordSince + 1 else 0
        when {
            mc.currentScreen != null -> {}
            slot != last && slot != SWORD && slot != axe -> { pressHotbar(SWORD); strays++ }
            axe >= 0 && swordSince == STRAY_TICKS -> { pressHotbar(axe); strays++; swordSince = 0 }
        }
        last = slot
        it.heads == 3 && it.consumed >= 2 && strays >= 10
    } ?: return
    val detail = "${duel.heads} têtes et ${duel.consumed} pommes en ${duel.seconds} s, $strays touches"
    explain(
        Report.check("Une touche lui change l'objet en main : il mange quand même", strays >= 5 && duel.heads >= 2 && duel.consumed >= 1, detail),
        Report.check("Une touche lui change l'objet en main : il reprend aussitôt l'épée", longestLoss <= 2, "$longestLoss ticks la hache en main")
    )
}

private fun pressHotbar(slot: Int) = KeyBinding.onTick(mc.gameSettings.keyBindsHotbar[slot].keyCode)

/** En feu, il s'éteint avec son eau au lieu de brûler huit secondes, et reprend le seau. */
suspend fun Steps.uhcFire() {
    var full = 0
    var left = 0
    val duel = scene(BotMode.UHC, Scene.ABLAZE, seconds = 60) {
        left = it.waterBuckets
        full = maxOf(full, left)
        it.timesSetAlight >= 4 && !mc.thePlayer.isBurning && left == full
    } ?: return
    val average = duel.alightTicks / 20f / duel.timesSetAlight.coerceAtLeast(1)
    val detail = "%.1f s en flammes à chaque fois, ${duel.waterPoured} seaux pour ${duel.timesSetAlight} feux".format(average)
    explain(
        Report.check("UHC : il éteint le feu qu'il a sur lui", duel.waterPoured >= 3 && average <= 2, detail),
        Report.check("UHC : il reprend son eau", left == full, "$left seaux d'eau sur $full")
    )
}

/** Sous un plafond bas, il saute sans arrêt : il y va plus vite qu'à découvert, où un sprint sauté fait 7 blocs par seconde. */
suspend fun Steps.uhcTunnel() {
    scene(BotMode.UHC, Scene.TUNNEL, seconds = 40) { it.isAcross && it.swordHits >= 3 }?.let {
        val speed = it.tunnelWalked * 20 / it.tunnelTicks.coerceAtLeast(1)
        val detail = "%.1f blocs par seconde pendant ${it.tunnelTicks} ticks".format(speed)
        explain(Report.check("UHC : il saute sans arrêt sous un plafond bas", it.tunnelTicks > 0 && speed >= 8, detail))
    }
}

/** Un trou trop profond pour un saut : il en sort en posant une planche sous ses pieds. */
suspend fun Steps.uhcHole() {
    val duel = scene(BotMode.UHC, Scene.HOLE, seconds = 40) { it.outOfHoleAt > 0 && it.swordHits >= 1 } ?: return
    explain(
        Report.check("UHC : il sort d'un trou de deux blocs avec ses planches", duel.outOfHoleAt in 1..100, "sorti après ${duel.outOfHoleAt} ticks, ${duel.planksUsed} planches"),
        Report.check("UHC : il repart ensuite à l'attaque", duel.swordHits >= 1, "${duel.swordHits} coups en ${duel.seconds} s")
    )
}

/** Un mur se contourne, et l'adversaire monté sur son escalier se frappe d'en bas. */
suspend fun Steps.uhcBuilds() {
    scene(BotMode.UHC, Scene.SHIELD, seconds = 40) { it.swordHits >= 3 }?.let {
        explain(
            Report.check("UHC : il contourne un petit mur sans le casser", it.shieldBroken == 0, "${it.shieldBroken} planches cassées"),
            Report.check("UHC : il frappe l'adversaire caché derrière", it.swordHits >= 3, "${it.swordHits} coups en ${it.seconds} s")
        )
    }
    scene(BotMode.UHC, Scene.STAIRS, seconds = 40) { it.swordHits >= 5 }?.let {
        explain(
            Report.check("UHC : il frappe d'en bas l'adversaire monté sur son escalier", it.swordHits >= 5, "${it.swordHits} coups en ${it.seconds} s"),
            Report.check("UHC : il ne monte pas plus haut que lui", it.aboveTicks == 0, "${it.aboveTicks} ticks")
        )
    }
}

/** Un abri fermé s'ouvre à la hache, à la hauteur de l'adversaire : du toit, l'épée ne l'atteint pas. */
suspend fun Steps.uhcShelter() {
    // Le même abri sans lave puis avec
    for (scene in listOf(Scene.SHELTER, Scene.SHELTER_LAVA)) {
        val name = if (scene == Scene.SHELTER) "sans lave" else "avec sa lave"
        val duel = scene(BotMode.UHC, scene, seconds = 45) { false } ?: continue
        explain(
            Report.check("UHC : il ouvre l'abri de l'adversaire et le frappe, $name", duel.swordHits >= 8, "${duel.swordHits} coups en ${duel.seconds} s"),
            Report.check("UHC : il le frappe sans prendre autant de coups, $name", duel.swordHitsTaken * 2 <= duel.swordHits, "${duel.swordHitsTaken} coups reçus pour ${duel.swordHits} donnés"),
            Report.check("UHC : il ne reste pas sur le toit de cet abri, $name", duel.aboveTicks <= 20, "${duel.aboveTicks} ticks au-dessus de lui")
        )
        Report.note("UHC : abri $name : ${duel.lavaPoured} laves versées, ${duel.lavaTicks} ticks dans la lave, ${duel.bucketUses}")
        if (scene == Scene.SHELTER_LAVA) explain(Report.check("UHC : il verse sa lave dans l'abri par le trou", duel.lavaPoured >= 1, "${duel.lavaPoured} fois"))
    }
}

/** Le dos au mur, l'adversaire ne peut pas reculer : la lave se pose contre ce mur, à hauteur de ses yeux. */
suspend fun Steps.uhcPinned() {
    val duel = scene(BotMode.UHC, Scene.PINNED, seconds = 45) { false } ?: return
    explain(
        Report.check("UHC : il verse sa lave sur l'adversaire collé au mur", duel.lavaPoured >= 1, "${duel.lavaPoured} fois en ${duel.seconds} s, ${duel.swordHits} coups"),
        Report.check("UHC : il ne se brûle pas avec", duel.lavaTicks <= 5, "${duel.lavaTicks} ticks dedans, ${duel.bucketUses}")
    )
}

/** Un adversaire dans un coin s'enferme : lave sur sa tête, planches de chaque côté, eau par-dessus. */
suspend fun Steps.uhcCorner() {
    val duel = scene(BotMode.UHC, Scene.CORNERED, seconds = 45) { it.trappedAt > 0 && it.fightTicks > it.trappedAt + 200 } ?: return
    explain(
        Report.check("UHC : il enferme l'adversaire dans l'obsidienne", duel.trappedAt > 0, "après ${duel.trappedAt} ticks, ${duel.planksUsed} planches, ${duel.lavaPoured} laves, ${duel.bucketUses}"),
        Report.check("UHC : l'adversaire ne peut plus en sortir", duel.trappedAt > 0 && duel.trapEscapes == 0, "${duel.trapEscapes} fois"),
        Report.check("UHC : il continue à le frapper", duel.trappedHits >= 5, "${duel.trappedHits} coups")
    )
}

/** Un mur de planches ou une tour ne protègent pas l'adversaire. */
suspend fun Steps.uhcBlocks() {
    // De loin, il tire d'abord ses flèches sur un adversaire qui ne bouge pas
    scene(BotMode.UHC, Scene.PLANKS, seconds = 70) { it.isAcross && it.swordHits >= 3 }?.let {
        explain(
            Report.check("UHC : il casse le mur qui le sépare de l'adversaire", it.isAcross, "en ${it.seconds} s"),
            Report.check("UHC : il reprend ensuite l'épée", it.swordHits >= 3, "${it.swordHits} coups")
        )
    }
    scene(BotMode.UHC, Scene.PERCHED, seconds = 50) { it.arrowHits >= 5 }?.let {
        explain(Report.check("UHC : il tire sur un adversaire perché", it.arrowHits >= 5, "${it.arrowHits} sur ${it.arrows} en ${it.seconds} s"))
    }
    scene(BotMode.UHC, Scene.TOWER_HOOK, seconds = 40) { it.swordHits >= 3 }?.let {
        explain(
            Report.check("UHC : sans flèches, il fait tomber à la canne l'adversaire perché", it.swordHits >= 1, "en ${it.seconds} s"),
            Report.check("UHC : il le frappe une fois tombé", it.swordHits >= 3, "${it.swordHits} coups")
        )
    }
    scene(BotMode.UHC, Scene.TOWER_ARCHER, seconds = 60) { it.swordHits >= 3 }?.let {
        val arrows = it.arrowsFaced.filter { arrow -> arrow.isOver }
        val hits = arrows.count { arrow -> arrow.isHit }
        Report.note("UHC : sous le tir d'un adversaire perché, sans flèches, touché $hits fois sur ${arrows.size}, ${it.planksUsed} planches")
        explain(
            Report.check("UHC : sans flèches, il ne reste pas au pied d'un adversaire perché", it.underTowerTicks <= 40, "${it.underTowerTicks} ticks"),
            Report.check("UHC : il ne reste jamais immobile en l'attendant", it.longestStill <= 100, "${it.longestStill} ticks de suite"),
            Report.check("UHC : il revient se battre une fois l'adversaire redescendu", it.swordHits >= 3, "${it.swordHits} coups en ${it.seconds} s")
        )
    }
}

/** En Blitz, tout le monde a des planches : un petit abri se contourne, et un mur sans passage se casse à la hache. */
suspend fun Steps.blitzPlanks() {
    scene(BotMode.BLITZ, Scene.SHIELD, seconds = 40) { it.swordHits >= 3 }?.let {
        explain(
            Report.check("Blitz : il contourne l'abri de l'adversaire sans le casser", it.shieldBroken == 0, "${it.shieldBroken} planches cassées"),
            Report.check("Blitz : il frappe l'adversaire caché derrière", it.swordHits >= 3, "${it.swordHits} coups en ${it.seconds} s")
        )
    }
    val breach = scene(BotMode.BLITZ, Scene.PLANKS, seconds = 50) {
        // Comme quand le joueur est passé sur une autre fenêtre : le jeu ne casse alors plus rien tout seul
        if (it.fightTicks <= 20) mc.inGameHasFocus = false
        it.isAcross && it.swordHits >= 3
    }
    mc.setIngameFocus()
    breach?.let {
        explain(
            Report.check("Blitz : il casse le mur qui barre tout le terrain, fenêtre inactive", it.isAcross, "en ${it.seconds} s"),
            Report.check("Blitz : il reprend ensuite l'épée", it.swordHits >= 3, "${it.swordHits} coups")
        )
    }
    stopBot()
}

/** En Blitz aussi : sans flèches ni canne, rester au pied de la tour d'un archer fait perdre en quelques secondes. */
suspend fun Steps.blitzTower() {
    scene(BotMode.BLITZ, Scene.TOWER_ARCHER, seconds = 60) { it.swordHits >= 3 }?.let {
        val arrows = it.arrowsFaced.filter { arrow -> arrow.isOver }
        val hits = arrows.count { arrow -> arrow.isHit }
        Report.note("Blitz : sous le tir d'un adversaire perché, sans flèches, touché $hits fois sur ${arrows.size}, ${it.planksUsed} planches")
        explain(
            Report.check("Blitz : il ne reste pas au pied d'un adversaire perché", it.underTowerTicks <= 40, "${it.underTowerTicks} ticks"),
            Report.check("Blitz : il s'abrite de ses flèches derrière des planches", it.planksUsed >= 2, "${it.planksUsed} planches"),
            Report.check("Blitz : il revient se battre une fois l'adversaire redescendu", it.swordHits >= 3, "${it.swordHits} coups en ${it.seconds} s")
        )
    }
    stopBot()
}

/** Un Démoniste plein de force frappe deux fois plus fort : le bot court jusqu'à ce que sa potion passe, puis revient. */
suspend fun Steps.blitzFury() {
    val duel = scene(BotMode.BLITZ, Scene.FURY, seconds = 45) { it.hitsAfterFury >= 3 } ?: return
    val detail = "%.1f blocs en moyenne pendant ${duel.furyTicks} ticks, ${duel.furyHits} coups reçus".format(duel.furyDistance / duel.furyTicks.coerceAtLeast(1))
    explain(
        Report.check("Blitz : il fuit un adversaire plein de force", duel.furyTicks > 0 && duel.furyDistance >= duel.furyTicks * 5.0, detail),
        Report.check("Blitz : cette force ne lui coûte presque aucun coup", duel.furyTicks > 0 && duel.furyHits <= 2, detail),
        Report.check("Blitz : il revient se battre ensuite", duel.hitsAfterFury >= 3, "${duel.hitsAfterFury} coups en ${duel.seconds} s")
    )
}

/** Les creepers de l'adversaire s'évitent, et le bot se sert de ses propres œufs et de ses boules de neige. */
suspend fun Steps.blitzMonsters() {
    val duel = scene(BotMode.BLITZ, Scene.MONSTERS, seconds = 25) { false } ?: return
    explain(
        Report.check("Blitz : il pose tous les monstres de son kit", duel.eggsLeft == 0, "${duel.eggsLeft} œufs restants"),
        Report.check("Blitz : il lance ses boules de neige", duel.snowballs > 0, "${duel.snowballs} boules"),
        Report.check("Blitz : il évite presque toutes les explosions", duel.creepers == 3 && duel.blasts <= 1, "${duel.blasts} sur ${duel.creepers} creepers"),
        Report.check("Blitz : il frappe quand même l'adversaire", duel.swordHits >= 3, "${duel.swordHits} coups en ${duel.seconds} s")
    )
}

/** Le lait du Laitier ne soigne pas : il le garde, même blessé, jusqu'à ce qu'un effet le gêne. */
suspend fun Steps.blitzMilkman() {
    val duel = scene(BotMode.BLITZ, Scene.MILKMAN, seconds = 20) { it.isCured } ?: return
    val detail = "${duel.potionsBeforePoison} potions avant le poison, ${duel.potions} en tout, ${duel.poisonTicks} ticks empoisonné"
    explain(
        Report.check("Blitz : le Laitier ne jette pas son lait pour rien", duel.potionsBeforePoison == 0, detail),
        Report.check("Blitz : le Laitier se lave du poison avec une seule potion", duel.isCured && duel.potions == 1, detail)
    )
}

/** La faiblesse du Rogue est pour l'adversaire : elle doit tomber sur lui, et jamais sur le bot. */
suspend fun Steps.blitzRogue() {
    val duel = scene(BotMode.BLITZ, Scene.ROGUE, seconds = 40) { it.weakRivalTicks > 20 } ?: return
    val detail = "${duel.potions} potions en ${duel.seconds} s, adversaire affaibli ${duel.weakRivalTicks} ticks, bot ${duel.weakPlayerTicks}"
    explain(
        Report.check("Blitz : la faiblesse du Rogue tombe sur l'adversaire", duel.weakRivalTicks > 20, detail),
        Report.check("Blitz : elle ne tombe pas sur lui", duel.weakPlayerTicks == 0, detail)
    )
}

/** Le Dompteur d'ânes selle son âne, va dessus à la rencontre de l'adversaire, et en descend pour se battre. */
suspend fun Steps.blitzDonkey() {
    val duel = scene(BotMode.BLITZ, Scene.DONKEY, seconds = 30) { it.leftAt != null && it.swordHits >= 3 } ?: return
    val leftAt = duel.leftAt
    val detail = "%.1f blocs en ${duel.ridingTicks} ticks en selle, descente à ${leftAt?.let { "%.1f blocs".format(it) } ?: "jamais"}".format(duel.ridden)
    explain(
        Report.check("Blitz : il selle son âne et avance dessus", duel.ridingTicks >= 10 && duel.ridden >= 2, detail),
        Report.check("Blitz : il descend avant le contact", leftAt != null && leftAt > 5, detail),
        Report.check("Blitz : il se bat ensuite à pied", duel.swordHits >= 3, "${duel.swordHits} coups en ${duel.seconds} s")
    )
}

/** La canne du Pêcheur est enchantée au point de valoir plus que son épée : il ne doit quand même frapper qu'à l'épée. */
suspend fun Steps.blitzFisherman() {
    val duel = scene(BotMode.BLITZ, Scene.FISHERMAN, seconds = 45) { it.swordHits >= 10 && it.rods >= 5 } ?: return
    val detail = "${duel.swordHits} coups donnés en ${duel.seconds} s, ${duel.hitsTaken} reçus, ${duel.rodHits} hameçons sur ${duel.rods} ont touché"
    explain(
        Report.check("Blitz : le Pêcheur attaque", duel.swordHits >= 8, detail),
        Report.check("Blitz : il ne frappe jamais avec sa canne", duel.rodStrikes == 0, "${duel.rodStrikes} coups"),
        Report.check("Blitz : il relance sa canne", duel.rods >= 3, detail)
    )
}

/** Le Paladin n'a que trois petites potions : il les jette toutes, et elles éclatent sur lui. */
suspend fun Steps.blitzPaladin() {
    var ticksSinceLast = 0
    val duel = scene(BotMode.BLITZ, Scene.PALADIN, seconds = 45) {
        // Le temps que la dernière éclate
        if (it.potions == 3) ticksSinceLast++
        ticksSinceLast > 30
    } ?: return
    val average = duel.healed / duel.potions.coerceAtLeast(1)
    val detail = "${duel.potions} potions en ${duel.seconds} s, %.1f points de vie rendus par potion sur 4".format(average)
    explain(
        Report.check("Blitz : le Paladin se sert de ses trois potions", duel.potions == 3, detail),
        Report.check("Blitz : ses potions éclatent sur lui", average >= 2.5, detail)
    )
}

/**
 * La bordure du monde se resserre, et le serveur blesse celui qui la touche. Il s'en écarte même quand l'adversaire, perché,
 * l'oblige à attendre de loin, et un coup reçu tout près d'elle ne l'y laisse pas.
 */
suspend fun Steps.worldBorder() {
    scene(BotMode.UHC, Scene.BORDER, seconds = 25) { false }?.let {
        val detail = "%.1f blocs au plus près, ${it.outsideTicks} ticks dehors".format(it.nearestBorder)
        explain(
            Report.check("UHC : il s'écarte de la bordure qui se resserre", it.nearestBorder >= 1, detail),
            Report.check("UHC : il attend encore loin de l'adversaire perché", it.distance >= 8, "%.1f blocs".format(it.distance))
        )
    }
    scene(BotMode.UHC, Scene.SMALL_BORDER, seconds = 40) { false }?.let {
        val detail = "${it.outsideTicks} ticks dehors sur ${it.fightTicks}, %.1f blocs au plus près, ${it.hitsTaken} coups reçus".format(it.nearestBorder)
        explain(
            Report.check("UHC : il se bat sans rester contre la bordure", it.outsideTicks * 20 <= it.fightTicks, detail),
            Report.check("UHC : la bordure ne l'empêche pas de frapper", it.swordHits >= 5, "${it.swordHits} coups")
        )
    }
    scene(BotMode.UHC, Scene.PUSHED_OUT, seconds = 45) { it.pushes >= 6 }?.let {
        val detail = "${it.pushedOutTicks} ticks dehors pour ${it.pushes} sorties"
        explain(Report.check("UHC : poussé hors de la bordure, il rentre aussitôt", it.pushes >= 3 && it.pushedOutTicks <= 20 * it.pushes, detail))
    }
}

/** La lave au sol se contourne ou se saute : attendre devant, ou marcher dedans, ferait perdre le duel. */
suspend fun Steps.uhcLava() {
    for ((scene, name) in listOf(Scene.LAVA_BARRIER to "deux laves à six blocs l'une de l'autre", Scene.LAVA_WALL to "une lave d'un mur à l'autre")) {
        scene(BotMode.UHC, scene, seconds = 40) { it.isAcross && it.swordHits >= 3 }?.let {
            explain(
                Report.check("UHC : il franchit $name", it.isAcross && it.swordHits >= 3, "en ${it.seconds} s, ${it.swordHits} coups"),
                Report.check("UHC : il ne touche pas cette lave", it.lavaTicks == 0, "${it.lavaTicks} ticks")
            )
        }
    }
    scene(BotMode.UHC, Scene.LAVA_POOLS, seconds = 45) { false }?.let {
        Report.note("UHC : entre quatre flaques, ${it.nearLavaTicks} ticks à moins d'un bloc de la lave sur ${it.fightTicks}")
        explain(
            Report.check("UHC : il se bat sans aller dans la lave", it.lavaTicks <= 20 && it.swordHits >= 5, "${it.lavaTicks} ticks dedans, ${it.swordHits} coups"),
            Report.check("UHC : il se tient à l'écart de la lave", it.nearLavaTicks * 5 <= it.fightTicks, "${it.nearLavaTicks} ticks sur ${it.fightTicks}")
        )
    }
}

/** L'eau de l'adversaire se contourne : à contre-courant, il n'avancerait presque plus. */
suspend fun Steps.uhcWater() {
    scene(BotMode.UHC, Scene.WATER, seconds = 40) { it.isAcross && it.swordHits >= 3 }?.let {
        explain(
            Report.check("UHC : il rejoint l'adversaire derrière l'eau", it.isAcross && it.swordHits >= 3, "en ${it.seconds} s, ${it.swordHits} coups"),
            Report.check("UHC : il contourne cette eau", it.waterTicks <= 10, "${it.waterTicks} ticks dedans")
        )
    }
    val duel = scene(BotMode.UHC, Scene.WATER_MIDDLE, seconds = 40) { it.isAcross && it.swordHits >= 3 } ?: return
    explain(
        Report.check("UHC : il rejoint l'adversaire derrière l'eau du milieu", duel.isAcross && duel.swordHits >= 3, "en ${duel.seconds} s, ${duel.swordHits} coups"),
        // Parti en biais, il la contourne parfois d'assez loin pour n'avoir rien à assécher
        Report.check("UHC : il assèche cette eau avec ses planches, ou l'évite", duel.isMiddleDry || duel.waterTicks == 0, "${duel.planksUsed} planches, ${duel.waterTicks} ticks dans l'eau")
    )
}

/** Celui qui campe derrière son eau, canne en main : à la nage contre le courant, chaque hameçon ramènerait au départ. */
suspend fun Steps.uhcWaterHook() {
    Lag.set(REAL_LAG_MS)
    val duel = scene(BotMode.UHC, Scene.WATER_HOOK, seconds = 60) { it.isAcross && it.swordHits >= 3 }
    Lag.set(0)
    if (duel == null) return
    val detail = "${duel.hooksTaken} hameçons sur ${duel.hooksFaced} ont touché, ${duel.waterTicks} ticks dans l'eau"
    explain(
        Report.check("UHC : l'adversaire le tient vraiment à distance à la canne", duel.hooksTaken >= 1, detail),
        Report.check("UHC : il rejoint celui qui campe entre ses six sources, canne en main", duel.isAcross && duel.swordHits >= 3, "en ${duel.seconds} s, ${duel.swordHits} coups, $detail")
    )
}

/** Une eau qu'on ne peut ni contourner ni couvrir se saute : en marchant, il y resterait plus de cinq secondes. */
suspend fun Steps.uhcWaterHop() {
    val duel = scene(BotMode.UHC, Scene.WATER_WALL, seconds = 40) { it.isAcross && it.swordHits >= 1 } ?: return
    val detail = "${duel.afloatTicks} ticks dans l'eau ou à sa surface, dont ${duel.waterTicks} freiné"
    explain(
        Report.check("UHC : il rejoint l'adversaire derrière une eau qui barre tout", duel.isAcross && duel.swordHits >= 1, "en ${duel.seconds} s, ${duel.swordHits} coups"),
        Report.check("UHC : il saute cette eau au lieu d'y marcher", duel.afloatTicks in 1..80, detail)
    )
}

/** La lave laissée au sol par l'adversaire : une planche dessus, et il ne peut plus la reprendre. */
suspend fun Steps.uhcOwnSource() {
    val duel = scene(BotMode.UHC, Scene.OWN_SOURCE, seconds = 40) { it.coveredAt > 0 && it.swordHits >= 1 } ?: return
    explain(
        Report.check("UHC : il pose une planche sur la lave de l'adversaire", duel.coveredAt > 0, "après ${duel.coveredAt} ticks, ${duel.planksUsed} planches"),
        Report.check("UHC : il ne brûle pas dans cette lave", duel.lavaTicks <= 10, "${duel.lavaTicks} ticks dedans"),
        Report.check("UHC : il repart ensuite à l'attaque", duel.swordHits >= 1, "${duel.swordHits} coups en ${duel.seconds} s")
    )
}

/** Sans eau, il sort son dernier seau vide de l'inventaire et le remplit à la première source. */
suspend fun Steps.uhcWaterless() {
    val duel = scene(BotMode.UHC, Scene.WATERLESS, seconds = 40) { it.wateredAt > 0 && it.swordHits >= 1 } ?: return
    explain(
        Report.check("UHC : sans eau, il remplit le seau vide de son inventaire", duel.wateredAt > 0, "après ${duel.wateredAt} ticks, ${duel.bucketUses}"),
        Report.check("UHC : il repart ensuite à l'attaque", duel.swordHits >= 1, "${duel.swordHits} coups en ${duel.seconds} s")
    )
}

/** Enfermé dans une lave et sans eau, il la reprend avec un seau vide au lieu d'y rester jusqu'à en mourir. */
suspend fun Steps.uhcLavaTrap() {
    val duel = scene(BotMode.UHC, Scene.LAVA_TRAP, seconds = 40) { it.swordHits >= 1 } ?: return
    val detail = "lave reprise après ${duel.trapEmptiedAt} ticks, ${duel.lavaTicks} ticks dedans, ${duel.bucketUses}"
    explain(
        Report.check("UHC : pris dans la lave, il la reprend avec un seau vide", duel.trapEmptiedAt in 1..60, detail),
        Report.check("UHC : il sort vite de cette lave", duel.lavaTicks <= 60, detail),
        Report.check("UHC : il repart ensuite à l'attaque", duel.swordHits >= 1, "${duel.swordHits} coups en ${duel.seconds} s")
    )
}

/** Une lave versée sur lui en plein combat : il gagne le bord le plus proche au lieu d'y avancer vers l'adversaire. */
suspend fun Steps.uhcLavaAssault() {
    val duel = scene(BotMode.UHC, Scene.LAVA_ASSAULT, seconds = 45) { it.assaults >= 6 } ?: return
    explain(
        Report.check("UHC : il sort vite des laves versées sur lui", duel.assaults >= 3 && duel.lavaTicks <= 30 * duel.assaults, "${duel.lavaTicks} ticks dedans pour ${duel.assaults} laves, ${duel.bucketUses}"),
        Report.check("UHC : ces laves ne l'empêchent pas de se battre", duel.swordHits >= 5, "${duel.swordHits} coups en ${duel.seconds} s")
    )
}

/** Des blocs posés sur une marche se contournent : la hache ne les casse presque pas. */
suspend fun Steps.uhcLedge() {
    val duel = scene(BotMode.UHC, Scene.LEDGE, seconds = 30) { it.isAcross && it.swordHits >= 1 } ?: return
    explain(
        Report.check("UHC : il rejoint l'adversaire derrière des blocs posés sur une marche", duel.isAcross && duel.swordHits >= 1, "en ${duel.seconds} s, ${duel.swordHits} coups"),
        Report.check("UHC : il contourne ces blocs au lieu de les casser", duel.axeTicks == 0, "${duel.axeTicks} ticks la hache en main")
    )
}

/** Tirer par-dessus un muret, en saut de côté : jamais le regard laissé sur le chemin qui le contourne. */
suspend fun Steps.uhcLowWall() {
    val duel = scene(BotMode.UHC, Scene.LOW_WALL, seconds = 45) { it.arrows >= 8 } ?: return
    val speed = duel.drawWalked * 20 / duel.drawTicks.coerceAtLeast(1)
    explain(
        Report.check("UHC : il répond à un archer à l'arc", duel.arrows >= 3, "${duel.arrows} flèches en ${duel.seconds} s, ${duel.arrowHits} touchent"),
        Report.check("UHC : aucune flèche ne part ailleurs que vers l'adversaire", duel.strayArrows == 0, "${duel.strayArrows} sur ${duel.arrows}"),
        Report.check("UHC : il bouge en bandant son arc", speed >= 2, "%.1f blocs par seconde".format(speed))
    )
}

/** De près, contre des flèches qui s'enchaînent, changer sans cesse de côté en évite la plupart. */
suspend fun Steps.arrowSpam() {
    val duel = scene(BotMode.CLASSIC, Scene.SPAMMER, seconds = 60) { it.arrowsFaced.count { arrow -> arrow.isOver } >= 24 } ?: return
    val arrows = duel.arrowsFaced.filter { it.isOver && it.distance >= 4 }
    val hits = arrows.count { it.isHit }
    explain(Report.check("Il esquive les flèches enchaînées de près", arrows.size >= 10 && hits * 20 <= arrows.size * 11, "touché $hits fois sur ${arrows.size}"))
}

/** Un adversaire qui se cache sans cesse derrière des planches : il les contourne, et lance sa canne en chemin. */
suspend fun Steps.uhcHideouts() {
    val duel = scene(BotMode.UHC, Scene.BUILDER, seconds = 60) { it.hideouts >= 10 && it.rodsAroundHideout >= 2 } ?: return
    val detail = "${duel.hideouts} abris en ${duel.seconds} s, ${duel.swordHits} coups donnés contre ${duel.hitsTaken + duel.comboHitsTaken} reçus"
    explain(
        Report.check("UHC : il rejoint l'adversaire caché derrière ses planches", duel.hideouts >= 4 && duel.swordHits >= duel.hideouts, detail),
        Report.check("UHC : il lance sa canne en contournant les planches", duel.rodsAroundHideout >= 1, "${duel.rodsAroundHideout} lancers sur ${duel.rods}")
    )
}

/** Sans flèches face à un archer, il pose ses planches et attend derrière au lieu d'avancer sous les tirs. */
suspend fun Steps.uhcSiege() {
    val duel = scene(BotMode.UHC, Scene.SIEGE, seconds = 60) { it.arrowsFaced.count { arrow -> arrow.isOver } >= 20 } ?: return
    val arrows = duel.arrowsFaced.filter { it.isOver }
    val hits = arrows.count { it.isHit }
    explain(
        Report.check("UHC : il s'abrite derrière ses planches", duel.planksUsed >= 2, "${duel.planksUsed} planches"),
        Report.check("UHC : ses planches arrêtent les flèches", arrows.size >= 10 && hits * 4 <= arrows.size, "touché $hits fois sur ${arrows.size}")
    )
}

/** Loin de l'adversaire, une potion ne coûte rien : il jette les secondes dès que les premières s'épuisent. */
suspend fun Steps.spareFlasks() {
    val duel = scene(BotMode.OP, Scene.FLASKS, seconds = 30) { it.splashes.size >= 4 } ?: return
    val spare = duel.splashes.drop(2)
    Report.check("OP : de loin, il jette sa seconde vitesse et sa seconde régénération", spare.map { it.potion }.toSet().size == 2, "${duel.splashes} en ${duel.seconds} s")
    Report.check("OP : il reçoit ces potions presque en entier", spare.isNotEmpty() && spare.all { it.share >= 0.6 }, spare)
}

/** Une pomme effacerait ce qui reste d'une potion de régénération : il ne mange avec l'adversaire qu'une fois celle-ci finie. */
suspend fun Steps.appleOrPotion() {
    var mealsBefore = 0
    var eatenBefore = 0
    val duel = scene(BotMode.OP, Scene.POTION, seconds = 100) {
        val isHealing = (mc.thePlayer.getActivePotionEffect(Potion.regeneration)?.duration ?: 0) > 200
        if (isHealing) {
            mealsBefore = it.rivalMeals
            eatenBefore = it.consumed
        }
        !isHealing && it.consumed > eatenBefore
    } ?: return
    val detail = "$eatenBefore pommes pour $mealsBefore repas de l'adversaire"
    Report.check("OP : il ne mange pas tant que la potion le soigne", mealsBefore > 0 && eatenBefore == 0, detail)
    Report.check("OP : ensuite, il mange en même temps que l'adversaire", duel.consumed > eatenBefore, "${duel.consumed} pommes en ${duel.seconds} s")
}

/** Ce que le bot mesure de ses flèches doit correspondre à ce qui se passe sur le serveur. */
suspend fun Steps.arrowMeasures() {
    class Seen(val time: Long, val shot: ArrowShot, val pass: ArrowFlight.Pass)

    Report.check("Le joueur n'est pas l'entité numéro 0", mc.thePlayer.entityId != 0)
    val seen = ArrayList<Seen>()
    val watch = ArrowWatch { shot, _, pass, _ -> seen += Seen(System.currentTimeMillis(), shot, pass) }
    val before = Learning.bow.arrows
    val duel = scene(BotMode.BOW, Scene.TARGET, seconds = 90) {
        Bot.match?.opponent?.let { opponent -> watch.tick(mc.thePlayer, opponent) }
        seen.size >= 45
    } ?: return

    val matched = seen.mapNotNull { mine ->
        duel.passes.minByOrNull { abs(it.time - mine.time) }?.takeIf { abs(it.time - mine.time) < 700 }?.let { mine to it }
    }
    // Une ligne par flèche : distance, vitesse de départ, pieds de l'adversaire, hauteur corrigée de, vraie, mesurée
    File(Report.folder, "deroule-fleches.txt").writeText(matched.joinToString("\n", postfix = "\n") { (mine, real) ->
        "%4.1f %.2f %5.2f %5.2f %5.2f %5.2f".format(
            Locale.ROOT, mine.shot.distance, real.speed, real.feet, mine.shot.correction.height, real.pass.height, mine.pass.height
        )
    })
    val pairs = matched.map { (mine, real) -> mine to real.pass }
    Report.check("Il suit ses flèches jusqu'à l'adversaire", pairs.size >= 10 && pairs.size * 10 >= duel.passes.size * 6, "${pairs.size} sur ${duel.passes.size}")
    Report.check("Son apprentissage les retient", Learning.bow.arrows - before >= pairs.size, "${Learning.bow.arrows - before} de plus")
    if (pairs.isEmpty()) return

    val height = pairs.map { (mine, real) -> mine.pass.height - real.height }.average()
    Report.check("Il mesure la bonne hauteur", abs(height) < 0.2, "%.2f bloc d'écart en moyenne".format(height))
    // Une erreur d'un tick sur l'instant du passage se voit dans le sens où marche l'adversaire
    val ahead = pairs.filter { (mine, _) -> hypot(mine.shot.velocityX, mine.shot.velocityZ) > 0.08 }.map { (mine, real) ->
        val speed = hypot(mine.shot.velocityX, mine.shot.velocityZ)
        ((mine.pass.dx - real.dx) * mine.shot.velocityX + (mine.pass.dz - real.dz) * mine.shot.velocityZ) / speed
    }.average()
    Report.check("Il la mesure au bon instant", ahead.isNaN() || abs(ahead) < 0.25, "%.2f bloc d'écart en moyenne".format(ahead))

    val real = pairs.map { it.second }
    Report.note("Hauteur réelle des flèches au-dessus des pieds : %.2f en moyenne, écart de côté : %.2f".format(real.map { it.height }.average(), real.map { it.side }.average()))
    val corrections = listOf(15.0, 25.0, 35.0).map { distance ->
        Learning.bow.at(distance).let { "à %.0f blocs, %.2f bloc et %.1f tick".format(distance, it.height, it.lead) }
    }
    Report.note("Corrections : ${corrections.joinToString(" ; ")}")
    Report.check("Sa correction reste raisonnable", listOf(15.0, 25.0, 35.0).all { abs(Learning.bow.at(it).height) < 0.7 })
}

/** Le sol disparaît sous lui : il doit remonter d'un double saut, avec la touche de saut puis avec la plume. */
suspend fun Steps.spleefChasms() {
    for ((scene, way) in listOf(Scene.CHASM to "la touche de saut", Scene.CHASM_FEATHER to "la plume")) {
        val duel = scene(BotMode.BOW_SPLEEF, scene, seconds = 32) { checkNotNull(it.spleef).chasms >= 6 } ?: continue
        val game = checkNotNull(duel.spleef)
        val detail = "${game.jumps} doubles sauts pour ${game.chasms} trous"
        Report.check("Bow Spleef : il remonte de chaque trou avec $way", game.chasms >= 5 && duel.won == true, detail)
        Report.check("Bow Spleef : il ne gaspille pas ses doubles sauts avec $way", game.jumps <= game.chasms + 1, detail)
    }
}

/** Dans un coin de deux murs, entouré de trous : il doit en sortir, au lieu de pousser sur les murs. */
suspend fun Steps.spleefCorner() {
    var farthest = 0.0
    val start = Rules.BOW_SPLEEF.start
    val duel = scene(BotMode.BOW_SPLEEF, Scene.SPLEEF_CORNER, seconds = 10) {
        // Le temps que le jeu le place au départ. Tomber dans un trou n'est pas sortir : seul le sol compte
        if (it.fightTicks > 10 && mc.thePlayer.onGround) farthest = maxOf(farthest, hypot(mc.thePlayer.posX - start.xCoord, mc.thePlayer.posZ - start.zCoord))
        farthest > OUT_OF_CORNER
    } ?: return
    val detail = "à %.1f blocs du coin en %.1f s".format(farthest, duel.fightTicks / 20f)
    Report.check("Bow Spleef : il sort d'un coin de murs", farthest > OUT_OF_CORNER && duel.fightTicks <= 120, detail)
}

/** À cette distance du coin, en blocs, il en est bien sorti. */
private const val OUT_OF_CORNER = 3.5

/** Les coups n'existent pas en Bow Spleef : même collé par l'adversaire, aucun de ses clics ne doit le toucher. */
suspend fun Steps.spleefContact() {
    var near = 0
    var lastTick = 0
    val duel = scene(BotMode.BOW_SPLEEF, Scene.CLINGY, seconds = 30) {
        if (it.fightTicks != lastTick) {
            lastTick = it.fightTicks
            if (Bot.match?.opponent?.let(mc.thePlayer::getDistanceToEntity)?.let { distance -> distance < 4 } == true) near++
        }
        false
    } ?: return
    val game = checkNotNull(duel.spleef)
    val detail = "${game.punches} coups, $near ticks de tout près, ${game.triples} triples tirs et ${game.repulses} répulsions en ${duel.fightTicks / 20} s"
    Report.note("Bow Spleef, adversaire collé : $detail")
    Report.check("Bow Spleef : même collé, il ne frappe jamais l'adversaire", near >= 100 && game.punches == 0, detail)
}
