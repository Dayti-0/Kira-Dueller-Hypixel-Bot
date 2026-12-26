package best.spaghetcodes.kira.gametest

/** Une situation précise, que l'adversaire provoque au lieu de se battre. Les coups n'y enlèvent pas de vie. */
enum class Scene {
    /** Une marche coupe le terrain, et l'adversaire est encore trop loin pour être visible. */
    STEP,

    /** L'adversaire tire à l'arc, et repart à l'autre bout du terrain quand le joueur approche. */
    ARCHER,

    /** L'adversaire s'enfuit dès qu'il est au contact, mange, puis revient. */
    RUNNER,

    /** L'adversaire se bat à l'arc comme d'habitude : ce sont les flèches du joueur qui comptent. */
    TARGET,

    /** Un mur coupe le terrain, et l'adversaire attend derrière. */
    WALL,

    /** L'adversaire se bat comme d'habitude, et du feu s'allume régulièrement devant le joueur ou sous ses pieds. */
    FIRE
}
