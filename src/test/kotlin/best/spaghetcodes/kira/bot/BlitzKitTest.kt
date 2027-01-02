package best.spaghetcodes.kira.bot

import best.spaghetcodes.kira.bot.BlitzKit.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BlitzKitTest {

    /** Ce que le serveur ajoute à tous les kits. */
    private val extras = "fishingRod hatchetStone wood beefCooked"

    private fun recognize(items: String, expected: BlitzKit? = null) =
        BlitzKit.recognize("$items $extras".split(" ").filter { it.isNotEmpty() }.toSet(), expected)

    @Test
    fun `a kit is recognized from what the player carries`() {
        assertEquals(ROGUE, recognize("swordIron bow arrow helmetCloth chestplateCloth leggingsCloth bootsIron potion:18 potion:14"))
        assertEquals(ARMORER, recognize("swordStone helmetCloth chestplateCloth leggingsCloth bootsCloth"))
        assertEquals(ARCHER, recognize("swordStone bow arrow helmetDiamond chestplateCloth leggingsCloth bootsCloth"))
        assertEquals(KNIGHT, recognize("swordIron helmetGold chestplateGold leggingsGold bootsGold"))
        assertEquals(NECROMANCER, recognize("swordStone shovelDiamond bow arrow helmetChain chestplateChain leggingsChain bootsIron egg:54 egg:51"))
    }

    @Test
    fun `the armor alone tells a Warlock apart`() {
        val warlock = setOf("helmetCloth", "chestplateDiamond", "leggingsCloth", "bootsIron")
        assertEquals(listOf(WARLOCK), values().filter { it.isWornBy(warlock) })
        assertEquals(false, WARLOCK.isWornBy(warlock - "bootsIron"))
        assertEquals(false, WARLOCK.isWornBy(emptySet()))
    }

    @Test
    fun `a missing or extra item does not matter`() {
        assertEquals(ROGUE, recognize("swordIron bow arrow helmetCloth chestplateCloth leggingsCloth bootsIron potion:18 compass"))
        assertEquals(PALADIN, recognize("swordIron helmetIron chestplateIron potion:6 paper"))
    }

    @Test
    fun `an unknown set stays unknown`() {
        assertNull(recognize(""))
        assertNull(recognize("swordDiamond helmetDiamond chestplateDiamond leggingsDiamond bootsDiamond"))
        assertNull(recognize("paper bed compass"))
    }

    @Test
    fun `between two kits that look alike, the one that was asked for wins`() {
        // Seules les pièces d'armure et l'épée restent : Rogue, Boulanger et Train de la Hype ont les mêmes
        val half = "swordIron helmetCloth chestplateCloth leggingsCloth bootsIron"
        for (kit in values()) recognize(half, expected = kit)?.let { assertEquals(true, it == kit || it == recognize(half)) }
        for (kit in listOf(ROGUE, BAKER)) assertEquals(kit, recognize(half, expected = kit))
        // Le serveur a fini par donner tout autre chose
        assertEquals(PALADIN, recognize("swordIron helmetIron chestplateIron potion:6", expected = WARLOCK))
        assertEquals(BAKER, recognize("$half cake", expected = BAKER))
    }

    /** Les 42 noms lus dans le menu du serveur, dans l'ordre. */
    private val frenchMenu = listOf(
        "Dompteur de chevaux" to HORSETAMER, "Ranger" to RANGER, "Archer" to ARCHER, "Astronaute" to ASTRONAUT, "Troll" to TROLL,
        "Maître de la Viande" to MEATMASTER, "Reaper" to REAPER, "Requin" to SHARK, "DragonRouge" to RED_DRAGON, "Toxicologue" to TOXICOLOGIST,
        "Dompteur d'ânes" to DONKEYTAMER, "Rogue" to ROGUE, "Démoniste" to WARLOCK, "SlimeySlime" to SLIMEY_SLIME, "Jockey" to JOCKEY,
        "Golem" to GOLEM, "Viking" to VIKING, "Spéléologue" to SPELEOLOGIST, "Chevalier Fantôme" to SHADOW_KNIGHT, "Boulanger" to BAKER,
        "Chevalier" to KNIGHT, "Pigman" to PIGMAN, "Gardien" to GUARDIAN, "Phoenix" to PHOENIX, "Paladin" to PALADIN,
        "Necromancer" to NECROMANCER, "Scout" to SCOUT, "Chasseur" to HUNTER, "Guerrier" to WARRIOR, "Train de la Hype" to HYPE_TRAIN,
        "Pêcheur" to FISHERMAN, "Laitier" to MILKMAN, "Fleuriste" to FLORIST, "Plongeur" to DIVER, "Arachnologiste" to ARACHNOLOGIST,
        "Blaze" to BLAZE, "Dompteur de Loups" to WOLFTAMER, "Tim" to TIM, "Snowman" to SNOWMAN, "Fermier" to FARMER,
        "Armurier" to ARMORER, "Dompteur de creepers" to CREEPERTAMER
    )

    @Test
    fun `every kit of the French menu is known, selected or not`() {
        assertEquals(values().toSet(), frenchMenu.map { it.second }.toSet())
        for ((name, kit) in frenchMenu) {
            assertEquals(kit, BlitzKit.inText("§a$name"))
            assertEquals(kit, BlitzKit.inText("§a$name §7- §e§lSELECTIONNE"))
            assertEquals(kit, BlitzKit.inText("§eSélectionné actuellement §7- §a$name"))
        }
        assertNull(BlitzKit.inText("§e§lSélection du kit §7(Clic droit)"))
        assertNull(BlitzKit.inText("§eClic gauche pour la prochaine page!"))
    }

    @Test
    fun `the menu of the server is read whatever its colors, its level or its language`() {
        assertEquals(ROGUE, BlitzKit.inText("§a§lRogue Kit §7(X)"))
        assertEquals(SHADOW_KNIGHT, BlitzKit.inText("§eShadow Knight"))
        assertEquals(KNIGHT, BlitzKit.inText("§eKnight"))
        assertEquals(HORSETAMER, BlitzKit.inText("Kit Horse Tamer"))
        assertEquals(NECROMANCER, BlitzKit.inText("Kit Nécromancien"))
        assertNull(BlitzKit.inText("Close"))
        assertNull(BlitzKit.inText("Time left"))
    }

    @Test
    fun `every kit is recognized from its own items`() {
        for (kit in values()) assertEquals(kit, BlitzKit.recognize(kit.signature + extras.split(" ")))
    }

    @Test
    fun `every kit has its own names`() {
        for (kit in values()) {
            assertEquals(kit, BlitzKit.byName(kit.displayName))
            assertEquals(kit, BlitzKit.inText("§a${kit.displayName} Kit"))
        }
    }
}
