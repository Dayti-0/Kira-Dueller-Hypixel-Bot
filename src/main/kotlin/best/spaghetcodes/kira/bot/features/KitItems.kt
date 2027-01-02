package best.spaghetcodes.kira.bot.features

/**
 * À quoi sert chaque objet des kits du Blitz. Ne dépend pas de Minecraft.
 *
 * Un objet qui manque ici est signalé dans le journal au début du combat : rien ne doit être oublié sans qu'on le sache.
 */
object KitItems {

    enum class Use {
        WEAR, FIGHT, ROD, SHOOT,

        /** Sur lui : se renforcer, se soigner, manger. */
        BOOST, HEAL, EAT,

        /** Enlève tous les effets, bons ou mauvais. */
        WASH,

        /** Sur l'adversaire. */
        HARM, PUSH, BURN, EXPLODE,

        /** Un monstre qui se bat. */
        HATCH,

        /** Une monture, qui ne se bat pas. */
        RIDE,

        /** De quoi bloquer le passage : ici, seul l'adversaire s'en sert. */
        BUILD,

        /** Ne change rien à un combat de quelques secondes. */
        NOTHING
    }

    /** [key] : un objet écrit comme par KitPicker.itemsOf. Null s'il est inconnu. */
    fun useOf(key: String): Use? = KNOWN[key] ?: KNOWN_STARTS.entries.firstOrNull { key.startsWith(it.key) }?.value

    private val KNOWN: Map<String, Use> = listOf(
        Use.BOOST to "potion:1 potion:5 potion:11 potion:12 potion:14 potion:21 potion:22 potion:23",
        Use.HEAL to "potion:6 potion:10 appleGold",
        Use.HARM to "potion:2 potion:7 potion:9 potion:15 potion:17 potion:18 potion:19 potion:20",
        Use.WASH to "milk",
        // Creeper, squelette, araignée, zombie, slime, cochon zombie, blaze, cube de magma, sorcière, loup, bonhomme de neige, et la monture du Jockey
        Use.HATCH to "egg:50 egg:51 egg:52 egg:54 egg:55 egg:57 egg:61 egg:62 egg:66 egg:95 egg:97 egg:93",
        Use.PUSH to "snowball egg",
        Use.BURN to "flintAndSteel fireball",
        Use.EXPLODE to "tnt",
        Use.EAT to "beefCooked bread carrotGolden carrots melon cookie chickenCooked apple",
        Use.SHOOT to "bow arrow",
        Use.ROD to "fishingRod",
        // Certains kits frappent avec un objet enchanté
        Use.FIGHT to "ghastTear stick fish",
        Use.BUILD to "wood",
        // Chez le Dompteur d'ânes, l'âne sort d'un œuf qui porte le numéro d'un autre monstre
        Use.RIDE to "egg:67 egg:100 saddle",
        // Cochon, vache, vache champignon, ocelot, lapin
        Use.NOTHING to "egg:90 egg:92 egg:96 egg:98 egg:101 bowl boat cake flower2 minecart minecartChest rail goldenRail notGate " +
            "carrotOnAStick expBottle wheat rottenFlesh glassBottle"
    ).flatMap { (use, keys) -> keys.split(" ").map { it to use } }.toMap()

    private val KNOWN_STARTS = mapOf(
        "helmet" to Use.WEAR, "chestplate" to Use.WEAR, "leggings" to Use.WEAR, "boots" to Use.WEAR, "skull" to Use.WEAR,
        "sword" to Use.FIGHT, "hatchet" to Use.FIGHT, "pickaxe" to Use.FIGHT, "shovel" to Use.FIGHT, "hoe" to Use.FIGHT
    )
}
