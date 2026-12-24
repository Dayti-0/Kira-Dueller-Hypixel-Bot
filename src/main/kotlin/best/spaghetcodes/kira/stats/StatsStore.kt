package best.spaghetcodes.kira.stats

import best.spaghetcodes.kira.stats.StatsManager.StatsSnapshot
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

    fun load(): Map<String, StatsSnapshot> {
        val json = try {
            if (!file.exists()) return emptyMap()
            file.readText()
        } catch (e: IOException) {
            println("Failed to load stats: ${e.message}")
            return emptyMap()
        }

        return try {
            val type = object : TypeToken<Map<String, StatsSnapshot?>>() {}.type
            val loaded: Map<String, StatsSnapshot?>? = gson.fromJson(json, type)
            loaded.orEmpty().mapNotNull { (category, stats) -> stats?.let { category to it } }.toMap()
        } catch (e: RuntimeException) {
            println("Failed to load stats: ${e.message}")
            // Sans cette copie, la partie suivante écraserait tout l'historique
            SafeFiles.setAside(file)
            emptyMap()
        }
    }

    fun save(stats: Map<String, StatsSnapshot>) {
        try {
            SafeFiles.write(file, gson.toJson(stats))
        } catch (e: Exception) {
            println("Failed to save stats: ${e.message}")
        }
    }
}
