package best.spaghetcodes.kira.bot.features

import best.spaghetcodes.kira.bot.Script
import best.spaghetcodes.kira.bot.ScriptScope
import best.spaghetcodes.kira.bot.pause
import best.spaghetcodes.kira.bot.player.Aim
import best.spaghetcodes.kira.bot.player.Inventory
import best.spaghetcodes.kira.bot.player.Mouse
import best.spaghetcodes.kira.bot.player.Movement
import best.spaghetcodes.kira.bot.waitUntil
import best.spaghetcodes.kira.core.KiraLog
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.monitor.DuelRecorder
import best.spaghetcodes.kira.utils.Clock
import net.minecraft.client.gui.inventory.GuiScreenHorseInventory
import net.minecraft.entity.passive.EntityHorse
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Items
import net.minecraft.item.ItemBow
import net.minecraft.item.ItemMonsterPlacer
import net.minecraft.util.MathHelper
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * L'âne du Dompteur d'ânes : le bot le fait apparaître dès le départ, le selle, et va dessus à la rencontre de l'adversaire.
 *
 * Il en descend juste avant le contact. En selle, aucun coup ne le repousse, mais il ne peut plus reculer pour éviter le
 * suivant, et c'est le serveur qui fait avancer la bête, avec tout le retard de la connexion. Dans le simulateur, se battre
 * dessus ne gagne que 2 à 10 % des duels, contre 24 à 56 % à pied.
 *
 * Le bot ne monte qu'une bête déjà apprivoisée. Une bête sauvage mange d'abord les 32 blés du kit puis jette son cavalier
 * par terre : il y faudrait huit secondes, et l'adversaire arrive avant.
 */
class Mount {

    private val gesture = Script()
    private var steed: EntityHorse? = null
    private var isTried = false
    private var lookYaw: Float? = null
    private var lookPitch = 0f

    /** Le bot prépare sa bête ou en descend : il ne doit rien faire d'autre. */
    val isBusy: Boolean
        get() = gesture.isRunning

    /** Le bot est en selle, et la bête lui obéit. */
    val isRiding: Boolean
        get() = (mc.thePlayer?.ridingEntity as? EntityHorse)?.isHorseSaddled == true

    /** Vrai si la bête est encore dans son œuf, et que le bot a le temps de s'en occuper. Un seul essai par duel. */
    fun isWanted(distance: Float): Boolean = !isTried && distance >= START_DISTANCE && eggSlot() >= 0

    /** Vrai s'il faut descendre : l'adversaire arrive, ou va tirer, et une bête n'esquive pas les flèches. */
    fun isOver(opponent: EntityPlayer, distance: Float): Boolean =
        isRiding && (distance < LEAVE_DISTANCE || distance < BOW_DISTANCE && opponent.heldItem?.item is ItemBow)

    /** [distance] : celle de l'adversaire, très grande tant qu'il n'est pas visible. */
    fun start(distance: () -> Float) = gesture.run {
        isTried = true
        Mouse.stopClicking()
        Mouse.releaseRight()
        Movement.clearAll()
        val deadline = Clock.now() + MAX_MS
        if (hatch()) while (!isRiding && Clock.now() < deadline && distance() > LEAVE_DISTANCE) if (!advance()) break
        // Pour relire le duel : certains serveurs donnent la bête toute prête, d'autres non
        DuelRecorder.note(if (isRiding) "en-selle" else "sans-monture")
        KiraLog.info("${if (isRiding) "En selle" else "Pas de monture"} : ${describe()}")
        stop()
    }

    fun leave() = gesture.run {
        Movement.startSneaking()
        waitUntil(CLIMB_MS) { mc.thePlayer?.ridingEntity == null }
        Movement.stopSneaking()
    }

    /** À appeler à chaque passage. Tant que l'adversaire n'est pas visible, [Aim] ne tourne pas la tête. */
    fun tick(player: EntityPlayer, seesOpponent: Boolean) {
        if (lookYaw == null) return
        steed?.takeIf { player.ridingEntity == null }?.let { lookAt(player, it) }
        val yaw = lookYaw ?: return
        Aim.heldYaw = yaw
        Aim.heldPitch = lookPitch
        if (seesOpponent) return
        player.rotationYaw += MathHelper.wrapAngleTo180_float(yaw - player.rotationYaw).coerceIn(-TURN, TURN)
        player.rotationPitch += (lookPitch - player.rotationPitch).coerceIn(-TURN, TURN)
    }

    /** Rend le regard et les touches. À appeler aussi quand le combat s'arrête : la fenêtre de la selle resterait ouverte. */
    fun stop() {
        gesture.cancel()
        if (window() != null) mc.thePlayer?.closeScreen()
        lookYaw = null
        Aim.heldYaw = null
        Aim.heldPitch = null
        Inventory.select("sword")
        Movement.stopSneaking()
        Movement.startForward()
        Movement.startSprinting()
    }

    private fun describe(): String =
        steed?.let { "bête ${if (it.isTame) "apprivoisée" else "sauvage"}, ${if (it.isHorseSaddled) "sellée" else "sans selle"}" } ?: "aucune bête n'est apparue"

    // --- Étapes

    /** Fait apparaître la bête juste devant lui. */
    private suspend fun ScriptScope.hatch(): Boolean {
        val player = mc.thePlayer ?: return false
        val known = herd(player).toSet()
        lookYaw = player.rotationYaw
        lookPitch = EGG_PITCH
        Inventory.selectSlot(eggSlot())
        waitUntil(AIM_MS) { player.prevRotationPitch >= EGG_PITCH - TOLERANCE }
        Inventory.selectSlot(eggSlot())
        Mouse.rightTap()
        waitUntil(HATCH_MS) { herd(player).any { it !in known } }
        steed = herd(player).filter { it !in known }.minByOrNull(player::getDistanceToEntity)
        // Ce que le serveur en dit arrive avec elle, mais parfois un peu après
        return waitUntil(TAME_MS) { steed?.isTame == true }
    }

    /** La prochaine étape : mettre la selle, puis monter. Faux si la bête ne pourra pas servir. */
    private suspend fun ScriptScope.advance(): Boolean {
        val player = mc.thePlayer ?: return false
        val steed = steed?.takeIf { it.isEntityAlive } ?: return false
        val needsSaddle = !steed.isHorseSaddled
        val slot = if (needsSaddle) Inventory.find { it.item === Items.saddle } else -1
        if (needsSaddle && slot < 0) return false
        if (needsSaddle) Inventory.selectSlot(slot) else Inventory.select("sword")
        lookAt(player, steed)
        // La touche ne sert que de loin : sinon il pousserait la bête devant lui
        if (player.getDistanceToEntity(steed) > ARM) Movement.startForward() else Movement.stopForward()
        if (!waitUntil(REACH_MS) { mc.objectMouseOver?.entityHit === steed }) return true
        Mouse.rightTap()
        if (needsSaddle) saddle(player, steed) else waitUntil(CLIMB_MS) { player.ridingEntity != null }
        return true
    }

    /** Un clic avec la selle ouvre la fenêtre de la bête : le bot l'y met, comme un joueur. */
    private suspend fun ScriptScope.saddle(player: EntityPlayer, steed: EntityHorse) {
        Movement.stopForward()
        if (!waitUntil(WINDOW_MS) { saddleInWindow() != null }) return
        pause(90..140)
        val window = window() ?: return
        mc.playerController.windowClick(window.windowId, saddleInWindow() ?: return, 0, SHIFT_CLICK, player)
        pause(90..140)
        player.closeScreen()
        waitUntil(WINDOW_MS) { steed.isHorseSaddled }
    }

    private fun window() = (mc.currentScreen as? GuiScreenHorseInventory)?.inventorySlots

    /** Case de la selle dans cette fenêtre, sans compter la première, où elle doit aller. */
    private fun saddleInWindow(): Int? = window()?.inventorySlots?.let { slots -> (1 until slots.size).firstOrNull { slots[it].stack?.item === Items.saddle } }

    private fun lookAt(player: EntityPlayer, steed: EntityHorse) {
        val dx = steed.posX - player.posX
        val dz = steed.posZ - player.posZ
        lookYaw = Math.toDegrees(atan2(dz, dx)).toFloat() - 90f
        lookPitch = -Math.toDegrees(atan2(steed.posY + BACK - player.posY - player.eyeHeight, hypot(dx, dz))).toFloat()
    }

    private fun herd(player: EntityPlayer): List<EntityHorse> =
        mc.theWorld?.loadedEntityList.orEmpty().filterIsInstance<EntityHorse>().filter { player.getDistanceToEntity(it) <= NEARBY }

    private fun eggSlot(): Int = Inventory.find { it.item is ItemMonsterPlacer }

    private companion object {
        /** De plus près, l'adversaire serait là avant la fin. */
        const val START_DISTANCE = 30f

        /** Descendre plus près laisse à l'adversaire le premier coup. */
        const val LEAVE_DISTANCE = 13f
        const val BOW_DISTANCE = 40f
        const val MAX_MS = 4000L

        const val NEARBY = 8f
        const val EGG_PITCH = 45f
        const val TOLERANCE = 6f

        /** En degrés par demi-tick. */
        const val TURN = 20f

        /** Hauteur visée sur la bête, et distance d'où la main l'atteint. */
        const val BACK = 1.0
        const val ARM = 2.4f

        const val AIM_MS = 400
        const val HATCH_MS = 1200
        const val TAME_MS = 200
        const val REACH_MS = 400
        const val CLIMB_MS = 700
        const val WINDOW_MS = 800

        /** Le clic qui range la case dans l'autre partie de la fenêtre. */
        const val SHIFT_CLICK = 1
    }
}
