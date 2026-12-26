package best.spaghetcodes.kira.gui

import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.gui.render.Icon

/** Symbole de chaque mode. */
val BotMode.icon: Icon
    get() = when (this) {
        BotMode.CLASSIC -> Icon.SWORD
        BotMode.CLASSIC_V2 -> Icon.STRATEGY
        BotMode.OP -> Icon.LIGHTNING
        BotMode.COMBO -> Icon.FLAME
        BotMode.SUMO -> Icon.FIST
        BotMode.BOXING -> Icon.BOXING_GLOVE
        BotMode.BOW -> Icon.TARGET
        BotMode.BLITZ -> Icon.FLASK
    }
