package best.spaghetcodes.kira.gametest

import best.spaghetcodes.kira.Kira
import best.spaghetcodes.kira.core.mc
import net.minecraft.client.renderer.block.model.FaceBakery
import net.minecraft.entity.player.EntityPlayerMP
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.server.MinecraftServer
import net.minecraft.util.BlockPos

/** L'épée comme en 1.7, comparée à celle d'un vrai Minecraft 1.7.10. */
suspend fun Steps.oldSword() {
    onServer { it.inventory.setInventorySlotContents(it.inventory.currentItem, ItemStack(Items.diamond_sword)) }
    expect("Le joueur tient une épée", 10) { mc.thePlayer.heldItem?.item === Items.diamond_sword }
    // Le temps de la sortir
    pause(1000)

    val gaps = measure()
    for ((view, title) in SwordStudio.views) for ((state, moment) in listOf("repos" to "sans parer", "parade" to "en parant")) {
        val found = gaps.filterKeys { it.startsWith("$view-$state-") }.values
        val worst = found.maxOrNull() ?: Float.MAX_VALUE
        Report.check(
            "$title, un coup $moment : l'épée est placée comme en 1.7.10", worst < 0.001f,
            "${found.size} positions, %.5f bloc d'écart au plus".format(worst)
        )
    }

    val color = SwordStudio.guardColor
    val isSameColor = ScreenCheck.isSameColor(color, GUARD_COLOR)
    Report.check("Sa tranche a la même couleur qu'en 1.7.10", isSameColor, "%06x".format(color and 0xFFFFFF))
    Report.check("Toutes les épées sont éclairées comme elle", swords.all(::isLitFromOutside))

    Kira.settings.oldSword = false
    val without = measure().filterKeys { it.startsWith("main-parade-") }.values.minOrNull() ?: 0f
    val isUnchanged = without > 0.1f && swords.none(::isLitFromOutside)
    Report.check("Sans l'option, elle reste celle de la 1.8", isUnchanged, "%.2f bloc d'écart au moins".format(without))
    Kira.settings.oldSword = true

    punchGround()
    noErrors("pendant l'animation de l'épée")
}

/** Relevé dans l'image de la 1.7.10 : le dessus de la garde y est éclairé. La 1.8 le laisse dans l'ombre (030f0d). */
private const val GUARD_COLOR = 0x08241F

private val swords = listOf(Items.wooden_sword, Items.stone_sword, Items.iron_sword, Items.golden_sword, Items.diamond_sword)

/** Chaque face reçoit-elle la lumière du côté où on la voit ? */
private fun isLitFromOutside(sword: Item): Boolean =
    mc.renderItem.itemModelMesher.getItemModel(ItemStack(sword)).generalQuads.all {
        it.face == FaceBakery.getFacingFromVertexData(it.vertexData)
    }

private suspend fun Steps.measure(): Map<String, Float> {
    SwordStudio.gaps = null
    expect("Les photos sont prises", 30) { SwordStudio.gaps != null }
    return SwordStudio.gaps.orEmpty()
}

/** Clic droit puis clic gauche tenus face au sol, avec une vraie souris : en 1.7, l'épée s'agite sans arrêt. */
private suspend fun Steps.punchGround() {
    val player = mc.thePlayer
    player.rotationPitch = 90f
    pause(500)
    val ground = BlockPos(player).down()
    val block = mc.theWorld.getBlockState(ground)

    RealInput.hold(RealInput.RIGHT)
    expect("Un vrai clic droit tenu fait parer l'épée", 5) { player.isBlocking }
    pause(500)
    SwordProbe.reset()
    RealInput.hold(RealInput.LEFT)
    val rhythm = ArrayList<Int>()
    var serverSwings = 0
    repeat(40) {
        if (player.isSwingInProgress) rhythm += player.swingProgressInt
        if (serverPlayer().isSwingInProgress) serverSwings++
        yield(Unit)
    }
    val moving = SwordProbe.blockHitFrames
    val frames = SwordProbe.blockingFrames
    val isSwinging = player.isBlocking && moving > frames / 4
    Report.check("Un vrai clic gauche tenu agite l'épée pendant la parade", isSwinging, "$moving images sur $frames")
    // Relevé dans la 1.7.10 : 0, 1, 2, 3, puis de nouveau 0
    val isSame = rhythm.size > 30 && rhythm.zipWithNext().all { (tick, next) -> next == (tick + 1) % 4 }
    Report.check("Elle garde le rythme de la 1.7.10", isSame, rhythm.joinToString(" "))
    RealInput.release(RealInput.LEFT)
    Report.check("Le serveur n'en sait rien", serverSwings == 0, serverSwings)
    Report.check("Et le bloc est intact", mc.theWorld.getBlockState(ground) == block && !mc.playerController.isHittingBlock)
    pause(500)
    SwordProbe.reset()
    pause(500)
    val isStill = SwordProbe.blockingFrames > 0 && SwordProbe.blockHitFrames == 0
    Report.check("Le clic gauche relâché, l'épée s'arrête", isStill, "${SwordProbe.blockHitFrames} images")
    RealInput.release(RealInput.RIGHT)
    expect("Le clic droit relâché, il ne pare plus", 5) { !player.isBlocking }
    player.rotationPitch = 0f
}

private fun serverPlayer(): EntityPlayerMP = MinecraftServer.getServer().configurationManager.playerEntityList.first()

private fun onServer(action: (EntityPlayerMP) -> Unit) {
    MinecraftServer.getServer().addScheduledTask { action(serverPlayer()) }
}
