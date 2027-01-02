package best.spaghetcodes.kira.bot.player

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.utils.WorldUtils
import net.minecraft.client.gui.inventory.GuiContainer
import net.minecraft.entity.player.EntityPlayer

/** Fait courir et sauter le joueur au hasard dans la salle d'attente, avec [Stroll]. */
object LobbyMovement {

    private var stroll: Stroll? = null
    private var kind: LobbyWalk? = null

    fun start(wanted: LobbyWalk) {
        if (!Kira.settings.lobbyMovement || wanted == kind) return
        stop()
        kind = wanted
        stroll = Stroll(wanted)
    }

    fun stop() {
        if (stroll == null) return
        stroll = null
        kind = null
        Movement.clearAll()
    }

    /** Un menu du serveur ou l'inventaire est à l'écran : un joueur ne pourrait alors ni marcher, ni tourner la tête. */
    private val isMenuOpen: Boolean
        get() = mc.currentScreen is GuiContainer

    /**
     * S'arrête net dès qu'un menu s'ouvre, que ce soit le bot, le joueur ou le serveur qui l'ait ouvert, et repart quand
     * il se ferme. À appeler au début de chaque tick, avant que le jeu ne lise les touches.
     */
    fun pauseBehindMenu() {
        val kind = kind ?: return
        if (!isMenuOpen) return
        Movement.clearAll()
        // Le virage en cours ne vaut plus rien à l'arrêt
        stroll = Stroll(kind)
    }

    /** Appelé une fois par tick. */
    fun tick(player: EntityPlayer) {
        val stroll = stroll ?: return
        val kind = kind ?: return
        if (!Kira.settings.lobbyMovement) return stop()
        if (isMenuOpen) return

        // Rien n'arrête un joueur éliminé, qui vole ; et de l'eau, il faut sortir
        val isFlying = player.capabilities.isFlying
        val floor = if (isFlying || player.isInWater) Floor { _, _, from -> from } else columns(player, kind)
        val step = stroll.next(Walk(player, WorldUtils.groundBelow(player)), player.rotationPitch, floor)

        player.rotationYaw += step.turn
        player.rotationPitch += step.nod
        Movement.startSprinting()
        if (step.input.forward > 0) Movement.startForward() else Movement.stopForward()
        if (step.input.left > 0) Movement.startLeft() else Movement.stopLeft()
        if (step.input.left < 0) Movement.startRight() else Movement.stopRight()
        // En vol, sauter ferait monter
        if (step.input.jumps && !isFlying) Movement.startJumping() else Movement.stopJumping()
    }

    /** Le terrain autour du joueur. Chaque colonne n'est lue qu'une fois : les chemins essayés passent souvent au même endroit. */
    private fun columns(player: EntityPlayer, kind: LobbyWalk): Floor {
        val heights = HashMap<Triple<Int, Int, Double>, Double>()
        return Floor { x, z, from ->
            heights.getOrPut(Triple(x, z, from)) {
                WorldUtils.floorAt(player, x, z, from, kind.maxClimb, kind.maxDrop) ?: Double.NaN
            }.takeUnless { it.isNaN() }
        }
    }
}
