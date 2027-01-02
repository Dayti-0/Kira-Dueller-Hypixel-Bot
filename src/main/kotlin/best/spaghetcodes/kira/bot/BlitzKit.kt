package best.spaghetcodes.kira.bot

import java.text.Normalizer

/**
 * Les kits du Blitz.
 *
 * Leur ordre est celui de la page d'accueil : de ceux avec lesquels Kira gagne le plus en simulation à ceux avec lesquels il
 * gagne le moins, en moyenne contre les 42 kits.
 *
 * @property displayName nom en anglais, celui qui est enregistré avec les réglages et les parties
 * @param signature les objets et l'armure qui font reconnaître le kit, écrits comme par KitPicker.itemsOf, sans ceux de [COMMON]
 * @param otherNames ses autres noms dans le menu du serveur : d'abord celui de sa version française, s'il est différent
 */
enum class BlitzKit(val displayName: String, signature: String, private vararg val otherNames: String) {
    WARLOCK("Warlock", "helmetCloth chestplateDiamond leggingsCloth bootsIron potion:5 potion:2", "Démoniste"),
    REAPER("Reaper", "hoeDiamond helmetIron chestplateCloth leggingsChain bootsCloth potion:20"),
    FISHERMAN("Fisherman", "helmetChain chestplateChain leggingsChain bootsDiamond fish", "Pêcheur"),
    PIGMAN("Pigman", "swordGold helmetGold chestplateCloth leggingsCloth bootsGold potion:7 egg:57"),
    MILKMAN("Milkman", "hatchetIron helmetCloth chestplateCloth leggingsCloth bootsIron milk potion:6", "Laitier"),
    NECROMANCER("Necromancer", "shovelDiamond bow helmetChain chestplateChain leggingsChain bootsIron egg:54 egg:51", "Nécromancien"),
    BLAZE("Blaze", "swordIron helmetCloth chestplateIron leggingsCloth bootsCloth egg:61"),
    ROGUE("Rogue", "swordIron bow helmetCloth chestplateCloth leggingsCloth bootsIron potion:18 potion:14 potion:1"),
    PHOENIX("Phoenix", "bow swordGold helmetGold chestplateCloth leggingsCloth bootsGold"),
    SHARK("Shark", "ghastTear skull chestplateChain leggingsCloth bootsCloth potion:23 potion:17 potion:2", "Requin"),
    ARCHER("Archer", "bow helmetDiamond chestplateCloth leggingsCloth bootsCloth"),
    RANGER("Ranger", "bow chestplateChain leggingsGold bootsDiamond"),
    KNIGHT("Knight", "swordIron helmetGold chestplateGold leggingsGold bootsGold carrotGolden", "Chevalier"),
    SPELEOLOGIST("Speleologist", "pickaxeDiamond helmetDiamond chestplateCloth leggingsCloth bootsIron egg:96 bowl", "Spéléologue"),
    ARACHNOLOGIST("Arachnologist", "swordIron helmetIron chestplateCloth leggingsChain bootsIron egg:52", "Arachnologiste"),
    RED_DRAGON("Red Dragon", "helmetDiamond chestplateChain leggingsCloth bootsIron potion:12 egg:62 flintAndSteel", "DragonRouge", "RedDragon", "Dragon Rouge"),
    JOCKEY("Jockey", "swordIron chestplateIron leggingsChain egg:93"),
    CREEPERTAMER("Creepertamer", "chestplateDiamond leggingsCloth egg:50 tnt", "Dompteur de creepers", "Creeper Tamer"),
    WOLFTAMER("Wolftamer", "helmetCloth chestplateCloth leggingsCloth bootsDiamond rottenFlesh egg:95", "Dompteur de Loups", "Wolf Tamer"),
    BAKER("Baker", "swordIron helmetCloth chestplateCloth leggingsCloth bootsIron potion:11 bread cake appleGold", "Boulanger"),
    SNOWMAN("Snowman", "hatchetDiamond helmetIron chestplateCloth leggingsCloth bootsIron egg:97 snowball carrots"),
    TOXICOLOGIST("Toxicologist", "helmetGold chestplateIron leggingsCloth bootsGold potion:19 potion:10", "Toxicologue"),
    FLORIST("Florist", "flower2 hatchetDiamond helmetGold chestplateCloth leggingsChain bootsIron melon", "Fleuriste"),
    VIKING("Viking", "hatchetDiamond helmetIron chestplateCloth leggingsCloth bootsIron boat fish"),
    FARMER("Farmer", "swordIron helmetCloth chestplateCloth leggingsIron bootsIron egg:93 egg chickenCooked", "Fermier"),
    TROLL("Troll", "stick helmetCloth chestplateCloth leggingsCloth bootsCloth potion:14 potion:9 egg:98 egg:66 snowball fireball"),
    SLIMEY_SLIME("Slimey Slime", "hatchetDiamond helmetIron chestplateCloth leggingsCloth bootsIron potion:2 egg:55", "SlimeySlime"),
    HUNTER("Hunter", "bow chestplateChain leggingsChain potion:1", "Chasseur"),
    ARMORER("Armorer", "helmetCloth chestplateCloth leggingsCloth bootsCloth cookie", "Armurier", "Armourer"),
    ASTRONAUT("Astronaut", "helmetChain chestplateChain leggingsCloth bootsIron potion:11", "Astronaute"),
    GOLEM("Golem", "hatchetIron chestplateChain bootsChain potion:22 appleGold"),
    PALADIN("Paladin", "swordIron helmetIron chestplateIron potion:6"),
    SHADOW_KNIGHT("Shadow Knight", "swordIron skull chestplateCloth leggingsChain bootsCloth potion:15", "Chevalier Fantôme"),
    HORSETAMER("Horsetamer", "hatchetDiamond helmetCloth chestplateCloth leggingsCloth bootsDiamond apple saddle egg:100", "Dompteur de chevaux", "Horse Tamer"),
    GUARDIAN("Guardian", "helmetCloth chestplateIron leggingsCloth bootsIron potion:21 potion:6", "Gardien"),
    HYPE_TRAIN("Hype Train", "swordIron helmetCloth chestplateCloth leggingsCloth bootsIron tnt minecart rail goldenRail notGate minecartChest", "Train de la Hype", "HypeTrain"),
    MEATMASTER("Meatmaster", "swordIron helmetDiamond bootsIron egg:92 egg:90 saddle carrotOnAStick", "Maître de la Viande", "Meat Master"),
    DIVER("Diver", "helmetGold chestplateCloth leggingsCloth bootsDiamond", "Plongeur"),
    WARRIOR("Warrior", "chestplateIron bootsIron potion:1 potion:10", "Guerrier"),
    TIM("Tim", "expBottle chestplateCloth leggingsDiamond bootsCloth apple egg:101"),
    DONKEYTAMER("Donkeytamer", "leggingsCloth bootsIron wheat saddle egg:100", "Dompteur d'ânes", "Donkey Tamer"),
    SCOUT("Scout", "helmetCloth chestplateCloth leggingsCloth bootsCloth potion:1 potion:2 potion:14 potion:10");

    /** Pour les textes du menu : « kira.kit.rogue ». */
    val key: String = name.lowercase()

    internal val signature: Set<String> = signature.split(" ").toSet()

    private val armor: Set<String> = this.signature.filterTo(HashSet()) { piece -> ARMOR.any(piece::startsWith) }

    /** Vrai si ces pièces d'armure sont exactement celles du kit. */
    fun isWornBy(armor: Set<String>): Boolean = armor == this.armor

    private val names: List<String> by lazy { (listOf(displayName) + otherNames).map(::simplify) }

    companion object {
        private val all = values()

        /** Ceux avec lesquels Kira gagne le plus en simulation quel que soit le kit d'en face : chacun a affronté les 42. */
        val RECOMMENDED = setOf(WARLOCK, REAPER, FISHERMAN)

        /** Une partie des kits se ressemble : il faut assez d'objets en commun, et un seul kit qui sorte du lot. */
        private const val MIN_LIKENESS = 0.5
        private const val MIN_LEAD = 0.08

        /** Ce que beaucoup de kits ont en plus du leur : le serveur le donne aussi à ceux qui n'ont pas d'arme ou de quoi manger. */
        private val COMMON = setOf("fishingRod", "hatchetStone", "swordStone", "wood", "beefCooked", "arrow", "glassBottle")

        fun byName(name: String): BlitzKit? {
            val wanted = simplify(name)
            return all.firstOrNull { wanted in it.names }
        }

        /** Le kit dont ce texte du serveur parle : « Rogue Kit », « §aKit Voleur X »… Le nom le plus long l'emporte. */
        fun inText(text: String): BlitzKit? {
            val words = " ${simplify(text)} "
            return all.flatMap { kit -> kit.names.filter { " $it " in words }.map { kit to it.length } }.maxByOrNull { it.second }?.first
        }

        /**
         * Le kit qui a ces objets, ou null si aucun ne sort du lot. [expected], le kit que le serveur dit avoir donné,
         * l'emporte dès qu'il ressemble assez.
         */
        fun recognize(items: Set<String>, expected: BlitzKit? = null): BlitzKit? {
            val own = items - COMMON
            if (own.isEmpty()) return null
            if (expected != null && expected.likeness(own) >= MIN_LIKENESS) return expected
            val ranking = all.map { it to it.likeness(own) }.sortedByDescending { it.second }
            val (best, likeness) = ranking.first()
            if (likeness < MIN_LIKENESS) return null
            return best.takeIf { likeness - ranking[1].second >= MIN_LEAD }
        }

        /** Minuscules, sans couleurs ni accents, un seul espace entre les mots. */
        fun simplify(text: String): String =
            Normalizer.normalize(text.replace(Regex("§."), ""), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
                .lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()
    }

    /** Part des objets en commun, entre 0 et 1. */
    private fun likeness(items: Set<String>): Double = (items intersect signature).size.toDouble() / (items union signature).size
}

/** Le début du nom des pièces d'armure et de ce qui se porte sur la tête. */
private val ARMOR = listOf("helmet", "chestplate", "leggings", "boots", "skull")
