package simulateur

import best.spaghetcodes.kira.bot.Bot
import best.spaghetcodes.kira.events.PacketBridge
import best.spaghetcodes.kira.utils.Tasks
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.inventory.GuiInventory
import net.minecraft.client.multiplayer.PlayerControllerMP
import net.minecraft.client.multiplayer.WorldClient
import net.minecraft.client.network.NetHandlerPlayClient
import net.minecraft.client.renderer.EntityRenderer
import net.minecraft.entity.Entity
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemStack
import net.minecraft.util.ChatComponentText
import net.minecraft.util.MovingObjectPosition
import net.minecraftforge.client.event.ClientChatReceivedEvent
import net.minecraftforge.event.entity.EntityJoinWorldEvent
import net.minecraftforge.event.entity.player.AttackEntityEvent
import net.minecraftforge.fml.common.gameevent.TickEvent

/** L'écran de Kira : le vrai bot y lit le jeu et appuie sur les touches, comme dans Minecraft. */
class KiraClient(server: Server, self: ServerPlayer, world: WorldClient) : Client(server, self, world) {

    private val mc = Minecraft.getMinecraft()
    private var headYaw = self.yaw

    init {
        mc.entityRenderer = EntityRenderer(::look)
        mc.theWorld = world
        mc.thePlayer = me
        me.sendQueue = connection
        mc.playerController = object : PlayerControllerMP() {
            override fun attackEntity(player: EntityPlayer, target: Entity) {
                Bot.onAttack(AttackEntityEvent(player, target))
                strike(isHim = target === him)
            }
            override fun onStoppedUsingItem(player: EntityPlayer) = letGo()
            override fun windowClick(window: Int, slot: Int, button: Int, mode: Int, player: EntityPlayer): ItemStack? {
                if (mode == SWAP) swapSlots(slot, button) else if (window != 0) send { saddles(self) }
                return null
            }
        }
    }

    fun say(text: String) = Bot.onChat(ClientChatReceivedEvent(0, ChatComponentText(text)))

    fun leave() = Bot.onJoinWorld(EntityJoinWorldEvent(me))

    override fun hurt(who: ServerPlayer) {
        super.hurt(who)
        val id = if (who === self) me.entityId else him.entityId
        Tasks.client.post { PacketBridge.hurt(id) }
    }

    override fun tick() {
        look(LAST_FRAME)
        Bot.onClientTick(TickEvent.ClientTickEvent(TickEvent.Phase.START))
        headYaw = me.rotationYaw
        val keys = mc.gameSettings
        if (keys.keyBindInventory.isPressed) mc.currentScreen = GuiInventory(me)
        while (keys.keyBindUseItem.isPressed) if (!me.isUsingItem) rightClick()
        dig(keys.keyBindAttack.isKeyDown)
        play(keys.keyBindUseItem.isKeyDown, keys.keyBindSprint.isKeyDown) {
            moveForward = (if (keys.keyBindForward.isKeyDown) 1f else 0f) - (if (keys.keyBindBack.isKeyDown) 1f else 0f)
            moveStrafe = (if (keys.keyBindLeft.isKeyDown) 1f else 0f) - (if (keys.keyBindRight.isKeyDown) 1f else 0f)
            jump = keys.keyBindJump.isKeyDown
            sneak = keys.keyBindSneak.isKeyDown
            if (sneak) { moveForward *= 0.3f; moveStrafe *= 0.3f }
        }
        Bot.onClientTick(TickEvent.ClientTickEvent(TickEvent.Phase.END))
    }

    /** Le jeu cherche ce que Kira vise avec le côté où sa tête était tournée au dernier mouvement, et la hauteur de son regard actuel. */
    private fun look(partial: Float) {
        val yaw = me.rotationYaw
        me.rotationYaw = headYaw
        mc.objectMouseOver = lookedAt(me, him, partial, donkey)
        me.rotationYaw = yaw
    }

    /** Entre deux ticks, le jeu affiche plusieurs images : les gestes du bot avancent à chacune. */
    fun frame() = Bot.onRenderTick(TickEvent.RenderTickEvent(TickEvent.Phase.START, 0.5f))

    private companion object {
        const val LAST_FRAME = 0.9f
        const val SWAP = 2

        /** La même pour tous les duels : une nouvelle connexion ferait croire au bot qu'il a été déconnecté. */
        val connection = NetHandlerPlayClient()
    }
}
