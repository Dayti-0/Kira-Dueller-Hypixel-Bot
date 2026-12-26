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

    /** Touches qu'un réflexe tient à l'inverse de ce que veut la stratégie. */
    private val forced = BooleanArray(Key.values().size)

    /** Faux quand le bot est arrêté : plus rien ne peut être enfoncé, et tout est relâché. */
    var enabled = false
        set(value) {
            field = value
            if (!value) releaseAll()
        }

    /** Vrai si la stratégie tient cette touche. */
    fun isHeld(key: Key): Boolean = held[key.ordinal]

    /** Vrai si le bot enfonce cette touche dans le jeu, par la stratégie ou par un réflexe. */
    fun isDown(key: Key): Boolean = held[key.ordinal] != forced[key.ordinal]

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

    /**
     * Enfonce ou relâche une touche à la place de la stratégie, qui garde les siennes sans le savoir. Ne dure
     * que jusqu'au prochain [reapply].
     */
    fun force(key: Key, isDown: Boolean) {
        val i = key.ordinal
        if (!enabled || isDown == held[i]) return
        if (isDown) heldCodes[i] = key.code
        forced[i] = true
        KeyBinding.setKeyBindState(heldCodes[i], isDown)
    }

    fun releaseAll() {
        Key.values().forEach(::release)
        reapply()
    }

    /**
     * Remet les touches comme la stratégie les veut : un réflexe a pu en changer, et Minecraft les relâche
     * toutes quand un menu s'ouvre.
     */
    fun reapply() {
        for (i in held.indices) {
            if (held[i] || forced[i]) KeyBinding.setKeyBindState(heldCodes[i], held[i])
            forced[i] = false
        }
    }
}
