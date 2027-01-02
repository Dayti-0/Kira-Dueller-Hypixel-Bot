package best.spaghetcodes.kira.bot.features

import best.spaghetcodes.kira.bot.Bot
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.utils.Clock
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.entity.projectile.EntityPotion

/**
 * Suit des yeux la potion que le bot vient de jeter sur l'adversaire, pour savoir s'il peut en jeter une autre.
 *
 * Tant qu'elle vole, non. Si elle éclate près de lui, ses volutes vont dire ce qu'il a pris : le bot attend de les voir. Si elle
 * éclate loin, elle est manquée, et rien ne sert d'attendre.
 */
class FlaskWatch {

    private var readyAt = 0L
    private var isSearching = false
    private val others = HashSet<Int>()
    private var flask: EntityPotion? = null

    val isReady: Boolean
        get() = Clock.now() >= readyAt

    /** À appeler juste avant le clic : les potions déjà en l'air ne sont pas la sienne. */
    fun onAim() {
        others.clear()
        mc.theWorld.loadedEntityList.filterIsInstance<EntityPotion>().mapTo(others) { it.entityId }
        flask = null
        isSearching = true
        holdFor(AIM_MS)
    }

    /** La potion est partie pour [ticks] ticks de vol. Si le bot ne la voit jamais, il se fie à cette durée. */
    fun onThrow(ticks: Int) = holdFor(FlaskThrow.answerMs(ticks, Bot.serverDelayMs))

    /** À appeler à chaque tick. */
    fun tick(player: EntityPlayer, opponent: EntityPlayer) {
        if (isReady) isSearching = false
        if (isSearching && flask == null) flask = mc.theWorld.loadedEntityList.filterIsInstance<EntityPotion>()
            .filter { it.entityId !in others && player.getDistanceToEntity(it) <= NEAR }.minByOrNull(player::getDistanceToEntity)
        val seen = flask ?: return
        if (!seen.isDead && seen in mc.theWorld.loadedEntityList) return
        val gap = opponent.getDistance(seen.posX + seen.motionX, seen.posY + seen.motionY, seen.posZ + seen.motionZ)
        flask = null
        isSearching = false
        holdFor(if (gap <= SPLASH) SHOW_MS else 0)
    }

    private fun holdFor(ms: Long) {
        readyAt = Clock.now() + ms
    }

    private companion object {
        const val AIM_MS = 900L

        /** Une potion tout juste partie est encore près du bot. */
        const val NEAR = 4f

        /** Elle agit à quatre blocs, et le bot voit l'adversaire là où il était un instant plus tôt. */
        const val SPLASH = 4.5

        /** Le temps que le jeu montre les volutes. */
        const val SHOW_MS = 400L
    }
}
