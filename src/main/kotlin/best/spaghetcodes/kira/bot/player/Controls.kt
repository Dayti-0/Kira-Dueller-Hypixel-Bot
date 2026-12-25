package best.spaghetcodes.kira.bot.player

import best.spaghetcodes.kira.utils.Tasks

object Controls {

    /** Arrête net tout ce que fait le bot : gestes prévus, clics, visée et touches tenues. */
    fun stopAll() {
        Tasks.match.clear()
        LobbyMovement.stop()
        Movement.stopRandomStrafe()
        Mouse.stopClicking()
        Mouse.releaseRight()
        Aim.reset()
        Keys.releaseAll()
    }
}
