package best.spaghetcodes.kira.gui.menu

import best.spaghetcodes.kira.utils.tr

/** Nom lisible d'un réglage de l'apprentissage : le texte `kira.param.<réglage>`. */
object ParamNames {

    private val bound = Regex("(Min|Max)(Ms)?$")

    /** « openSpacingMin » et « openSpacingMax » partagent le texte « openSpacing ». */
    fun of(key: String): String {
        val end = bound.find(key)
        if (end == null || key in WITHOUT_PAIR) return tr("kira.param.$key")
        val text = tr("kira.param.${key.removeRange(end.range)}")
        // « Durée d'une parade (ms) » devient « Durée d'une parade, minimum (ms) »
        val unit = text.lastIndexOf(" (").takeIf { it >= 0 } ?: text.length
        return tr(if (end.groupValues[1] == "Min") "kira.param.min" else "kira.param.max", text.substring(0, unit)) + text.substring(unit)
    }

    /** Réglages dont le nom finit par « Min » ou « Max » sans que l'autre existe. */
    val WITHOUT_PAIR = setOf("rodCdBiasMax", "targetDistNeutralMin", "quickPearlDistanceMin", "feetSplashRetreatMaxMs")
}
