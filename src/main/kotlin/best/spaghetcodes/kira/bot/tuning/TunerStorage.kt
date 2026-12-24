package best.spaghetcodes.kira.bot.tuning

import best.spaghetcodes.kira.kira
import best.spaghetcodes.kira.utils.SafeFiles
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.io.IOException

/**
 * Lecture et écriture des fichiers d'apprentissage, communes à tous les tuners.
 */
internal object TunerStorage {

    private val fallbackGson: Gson by lazy { Gson() }

    /** Le Gson du mod, ou un Gson à part quand Minecraft n'est pas lancé (tests). */
    val gson: Gson
        get() = try {
            kira.gson
        } catch (_: Throwable) {
            fallbackGson
        }

    fun file(name: String): File = File(directory(), name)

    private fun directory(): File {
        return try {
            kira.tunerDir
        } catch (_: Throwable) {
            File(File(File(System.getProperty("user.home"), ".kira"), "config"), "Kira/Tuner")
        }
    }

    inline fun <reified T> parse(json: String): T? =
        gson.fromJson<T>(json, object : TypeToken<T>() {}.type)

    /**
     * Essaie chaque lecteur (format actuel d'abord, puis les anciens) et garde le premier qui
     * comprend le fichier. Si aucun n'y arrive, le fichier est mis de côté au lieu d'être écrasé.
     */
    fun <T : Any> load(file: File, vararg readers: (String) -> T?): T? {
        val json = try {
            if (!file.exists()) return null
            file.readText()
        } catch (e: IOException) {
            println("Failed to read ${file.name}: ${e.message}")
            return null
        }
        if (json.isBlank()) return null

        for (reader in readers) {
            try {
                reader(json)?.let { return it }
            } catch (_: Exception) {
                // Pas ce format-là : on essaie le suivant
            }
        }
        SafeFiles.setAside(file)
        return null
    }

    fun save(file: File, state: Any) {
        try {
            SafeFiles.write(file, gson.toJson(state))
        } catch (e: Exception) {
            println("Failed to save ${file.name}: ${e.message}")
        }
    }
}
