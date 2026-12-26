package best.spaghetcodes.kira.utils

import net.minecraft.client.resources.I18n

/** Les textes du mod, écrits dans assets/kira/lang. */
object Texts {

    /** Le jeu les donne dans sa langue. Les tests, qui tournent sans lui, lisent directement les fichiers. */
    var source: (key: String, args: Array<out Any>) -> String = { key, args -> I18n.format(key, *args) }
}

/** Texte traduit dans la langue du jeu. */
fun tr(key: String, vararg args: Any): String = Texts.source(key, args)
