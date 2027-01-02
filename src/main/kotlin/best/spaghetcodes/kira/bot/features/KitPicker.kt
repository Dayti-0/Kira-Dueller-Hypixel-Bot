package best.spaghetcodes.kira.bot.features

import best.spaghetcodes.kira.bot.BlitzKit
import best.spaghetcodes.kira.bot.Script
import best.spaghetcodes.kira.bot.ScriptScope
import best.spaghetcodes.kira.bot.pause
import best.spaghetcodes.kira.bot.player.Inventory
import best.spaghetcodes.kira.bot.player.LobbyMovement
import best.spaghetcodes.kira.bot.player.Mouse
import best.spaghetcodes.kira.bot.waitUntil
import best.spaghetcodes.kira.core.KiraLog
import best.spaghetcodes.kira.core.mc
import best.spaghetcodes.kira.utils.Tasks
import net.minecraft.client.gui.inventory.GuiChest
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemMonsterPlacer
import net.minecraft.item.ItemPotion
import net.minecraft.item.ItemStack
import kotlin.math.hypot

/**
 * Prend un kit de Blitz dans la salle d'attente, comme un joueur : il s'arrête, clique avec l'objet qui ouvre le menu des
 * kits, puis clique sur le kit.
 *
 * Le menu a deux pages de 21 kits, mais leur place peut changer : le bot cherche le kit par son nom. S'il ne trouve pas l'objet ou le kit, il
 * écrit dans le journal ce qu'il a vu, et joue avec le kit que le serveur lui donne.
 *
 * @param onDone appelé quand le menu est refermé, pour se remettre à marcher
 */
class KitPicker(private val onDone: () -> Unit) {

    private val gesture = Script(Tasks.session)

    /** Une seule fois par salle. */
    private var isRoomDone = false

    /** Kits que le serveur n'a pas donnés malgré le clic, et combien de fois. */
    private val refusals = HashMap<BlitzKit, Int>()

    /** Le kit sur lequel le bot a cliqué dans cette salle. */
    var picked: BlitzKit? = null
        private set

    /** Vrai quand le menu est ouvert, ou sur le point de l'être : le bot ne doit pas marcher. */
    var isBusy = false
        private set

    /** Le joueur vient d'arriver dans une salle. [order] donne les kits à prendre, du meilleur choix au moins bon. */
    fun start(order: () -> List<BlitzKit>) {
        if (isRoomDone) return
        val kits = order().filter { (refusals[it] ?: 0) < MAX_REFUSALS }
        if (kits.isEmpty()) return
        isRoomDone = true
        gesture.run {
            pause(600..1100)
            if (menu != null || waitUntil(ITEM_TIMEOUT_MS) { menu != null || mc.currentScreen == null && selector() >= 0 }) {
                LobbyMovement.stop()
                isBusy = true
                // Lancé en plein saut, il glisserait encore derrière le menu
                if (menu == null) waitUntil(STAND_TIMEOUT_MS) { isStill() }
                if (menu != null || openMenu()) pick(kits) else KiraLog.warn("Le menu des kits ne s'ouvre pas")
                finish()
                onDone()
            } else {
                KiraLog.warn("Pas d'objet pour choisir un kit dans la barre : ${describe(hotbar())}")
            }
        }
    }

    /** Le combat commence, ou le bot s'arrête : le menu ne doit pas rester à l'écran. */
    fun cancel() {
        gesture.cancel()
        finish()
    }

    /** Le joueur a changé de monde. */
    fun onRoomLeft() {
        cancel()
        isRoomDone = false
        picked = null
    }

    /** [kit] est celui que le bot a vraiment. */
    fun onRecognized(kit: BlitzKit) {
        val wanted = picked ?: return
        if (kit == wanted) refusals -= wanted else refusals[wanted] = (refusals[wanted] ?: 0) + 1
        if (refusals[wanted] == MAX_REFUSALS) KiraLog.warn("Le serveur ne donne pas le kit ${wanted.displayName} : il ne sera plus demandé")
    }

    private fun finish() {
        if (isBusy && menu != null) mc.thePlayer?.closeScreen()
        isBusy = false
    }

    private fun isStill(): Boolean = mc.thePlayer?.let { it.onGround && hypot(it.motionX, it.motionZ) < STILL_SPEED } == true

    private suspend fun ScriptScope.openMenu(): Boolean {
        repeat(MAX_TRIES) {
            Inventory.selectSlot(selector())
            pause(120..220)
            if (menu == null) Mouse.rightClick(CLICK_MS)
            if (waitUntil(OPEN_TIMEOUT_MS) { menu != null }) {
                Mouse.releaseRight()
                return true
            }
        }
        return false
    }

    private suspend fun ScriptScope.pick(kits: List<BlitzKit>) {
        val seen = ArrayList<ItemStack>()
        repeat(MAX_PAGES) {
            // La fenêtre s'ouvre vide, et ses objets arrivent juste après
            waitUntil(FILL_TIMEOUT_MS) { offers().isNotEmpty() }
            pause(300..600)
            val offers = offers()
            // Déjà choisi avant : le menu le dit, et cliquer dessus ne changerait rien
            val current = offers.values.map { it.displayName }.firstOrNull { SELECTED.containsMatchIn(BlitzKit.simplify(it)) }?.let(BlitzKit::inText)
            if (current == kits.first()) {
                picked = current
                return KiraLog.info("Kit déjà choisi : ${current.displayName}")
            }
            val next = offers.entries.firstOrNull { (_, stack) -> NEXT_PAGE.containsMatchIn(BlitzKit.simplify(stack.displayName)) }?.key
            // Le premier choix est peut-être sur une autre page
            for (kit in if (next == null) kits else kits.take(1)) {
                val slot = offers.entries.firstOrNull { (_, stack) -> BlitzKit.inText(stack.displayName) == kit && !isLocked(stack) }?.key ?: continue
                click(slot)
                picked = kit
                KiraLog.info("Kit demandé : ${kit.displayName}")
                waitUntil(CLOSE_TIMEOUT_MS) { menu == null }
                return
            }
            seen += offers.values
            if (next == null) return KiraLog.warn("Aucun des kits choisis dans le menu : ${describe(seen)}")
            click(next)
            pause(250..400)
        }
    }

    private fun click(slot: Int) {
        val player = mc.thePlayer ?: return
        mc.playerController.windowClick(menu?.windowId ?: return, slot, 0, 0, player)
    }

    private val menu get() = (mc.currentScreen as? GuiChest)?.inventorySlots

    /** Ce que propose le menu : la case et l'objet. L'inventaire du joueur, qui suit, ne compte pas. */
    private fun offers(): Map<Int, ItemStack> {
        val slots = menu?.inventorySlots.orEmpty()
        return (0 until slots.size - PLAYER_SLOTS).mapNotNull { i -> slots[i].stack?.let { i to it } }.toMap()
    }

    private fun isLocked(stack: ItemStack): Boolean =
        stack.getTooltip(mc.thePlayer, false).drop(1).any { LOCKED.containsMatchIn(" ${BlitzKit.simplify(it)} ") }

    /** L'objet qui ouvre le menu des kits, ou -1. Celui qui range les objets d'un kit lui ressemble. */
    private fun selector(): Int {
        val slots = Inventory.HOTBAR.filter { slot -> named(slot)?.let { SELECTOR.containsMatchIn(it) } == true }
        return slots.firstOrNull { !EDITOR.containsMatchIn(named(it)!!) } ?: slots.firstOrNull() ?: -1
    }

    private fun named(slot: Int): String? = mc.thePlayer?.inventory?.getStackInSlot(slot)?.let { BlitzKit.simplify(it.displayName) }

    private fun hotbar(): List<ItemStack> = Inventory.HOTBAR.mapNotNull { mc.thePlayer?.inventory?.getStackInSlot(it) }

    private fun describe(items: List<ItemStack>) = items.joinToString { "« ${it.displayName.replace(COLOR, "")} »" }.ifEmpty { "rien" }

    companion object {
        private val SELECTOR = Regex("\\bkits?\\b")
        private val EDITOR = Regex("\\b(edit|editor|layout|editeur|disposition|modifier)\\b")
        private val NEXT_PAGE = Regex("\\b(next|prochaine?|suivante?)\\b")

        /** « Sélectionné actuellement - Pêcheur », et « Pêcheur - SELECTIONNE » sur le kit lui-même. */
        private val SELECTED = Regex("\\b(selected|selectionnee?)\\b")
        private val LOCKED = Regex("\\b(locked|unlock|verrouille|debloquer|pas debloque)\\b")
        private val COLOR = Regex("§.")

        private const val ITEM_TIMEOUT_MS = 4000
        private const val STAND_TIMEOUT_MS = 1500
        private const val OPEN_TIMEOUT_MS = 900
        private const val FILL_TIMEOUT_MS = 1000
        private const val CLOSE_TIMEOUT_MS = 500

        /** En blocs par tick. */
        private const val STILL_SPEED = 0.01
        private const val CLICK_MS = 100
        private const val MAX_TRIES = 3
        private const val MAX_PAGES = 5
        private const val MAX_REFUSALS = 2

        /** Cases de l'inventaire du joueur, montrées sous celles du menu. */
        private const val PLAYER_SLOTS = 36

        /** Tous les objets et l'armure du joueur, écrits comme dans [BlitzKit]. */
        fun itemsOf(player: EntityPlayer): Set<String> =
            (player.inventory.mainInventory.asList() + player.inventory.armorInventory).filterNotNull().flatMapTo(HashSet(), ::itemKeys)

        /** Son armure seule : c'est tout ce qu'on voit d'un adversaire, avec l'objet qu'il a en main. */
        fun armorOf(player: EntityPlayer): Set<String> =
            player.inventory.armorInventory.filterNotNull().flatMapTo(HashSet(), ::itemKeys)

        /**
         * Le nom interne d'un objet, sans « item. » ni « tile. ». Celui d'une potion est suivi de son effet, et celui d'un
         * œuf du monstre qui en sort.
         */
        private fun itemKeys(stack: ItemStack): List<String> = when (val item = stack.item) {
            is ItemPotion -> item.getEffects(stack).orEmpty().map { "potion:${it.potionID}" }
            is ItemMonsterPlacer -> listOf("egg:${stack.metadata}")
            else -> listOf(stack.unlocalizedName.split(".").getOrElse(1) { "" })
        }
    }
}
