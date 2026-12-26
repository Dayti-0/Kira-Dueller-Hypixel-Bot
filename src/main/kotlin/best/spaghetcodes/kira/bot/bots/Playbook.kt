package best.spaghetcodes.kira.bot.bots

import best.spaghetcodes.kira.bot.BotMode
import best.spaghetcodes.kira.bot.Match
import best.spaghetcodes.kira.bot.Strategy
import best.spaghetcodes.kira.bot.tuning.ParamSpace
import best.spaghetcodes.kira.bot.tuning.ParamValues

/** Comment jouer un mode : la stratégie, et les réglages que l'apprentissage peut lui donner. */
class Playbook(val params: ParamSpace, val create: (Match, ParamValues) -> Strategy)

private val playbooks = mapOf(
    BotMode.CLASSIC to Playbook(ClassicParams.CLASSIC, ::Classic),
    BotMode.CLASSIC_V2 to Playbook(ClassicParams.CLASSIC_V2, ::ClassicV2),
    BotMode.OP to Playbook(OpParams.OP, ::OP),
    BotMode.COMBO to Playbook(ComboParams.COMBO, ::Combo),
    BotMode.SUMO to Playbook(SumoParams.SUMO, ::Sumo),
    BotMode.BOXING to Playbook(BoxingParams.BOXING, ::Boxing),
    BotMode.BOW to Playbook(BowParams.BOW, ::BowDuel),
    BotMode.BLITZ to Playbook(BlitzParams.BLITZ, ::Blitz)
)

val BotMode.playbook: Playbook
    get() = playbooks.getValue(this)
