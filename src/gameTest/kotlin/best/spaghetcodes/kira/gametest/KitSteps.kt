package best.spaghetcodes.kira.gametest

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.bot.BlitzKit
import best.spaghetcodes.kira.bot.Bot
import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.bot.Phase
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.stats.Stats
import best.spaghetcodes.kira.utils.tr
import net.minecraft.client.gui.inventory.GuiChest
import net.minecraft.server.MinecraftServer
import kotlin.math.hypot

/** Avant un duel en Blitz, il prend un des kits cochés, puis le reconnaît au début du combat. */
suspend fun Steps.blitzKits() {
    val unknown = KitMenu.titles.filter { BlitzKit.inText(it) == null }
    Report.check("Il connaît les 42 kits du menu du serveur", unknown.isEmpty() && KitMenu.titles.mapNotNull(BlitzKit::inText).toSet().size == 42, unknown)

    pickAndFight(BlitzKit.ARMORER, FakeKit.ARMORER, "sur la deuxième page", isFirst = true) { it.chosen == FakeKit.ARMORER.title }
    pickAndFight(BlitzKit.ARMORER, FakeKit.ARMORER, "déjà choisi, sans rien cliquer") { it.timesOpened > 0 && it.chosen == null }

    Kira.settings.randomBlitzKit = true
    Kira.settings.randomKits = listOf(BlitzKit.MILKMAN)
    pickAndFight(BlitzKit.MILKMAN, FakeKit.MILKMAN, "au hasard parmi les kits permis, même si un autre est coché", checked = BlitzKit.ARMORER) { it.chosen == FakeKit.MILKMAN.title }
    Kira.settings.randomBlitzKit = false
    Kira.settings.randomKits = BlitzKit.values().toList()

    // En dernier : le serveur garde ce kit pour le duel suivant, qui vérifie aussi le tir à l'arc
    pickAndFight(BlitzKit.ROGUE, FakeKit.ROGUE, "sur la première page") { it.chosen == FakeKit.ROGUE.title }

    Kira.settings.playedKits = emptyList()
    duel(BotMode.BLITZ)
    Report.check("Sans kit coché, il ne touche pas au menu", FakeHypixel.duel?.kitMenu?.timesOpened == 0)
    stopBot()
    menuOpenedByHand()
    KitMenu.reset()
}

/** Le joueur ouvre lui-même le menu des kits : le bot ne marche plus, repart quand il se ferme, et le ferme si le combat commence. */
private suspend fun Steps.menuOpenedByHand() {
    FakeHypixel.nextWait = LONGER_WAIT
    val previous = FakeHypixel.duel
    startBot(BotMode.BLITZ)
    if (!expect("Menu ouvert à la main : il arrive dans la salle d'attente", 45) { FakeHypixel.duel.let { it != null && it !== previous } && Bot.phase == Phase.WAITING }) return
    val duel = checkNotNull(FakeHypixel.duel)
    expect("Il marche en attendant", 4) { isWalking() }
    showMenu(duel)
    // Le temps de finir le saut que l'ouverture a interrompu
    pause(1000)
    val moved = duel.kitMenu.movedTicks
    val open = duel.kitMenu.openTicks
    val yaw = mc.thePlayer.rotationYaw
    pause(1500)
    val stillTicks = duel.kitMenu.openTicks - open
    Report.check("Derrière le menu, il reste sur place", stillTicks > 15 && duel.kitMenu.movedTicks == moved, "${duel.kitMenu.movedTicks - moved} ticks en mouvement sur $stillTicks")
    Report.check("Et il ne tourne pas la tête", mc.thePlayer.rotationYaw == yaw)
    mc.thePlayer.closeScreen()
    expect("Le menu fermé, il repart", 2) { isWalking() }
    showMenu(duel)
    expect("Le combat commence, il ferme le menu", LONGER_WAIT + 5) { duel.state == Duel.State.FIGHTING && Bot.match != null && mc.currentScreen == null }
    expect("Et il se bat", 120) { duel.won != null }
    stopBot()
}

private suspend fun Steps.showMenu(duel: Duel) {
    MinecraftServer.getServer().addScheduledTask { duel.kitMenu.show() }
    expect("Le menu des kits s'ouvre", 2) { mc.currentScreen is GuiChest }
}

private fun isWalking() = mc.currentScreen == null && mc.thePlayer.run { hypot(motionX, motionZ) > 0.1 }

/** [checked] : le kit coché dans le menu de Kira. [isPicked] : ce qui doit être arrivé au menu quand le bot l'a refermé. */
private suspend fun Steps.pickAndFight(
    kit: BlitzKit, wanted: FakeKit, place: String, isFirst: Boolean = false, checked: BlitzKit = kit, isPicked: (KitMenu) -> Boolean
) {
    Kira.settings.playedKits = listOf(checked)
    FakeHypixel.nextWait = LONG_WAIT
    val previous = FakeHypixel.duel
    if (isFirst) startBot(BotMode.BLITZ)
    if (!expect("Blitz, ${wanted.title} : il arrive dans la salle d'attente", 45) { FakeHypixel.duel.let { it != null && it !== previous } && Bot.phase == Phase.WAITING }) return
    val duel = checkNotNull(FakeHypixel.duel)
    val lastGame = Stats.recentGames().lastOrNull()
    expect("Il prend le kit ${wanted.title}, $place", 9) { isPicked(duel.kitMenu) }
    expect("Il referme le menu", 2) { mc.currentScreen == null }
    Report.check("Il ne bouge pas tant que le menu est ouvert", duel.kitMenu.movedTicks == 0, "${duel.kitMenu.movedTicks} ticks en mouvement sur ${duel.kitMenu.openTicks}")
    expect("Il reconnaît son kit au début du combat", LONG_WAIT + 5) { duel.state == Duel.State.FIGHTING && Bot.match?.kit == kit }
    expect("Le panneau affiche ce kit", 2) { Camera.shownKit == tr("kira.kit.${kit.key}") }
    expect("La partie est notée avec son kit", 120) { Stats.recentGames().lastOrNull().let { it !== lastGame && it?.kit == kit.displayName } }
}

private const val LONG_WAIT = 10
private const val LONGER_WAIT = 16
