package best.spaghetcodes.kira.gametest

/** Une situation précise, que l'adversaire provoque au lieu de se battre. Les coups n'y enlèvent pas de vie. */
enum class Scene {
    /** Une marche coupe le terrain, et l'adversaire est encore trop loin pour être visible. */
    STEP,

    /** L'adversaire tire à l'arc, et repart à l'autre bout du terrain quand le joueur approche. */
    ARCHER,

    /** L'adversaire s'enfuit dès qu'il est au contact, mange, puis revient. */
    RUNNER,

    /**
     * L'adversaire attend au loin, et repart à l'autre bout du terrain dès que le joueur approche. Une fois que le joueur
     * est resté à main nue, il accourt chaque fois qu'il le revoit sans arme.
     */
    AFAR,

    /** L'adversaire court sans s'arrêter et ne se bat jamais. */
    FUGITIVE,

    /** L'adversaire recule en gardant ses distances, et lance sa canne sans arrêt. */
    KITER,

    /** L'adversaire avance et lance sa canne presque sans arrêt, puis frappe à l'épée dès qu'elle a touché. */
    RODDER,

    /** L'adversaire se bat à l'arc comme d'habitude : ce sont les flèches du joueur qui comptent. */
    TARGET,

    /** L'adversaire se bat à l'arc, mais se téléporte une fois à côté du joueur, comme avec une perle. */
    RUSHER,

    /** Un mur coupe le terrain, et l'adversaire attend derrière. */
    WALL,

    /** L'adversaire se bat comme d'habitude, et du feu s'allume régulièrement devant le joueur ou sous ses pieds. */
    FIRE,

    /** L'adversaire se bat comme d'habitude : ce sont les déplacements du joueur après chaque coup qui comptent. */
    SPARRING,

    /** L'adversaire se bat comme d'habitude, mais le joueur commence avec quatre cœurs. */
    WEAK,

    /** Comme [RUNNER], mais le joueur reste blessé, et une potion le soigne depuis le début. */
    POTION,

    /** L'adversaire reste au loin sans rien faire. Au bout de dix secondes, le joueur perd sa régénération et presque toute sa vitesse. */
    FLASKS,

    /** L'adversaire se bat comme d'habitude, et le joueur perd deux cœurs toutes les deux secondes. */
    DRAINED,

    /** L'adversaire se bat comme d'habitude, et le joueur prend feu régulièrement. */
    ABLAZE,

    /** Un mur de planches barre tout le terrain, et l'adversaire attend derrière. */
    PLANKS,

    /** L'adversaire se bat comme d'habitude, mais s'arrête souvent au contact pour manger une pomme en or. */
    EATER,

    /** L'adversaire attend derrière un petit mur de planches, facile à contourner. */
    SHIELD,

    /** L'adversaire attend en haut d'un escalier de planches, deux blocs au-dessus du sol. */
    STAIRS,

    /** L'adversaire attend dans un abri de planches fermé, avec des marches devant : monter dessus ne mène à rien. */
    SHELTER,

    /** Le même abri, mais le joueur a gardé son seau de lave. */
    SHELTER_LAVA,

    /** L'adversaire attend le dos collé à un mur de pierre, et rend les coups. */
    PINNED,

    /** L'adversaire est dans un coin de deux murs. Dès qu'il brûle, il essaie d'en sortir. */
    CORNERED,

    /** Un long passage de deux blocs de haut barre le terrain, et l'adversaire attend au bout. */
    TUNNEL,

    /** Le joueur commence au fond d'un trou de pierre d'une case, profond de deux blocs. L'adversaire attend. */
    HOLE,

    /** L'adversaire attend en haut d'une tour, hors de portée de l'épée. */
    PERCHED,

    /** Deux laves posées à six blocs l'une de l'autre barrent le milieu du terrain, et l'adversaire attend derrière. */
    LAVA_BARRIER,

    /** De l'eau coule sur presque toute la largeur du terrain, et l'adversaire attend derrière. */
    WATER,

    /** Six sources tout autour de l'adversaire, qui lance sa canne sans arrêt et n'avance jamais. */
    WATER_HOOK,

    /** Une marche de pierre barre le terrain, avec des blocs posés dessus en plein milieu. L'adversaire attend derrière. */
    LEDGE,

    /** L'adversaire tire de l'autre côté d'un muret de pierre, par-dessus lequel les deux joueurs se voient. */
    LOW_WALL,

    /** L'adversaire, à huit blocs, enchaîne les flèches à moitié bandées. */
    SPAMMER,

    /** L'adversaire attend derrière une eau versée en plein milieu. */
    WATER_MIDDLE,

    /** De l'eau barre tout le terrain, d'un mur à l'autre, et le joueur n'a pas de planches : il faut la passer. */
    WATER_WALL,

    /** L'adversaire attend, son seau vide en main, à côté de la lave qu'il vient de verser. */
    OWN_SOURCE,

    /** Le joueur n'a plus d'eau, et son seul seau vide est dans l'inventaire. Une source affleure dans le sol, près de son chemin. */
    WATERLESS,

    /** Des laves barrent tout le terrain, d'un mur à l'autre : il faut sauter là où elles se touchent à peine. */
    LAVA_WALL,

    /** L'adversaire se bat comme d'habitude, entre quatre flaques de lave. */
    LAVA_POOLS,

    /** Le joueur commence dans une lave, dos à un mur, des planches devant lui et sur sa gauche, et il n'a plus d'eau. */
    LAVA_TRAP,

    /**
     * L'adversaire se bat comme d'habitude. Toutes les quatre secondes, une lave apparaît sur le joueur pendant deux secondes,
     * une fois à ses pieds, une fois à hauteur des yeux, et il n'a pas d'eau.
     */
    LAVA_ASSAULT,

    /**
     * L'adversaire pose sans cesse deux piles de planches entre lui et le joueur, attend derrière, et le reçoit à la canne
     * et à l'épée dès qu'il en sort.
     */
    BUILDER,

    /** Comme [ARCHER], mais le joueur n'a plus de flèches pour répondre. */
    SIEGE,

    /** L'adversaire tire du haut de sa tour, et le joueur n'a plus de flèches. Au bout de vingt-cinq secondes, il redescend. */
    TOWER_ARCHER,

    /** L'adversaire attend en haut d'une tour deux fois plus haute, et le joueur n'a plus que sa canne pour l'atteindre. */
    TOWER_HOOK,

    /** L'adversaire attend en haut de sa tour, le joueur n'a plus ni flèches ni canne, et la bordure du monde se resserre. */
    BORDER,

    /** L'adversaire se bat comme d'habitude, et la bordure du monde se resserre jusqu'à un carré de seize blocs. */
    SMALL_BORDER,

    /** La même bordure. Une fois resserrée, le joueur se retrouve toutes les quatre secondes dehors, dans un coin, à un demi-bloc du bord. */
    PUSHED_OUT,

    /** En Bow Spleef, l'adversaire attend et le sol disparaît sous le joueur toutes les cinq secondes. */
    CHASM,

    /** Comme [CHASM], mais seule la plume permet le double saut. */
    CHASM_FEATHER,

    /** En Bow Spleef, l'adversaire reste à deux blocs devant le joueur, et saute sans arrêt. */
    CLINGY,

    /** En Bow Spleef, le joueur commence dans un coin de deux murs, entouré de trous, comme dans un vrai duel où il y est resté. */
    SPLEEF_CORNER,

    /** En Blitz, l'adversaire a le kit Démoniste : il prend de la force une fois près du joueur, pendant sept secondes. */
    FURY,

    /** En Blitz, trois creepers attendent au milieu du terrain, et le joueur a des œufs d'araignée et des boules de neige. */
    MONSTERS,

    /** Comme [DRAINED], mais en Blitz et avec le kit Paladin : trois petites potions de soin à jeter. */
    PALADIN,

    /** En Blitz, le joueur a le kit Laitier et reste blessé. Au bout de cinq secondes, il est empoisonné : seul le lait l'en guérit. */
    MILKMAN,

    /** En Blitz, le joueur a le kit Rogue : trois potions de faiblesse pour l'adversaire, trois de vitesse pour lui. */
    ROGUE,

    /** En Blitz, le joueur a le kit Pêcheur, dont la canne frappe plus fort que l'épée. L'adversaire se bat comme d'habitude. */
    FISHERMAN,

    /** En Blitz, le joueur a le kit Dompteur d'ânes : un âne apprivoisé dans un œuf, et sa selle à part. */
    DONKEY
}
