package best.spaghetcodes.kira.gametest

import best.spaghetcodes.kira.BuildInfo
import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.utils.tr
import net.minecraft.client.gui.GuiScreen
import java.io.File

suspend fun Steps.menu() {
    val mirror = MenuMirror()
    val settings = Kira.settings

    say("/kira")
    expect("La commande /kira ouvre le menu", 5) { Camera.menuPage != null }
    pause(800)

    for (page in listOf("combat", "automation", "display", "stats", "learning", "diagnostic", "home")) {
        mirror.click(Camera.menuPage ?: "home", tr("kira.page.$page"))
        expect("Un clic ouvre la page « ${tr("kira.page.$page")} »", 5) { Camera.menuPage == page }
        pause(600)
        compare("menu-$page")
    }

    mirror.click("home", tr("kira.page.combat"))
    pause(400)
    val wasOn = settings.kiraHit
    mirror.click("combat", tr("kira.setting.kiraHit"))
    expect("Un clic change un interrupteur", 5) { settings.kiraHit != wasOn }
    mirror.click("combat", tr("kira.setting.kiraHit"))
    expect("Un second clic le remet", 5) { settings.kiraHit == wasOn }

    for (speed in listOf(23, 14)) {
        mirror.click("combat", "${settings.lookSpeedHorizontal}°")
        pause(200)
        RealInput.type("$speed")
        RealInput.press("Return")
        expect("Une valeur se tape au clavier", 5) { settings.lookSpeedHorizontal == speed }
        expect("Elle est écrite dans kira.toml", 5) { "horizontal_look_speed = $speed" in File(Kira.folder, "kira.toml").readText() }
    }

    RealInput.press("Escape")
    expect("Échap ferme le menu", 5) { mc.currentScreen == null }
    RealInput.press("Shift_R")
    expect("La touche Maj droite ouvre le menu", 5) { Camera.menuPage != null }
    RealInput.press("Shift_R")
    expect("La même touche le referme", 5) { mc.currentScreen == null }
    noErrors("pendant l'utilisation du menu")
}

suspend fun Steps.hud() {
    compare("affichage-en-jeu")
    say("/kira hud")
    expect("/kira hud ouvre l'éditeur de l'affichage", 5) { Camera.isEditingHud }
    pause(500)
    compare("editeur-affichage")
    RealInput.press("Escape")
    expect("Échap ferme l'éditeur", 5) { mc.currentScreen == null }
}

suspend fun Steps.commands() {
    say("/kira mode sumo")
    expect("/kira mode sumo choisit le mode", 5) { Kira.settings.mode == BotMode.SUMO }
    say("/kira rapport")
    expect("/kira rapport copie de quoi décrire un problème", 5) { "Kira ${BuildInfo.VERSION}" in GuiScreen.getClipboardString() }
    noErrors("pendant les commandes")
}

private suspend fun Steps.compare(name: String) {
    Camera.compared = name
    expect("Image « $name » prise", 10) { Camera.compared == null }
}
