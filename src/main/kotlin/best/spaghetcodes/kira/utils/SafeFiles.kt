package best.spaghetcodes.kira.utils

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.text.SimpleDateFormat
import java.util.Date

/**
 * Écriture des fichiers de sauvegarde (stats, apprentissage) sans risque de les perdre.
 */
object SafeFiles {

    /**
     * Écrit d'abord à côté, puis remplace le fichier : si le jeu se ferme en pleine écriture,
     * l'ancienne version reste intacte.
     */
    @Throws(IOException::class)
    fun write(file: File, text: String) {
        val target = file.absoluteFile
        target.parentFile.mkdirs()
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeText(text)
        try {
            Files.move(
                tmp.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING
            )
        } catch (_: IOException) {
            // Remplacement direct refusé (certains disques, ou fichier déjà ouvert sous Windows)
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

    /**
     * Met de côté un fichier illisible (`nom_corrupt_<date>.bak.json`) au lieu de le laisser être
     * écrasé par un fichier vide. Renvoie la copie, ou null si elle n'a pas pu être faite.
     */
    fun setAside(file: File): File? {
        return try {
            val target = file.absoluteFile
            val date = SimpleDateFormat("yyyyMMdd_HHmmss").format(Date())
            val backup = File(target.parentFile, "${target.nameWithoutExtension}_corrupt_$date.bak.${target.extension}")
            Files.move(target.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING)
            println("Unreadable file ${target.name} kept as ${backup.name}")
            backup
        } catch (e: IOException) {
            println("Failed to back up ${file.name}: ${e.message}")
            null
        }
    }
}
