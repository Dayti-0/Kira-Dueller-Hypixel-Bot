package best.spaghetcodes.kira.utils

import best.spaghetcodes.kira.core.KiraLog
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.text.SimpleDateFormat
import java.util.Date

/**
 * Écriture des fichiers du mod (réglages, résultats, apprentissage) sans risque de les perdre.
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

    /** Garde une copie du fichier (`nom_<date>.bak.json`) avant un changement qu'on ne peut pas défaire. */
    fun keepCopy(file: File) {
        try {
            if (file.exists()) file.copyTo(backupOf(file, ""), overwrite = true)
        } catch (e: IOException) {
            KiraLog.error("Copie de ${file.name} impossible", e)
        }
    }

    /**
     * Met de côté un fichier illisible (`nom_corrupt_<date>.bak.json`) au lieu de le laisser être
     * écrasé par un fichier vide. Renvoie la copie, ou null si elle n'a pas pu être faite.
     */
    fun setAside(file: File): File? {
        return try {
            val backup = backupOf(file, "corrupt_")
            Files.move(file.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING)
            KiraLog.warn("Fichier illisible ${file.name} conservé sous le nom ${backup.name}")
            backup
        } catch (e: IOException) {
            KiraLog.error("Copie de ${file.name} impossible", e)
            null
        }
    }

    private fun backupOf(file: File, label: String): File {
        val date = SimpleDateFormat("yyyyMMdd_HHmmss").format(Date())
        return File(file.absoluteFile.parentFile, "${file.nameWithoutExtension}_$label$date.bak.${file.extension}")
    }
}
