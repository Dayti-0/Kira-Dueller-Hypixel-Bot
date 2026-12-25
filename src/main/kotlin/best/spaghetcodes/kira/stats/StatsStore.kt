package best.spaghetcodes.kira.stats

import best.spaghetcodes.kira.core.KiraLog
import best.spaghetcodes.kira.utils.SafeFiles
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import java.io.File
import java.io.IOException

/**
 * Lecture et écriture de stats.json.
 */
internal class StatsStore(private val file: File) {

    private val gson = GsonBuilder().setPrettyPrinting().create()

    fun load(): Map<String, WinLoss> {
        val json = try {
            if (!file.exists()) return emptyMap()
            file.readText()
        } catch (e: IOException) {
            KiraLog.error("Lecture des statistiques impossible", e)
            return emptyMap()
        }

        return try {
            val type = object : TypeToken<Map<String, WinLoss?>>() {}.type
            val loaded: Map<String, WinLoss?>? = gson.fromJson(json, type)
            loaded.orEmpty().mapNotNull { (category, stats) -> stats?.let { category to it } }.toMap()
        } catch (e: RuntimeException) {
            KiraLog.error("Statistiques illisibles", e)
            // Sans cette copie, la partie suivante écraserait tout l'historique
            SafeFiles.setAside(file)
            emptyMap()
        }
    }

    fun save(stats: Map<String, WinLoss>) {
        try {
            SafeFiles.write(file, gson.toJson(stats))
        } catch (e: IOException) {
            KiraLog.error("Écriture des statistiques impossible", e)
        }
    }
}
