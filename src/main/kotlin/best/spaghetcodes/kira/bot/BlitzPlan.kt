package best.spaghetcodes.kira.bot

/**
 * La façon de jouer de chaque kit du Blitz.
 *
 * Le combat lui-même est celui de tous les modes : canne, arc, épée et pas de côté. Ce plan dit quand se servir de ce que le
 * kit a en plus. Les distances ont été choisies avec le simulateur de `tools/simulateur`, en comparant les victoires.
 *
 * @property strategy le plan en une ou deux phrases, écrit dans le journal au début du combat
 * @property boostDistance où jeter les potions qui renforcent. De loin, le bot n'a pas à tourner le dos pour les jeter
 * @property isArcherFirst garde ces potions tant qu'il reste des flèches : tirer rapporte plus
 * @property harmsIdleOnly ne jette ses potions d'attaque que sur un adversaire qui ne vient pas : elles rapportent moins qu'un
 * bon premier coup
 * @property trapDistance où poser sa TNT pour que l'adversaire arrive dessus quand elle explose, ou null
 * @property throwsLikeRod lance ses boules de neige une par une, comme une canne, et frappe aussitôt. Les autres kits les
 * lancent en rafale : en simulation, ils y gagnent
 */
class BlitzPlan private constructor(
    val strategy: String,
    val boostDistance: ClosedFloatingPointRange<Float> = BEFORE_CONTACT,
    val isArcherFirst: Boolean = false,
    val harmsIdleOnly: Boolean = false,
    val trapDistance: ClosedFloatingPointRange<Float>? = null,
    val throwsLikeRod: Boolean = false
) {

    companion object {
        /** Plus près, il faudrait tourner le dos à l'adversaire ; plus loin, l'effet s'userait en route. */
        private val BEFORE_CONTACT = 11f..26f

        /** Dès le départ : près de l'adversaire, ce geste coûte plus que ce qu'il rapporte. */
        private val AT_START = 18f..40f

        /** Un kit inconnu : chaque objet sert à ce qu'il fait d'habitude. */
        val DEFAULT = BlitzPlan("Se sert de chaque objet selon son effet.")

        private val plans by lazy { BlitzKit.values().associateWith(::planOf) }

        fun of(kit: BlitzKit?): BlitzPlan = plans[kit] ?: DEFAULT

        private fun planOf(kit: BlitzKit): BlitzPlan = when (kit) {
            // --- Ceux qui se renforcent avant le contact
            BlitzKit.WARLOCK -> BlitzPlan("Boit sa force à plus de 14 blocs et fonce : elle ne dure que sept secondes.")
            BlitzKit.ROGUE -> BlitzPlan("Vitesse et invisibilité sur lui de loin, faiblesse en plein sur l'adversaire de 6 à 18 blocs, et ses flèches dans les temps morts.")
            BlitzKit.SCOUT -> BlitzPlan("Invisibilité sur lui de loin, lenteur sur l'adversaire, régénération dès qu'il est blessé et hors de portée, et vitesse pour rattraper un adversaire qui ne vient pas.")
            BlitzKit.WARRIOR -> BlitzPlan("Vitesse et régénération juste avant chaque contact.")
            BlitzKit.ASTRONAUT -> BlitzPlan("Résistance juste avant chaque contact, une potion à la fois.")
            BlitzKit.BAKER -> BlitzPlan("Résistance et régénération juste avant le contact, pomme en or quand la vie baisse.")
            BlitzKit.GOLEM -> BlitzPlan("Boit son absorption à plus de 14 blocs, garde la pomme en or pour quand la vie baisse.")
            BlitzKit.TROLL -> BlitzPlan("Invisible dès le départ, arrête l'adversaire qui vient d'une boule de neige, comme avec une canne, et le frappe aussitôt. Lui jette sa nausée, et met le feu sous lui s'il s'arrête.", boostDistance = AT_START, throwsLikeRod = true)
            BlitzKit.GUARDIAN -> BlitzPlan("Boit ses cœurs en plus dès le départ, et jette chaque grosse potion de soin quand elle sert en entier.")

            // --- Ceux qui soignent ou lavent
            BlitzKit.PALADIN -> BlitzPlan("Armure solide : se bat au contact et jette une potion de soin dès qu'il manque deux cœurs et que l'adversaire est repoussé.")
            BlitzKit.MILKMAN -> BlitzPlan("Son lait ne soigne pas, il enlève les effets : gardé pour un poison, une lenteur ou une faiblesse reçus, et pour laver la force de l'adversaire. Sinon, hache et canne.")

            // --- Ceux qui affaiblissent
            BlitzKit.REAPER -> BlitzPlan("Wither en plein sur l'adversaire de 6 à 18 blocs, une potion à la fois, puis la houe.")
            BlitzKit.PIGMAN -> BlitzPlan("Cochon zombie posé d'abord, dégâts instantanés en plein sur l'adversaire pendant l'approche.")
            BlitzKit.TOXICOLOGIST -> BlitzPlan("Poison sur l'adversaire, puis s'éloigne le temps qu'il travaille ; régénération dès qu'il est blessé et hors de portée.")
            BlitzKit.SHADOW_KNIGHT -> BlitzPlan("Cécité sur l'adversaire pendant l'approche : aveugle, il ne peut plus courir. Fonce aussitôt.")
            BlitzKit.SHARK -> BlitzPlan("Boit sa satiété dès le départ, affame l'adversaire s'il ne vient pas, et frappe avec sa dent le reste du temps.", harmsIdleOnly = true)
            BlitzKit.SLIMEY_SLIME -> BlitzPlan("Slimes posés dès le départ, lenteur sur l'adversaire pendant l'approche.")

            // --- Ceux qui tirent
            BlitzKit.RANGER -> BlitzPlan("Vingt-quatre flèches : tire dès 14 blocs, épée seulement au contact.")
            BlitzKit.ARCHER -> BlitzPlan("Tire dès 14 blocs, et dès 9 si l'adversaire s'arrête. Canne pour le tenir loin.")
            BlitzKit.HUNTER -> BlitzPlan("Vide d'abord son carquois ; sa vitesse ne sert qu'ensuite, pour rattraper un adversaire qui ne vient pas.", isArcherFirst = true)
            BlitzKit.PHOENIX -> BlitzPlan("Quelques flèches pendant l'approche, puis l'épée.")
            BlitzKit.NECROMANCER -> BlitzPlan("Tire d'abord, puis pose squelettes et zombies à moins de 18 blocs, pour que ses flèches ne les touchent pas.")

            // --- Ceux qui posent des monstres
            BlitzKit.BLAZE -> BlitzPlan("Blazes posés dès le départ, et épée qui enflamme au contact.")
            BlitzKit.ARACHNOLOGIST -> BlitzPlan("Araignées posées dès le départ : elles rattrapent l'adversaire, le bot arrive avec elles.")
            BlitzKit.WOLFTAMER -> BlitzPlan("Loups posés dès le départ. La viande pourrie est pour eux, jamais pour lui.")
            BlitzKit.SNOWMAN -> BlitzPlan("Bonshommes de neige posés dès le départ, boules de neige de 4 à 13 blocs, hache au contact.")
            BlitzKit.CREEPERTAMER -> BlitzPlan("Creepers posés dès le départ, TNT devant lui quand l'adversaire approche : son plastron le protège des explosions.", trapDistance = 14f..22f)
            BlitzKit.HYPE_TRAIN -> BlitzPlan("Sort la canne de son inventaire. Garde sa TNT pour un adversaire arrêté ou caché derrière ses planches, puis s'écarte. Les rails et wagons ne servent pas.")
            BlitzKit.RED_DRAGON -> BlitzPlan("Met le feu sous l'adversaire dès qu'il s'arrête, et garde sa résistance au feu pour le moment où il brûle lui-même.")
            BlitzKit.JOCKEY -> BlitzPlan("Pose sa monture dès le départ, puis se bat à l'épée.")
            BlitzKit.FARMER -> BlitzPlan("Repousse l'adversaire avec ses œufs de 4 à 13 blocs, puis épée. Sa poule ne se bat pas : elle reste dans l'inventaire.")

            // --- Ceux qui n'ont que leurs armes : leurs animaux et le reste ne servent pas au combat
            BlitzKit.FISHERMAN -> BlitzPlan("Frappe avec la plus forte de ses armes et tient l'adversaire à la canne. Son poisson ne se mange pas.")
            BlitzKit.VIKING -> BlitzPlan("Hache en diamant au contact. Ni le bateau ni le poisson ne servent.")
            BlitzKit.KNIGHT -> BlitzPlan("Bonne armure : canne puis épée, carotte dorée quand la faim empêche la vie de remonter.")
            BlitzKit.SPELEOLOGIST -> BlitzPlan("Frappe avec sa pioche en diamant. Sa vache ne se bat pas.")
            BlitzKit.FLORIST -> BlitzPlan("Hache en diamant au contact, pastèque quand la faim empêche la vie de remonter.")
            BlitzKit.ARMORER -> BlitzPlan("Canne puis épée, biscuits quand la faim empêche la vie de remonter.")
            BlitzKit.DIVER -> BlitzPlan("Canne puis épée, sans rien d'autre à utiliser.")
            BlitzKit.HORSETAMER -> BlitzPlan("Hache en diamant au contact. Monter le cheval prendrait trop de temps.")
            BlitzKit.DONKEYTAMER -> BlitzPlan("Canne puis épée. Monter l'âne prendrait trop de temps.")
            BlitzKit.MEATMASTER -> BlitzPlan("Canne puis épée. Ses animaux ne se battent pas.")
            BlitzKit.TIM -> BlitzPlan("Canne puis épée. Son lapin et ses bouteilles d'expérience ne se battent pas.")
        }
    }
}
