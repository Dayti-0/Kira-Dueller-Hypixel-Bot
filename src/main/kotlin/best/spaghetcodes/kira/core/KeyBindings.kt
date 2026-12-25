package best.spaghetcodes.kira.core

import best.spaghetcodes.kira.bot.Bot
import best.spaghetcodes.kira.gui.Screens
import net.minecraft.client.settings.KeyBinding
import net.minecraftforge.fml.client.registry.ClientRegistry
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent
import net.minecraftforge.fml.common.gameevent.TickEvent
import org.lwjgl.input.Keyboard

/** Les deux raccourcis du mod, modifiables dans les commandes de Minecraft. */
object KeyBindings {

    // Ces identifiants servent de clé dans options.txt : les changer ferait perdre les touches choisies
    private const val CATEGORY = "category.duck"
    val toggleBot = KeyBinding("duck.toggleBot", Keyboard.KEY_SEMICOLON, CATEGORY)
    val openMenu = KeyBinding("duck.configGui", Keyboard.KEY_RSHIFT, CATEGORY)

    fun register() {
        ClientRegistry.registerKeyBinding(toggleBot)
        ClientRegistry.registerKeyBinding(openMenu)
    }

    @SubscribeEvent
    fun onTick(event: TickEvent.ClientTickEvent) {
        if (event.phase != TickEvent.Phase.END) return
        if (toggleBot.isPressed) Bot.toggle()
        if (openMenu.isPressed) Screens.openMenu()
    }
}
