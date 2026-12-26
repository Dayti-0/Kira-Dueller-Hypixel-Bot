package best.spaghetcodes.kira.gametest

import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.fml.common.Mod
import net.minecraftforge.fml.common.event.FMLInitializationEvent
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent
import net.minecraftforge.fml.common.event.FMLServerStartingEvent

/**
 * Un second mod, jamais livré : installé à côté de Kira dans un vrai Minecraft, il s'en sert comme un
 * joueur, remplace Hypixel, et vérifie le résultat. Voir .github/scripts/essai-en-jeu.sh.
 */
@Mod(modid = "kira-essai", name = "Essai de Kira", version = "1", dependencies = "required-after:kira", clientSideOnly = true)
class GameTest {

    /** Le jeu prépare les modèles des objets avant `init`. */
    @Mod.EventHandler
    @Suppress("UNUSED_PARAMETER")
    fun preInit(event: FMLPreInitializationEvent) = MinecraftForge.EVENT_BUS.register(SwordProbe)

    @Mod.EventHandler
    @Suppress("UNUSED_PARAMETER")
    fun init(event: FMLInitializationEvent) {
        FakeHypixel.registerWorlds()
        listOf(FakeHypixel, Camera, SwordStudio, Scenario).forEach(MinecraftForge.EVENT_BUS::register)
    }

    @Mod.EventHandler
    fun onServerStarting(event: FMLServerStartingEvent) = FakeHypixel.registerCommands(event)
}
