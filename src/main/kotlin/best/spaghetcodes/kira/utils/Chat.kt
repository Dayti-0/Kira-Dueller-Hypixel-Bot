package best.spaghetcodes.kira.utils

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.core.mc
import net.minecraft.client.resources.I18n
import net.minecraft.util.ChatComponentText
import net.minecraft.util.EnumChatFormatting

object Chat {

    private val PREFIX = "${EnumChatFormatting.DARK_GRAY}[${EnumChatFormatting.RED}Kira${EnumChatFormatting.DARK_GRAY}] "

    /** Envoie un message ou une commande au serveur, comme si le joueur l'avait tapé. */
    fun send(message: String) {
        mc.thePlayer?.sendChatMessage(message)
    }

    /**
     * Affiche un texte du fichier de langue, visible seulement par le joueur.
     *
     * L'option « Désactiver les messages du chat » le masque, sauf si [always] est vrai : c'est le
     * cas des réponses à une commande ou à une touche.
     */
    fun info(key: String, vararg args: Any, always: Boolean = false) =
        show(EnumChatFormatting.GRAY, tr(key, *args), always)

    fun warn(key: String, vararg args: Any, always: Boolean = false) =
        show(EnumChatFormatting.YELLOW, tr(key, *args), always)

    private fun show(color: EnumChatFormatting, text: String, always: Boolean) {
        if (!always && Kira.settings.disableChatMessages) return
        mc.thePlayer?.addChatMessage(ChatComponentText("$PREFIX$color$text"))
    }
}

/** Texte traduit dans la langue du jeu. */
fun tr(key: String, vararg args: Any): String = I18n.format(key, *args)
