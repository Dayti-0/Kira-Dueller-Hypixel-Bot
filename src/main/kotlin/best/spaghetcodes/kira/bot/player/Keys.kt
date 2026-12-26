package best.spaghetcodes.kira.bot.player

import best.spaghetcodes.kira.core.mc
import net.minecraft.client.settings.GameSettings
import net.minecraft.client.settings.KeyBinding

/** Les touches du jeu que le bot sait enfoncer. */
enum class Key(private val find: (GameSettings) -> KeyBinding) {
    FORWARD({ it.keyBindForward }),
    BACK({ it.keyBindBack }),
    LEFT({ it.keyBindLeft }),
    RIGHT({ it.keyBindRight }),
    JUMP({ it.keyBindJump }),
    SPRINT({ it.keyBindSprint }),
    SNEAK({ it.keyBindSneak }),
    ATTACK({ it.keyBindAttack }),
    USE({ it.keyBindUseItem });

    val binding: KeyBinding
        get() = find(mc.gameSettings)

    val code: Int
        get() = binding.keyCode

    /** Une touche sans attribution ne peut pas être enfoncée : la page « Diagnostic » le signale. */
    val isAssigned: Boolean
        get() = code != 0
}

/**
 * Les touches tenues par le bot.
 *
 * Le code de la touche est retenu au moment de l'appui. On relâche donc toujours la bonne, même si
 * les commandes ont été changées entre-temps, et jamais celles que tient le joueur.
 */
object Keys {

    private val heldCodes = IntArray(Key.values().size)
    private val held = BooleanArray(Key.values().size)

    /** Faux quand le bot est arrêté : plus rien ne peut être enfoncé, et tout est relâché. */
    var enabled = false
        set(value) {
            field = value
            if (!value) releaseAll()
        }

    fun isHeld(key: Key): Boolean = held[key.ordinal]

    fun press(key: Key) {
        if (!enabled) return
        val i = key.ordinal
        if (!held[i]) {
            held[i] = true
            heldCodes[i] = key.code
        }
        KeyBinding.setKeyBindState(heldCodes[i], true)
    }

    fun release(key: Key) {
        val i = key.ordinal
        if (!held[i]) return
        held[i] = false
        KeyBinding.setKeyBindState(heldCodes[i], false)
    }

    fun releaseAll() = Key.values().forEach(::release)

    /** Minecraft relâche toutes les touches quand un menu s'ouvre : on remet celles du bot. */
    fun reapply() {
        for (i in held.indices) if (held[i]) KeyBinding.setKeyBindState(heldCodes[i], true)
    }
}
