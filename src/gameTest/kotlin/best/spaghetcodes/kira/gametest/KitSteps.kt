package best.spaghetcodes.kira.gametest

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.bot.BlitzKit
import best.spaghetcodes.kira.bot.Bot
import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.bot.Phase
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.stats.Stats
import best.spaghetcodes.kira.utils.tr

/** Avant un duel en Blitz, il prend un des kits cochés, puis le reconnaît au début du combat. */
suspend fun Steps.blitzKits() {
    val unknown = KitMenu.titles.filter { BlitzKit.inText(it) == null }
    Report.check("Il connaît les 42 kits du menu du serveur", unknown.isEmpty() && KitMenu.titles.mapNotNull(BlitzKit::inText).toSet().size == 42, unknown)

    pickAndFight(BlitzKit.ARMORER, FakeKit.ARMORER, "sur la deuxième page", isFirst = true) { it.chosen == FakeKit.ARMORER.title }
    pickAndFight(BlitzKit.ARMORER, FakeKit.ARMORER, "déjà choisi, sans rien cliquer") { it.timesOpened > 0 && it.chosen == null }

    Kira.settings.randomBlitzKit = true
    Kira.settings.randomKits = listOf(BlitzKit.MILKMAN)
    pickAndFight(BlitzKit.MILKMAN, FakeKit.MILKMAN, "au hasard parmi les kits permis, même si un autre est coché", checked = BlitzKit.ARMORER) { it.chosen == FakeKit.MILKMAN.title }

    // En dernier : le serveur garde ce kit pour le duel suivant, qui vérifie aussi le tir à l'arc
    Kira.settings.smartBlitzKit = true
    KitMenu.losesNextClick = true
    Kira.settings.randomKits = listOf(BlitzKit.ARMORER, BlitzKit.ROGUE, BlitzKit.MILKMAN)
    pickAndFight(BlitzKit.ROGUE, FakeKit.ROGUE, "sur la première page, après un clic perdu : l'aléatoire intelligent ne l'avait pas encore testé", checked = BlitzKit.ARMORER) { it.chosen == FakeKit.ROGUE.title }
    Kira.settings.randomBlitzKit = false
    Kira.settings.smartBlitzKit = false
    Kira.settings.randomKits = BlitzKit.values().toList()

    Kira.settings.playedKits = emptyList()
    duel(BotMode.BLITZ)
    Report.check("Sans kit coché, il ne touche pas au menu", FakeHypixel.duel?.kitMenu?.timesOpened == 0)
    stopBot()
    KitMenu.reset()
}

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
    expect("Il reconnaît son kit au début du combat", LONG_WAIT + 5) { duel.state == Duel.State.FIGHTING && Bot.match?.kit == kit }
    expect("Le panneau affiche ce kit", 2) { Camera.shownKit == tr("kira.kit.${kit.key}") }
    expect("La partie est notée avec son kit", 120) { Stats.recentGames().lastOrNull().let { it !== lastGame && it?.kit == kit.displayName } }
}

private const val LONG_WAIT = 10
