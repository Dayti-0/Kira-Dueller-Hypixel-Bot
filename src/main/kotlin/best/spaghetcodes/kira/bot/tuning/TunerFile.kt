package best.spaghetcodes.kira.bot.tuning

import best.spaghetcodes.kira.core.KiraLog
import best.spaghetcodes.kira.utils.SafeFiles
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import java.io.File
import java.io.IOException

/** Ce qu'une valeur a donné : nombre de parties et somme des notes. */
internal class SavedResult(val value: Double, val games: Double, val reward: Double)

internal class SavedTuner(
    val games: Int,
    val wins: Int,
    val reward: Double,
    val results: Map<String, List<SavedResult>>
)

/**
 * Lecture et écriture des fichiers d'apprentissage.
 *
 * Les fichiers des versions précédentes sont repris avec un poids limité : elles notaient une partie
 * d'après le bilan de toute la session au lieu de son propre résultat. L'original est gardé à côté.
 */
internal object TunerFile {

    private const val VERSION = 5

    /** Poids maximal, en parties, de tout ce qu'un ancien fichier dit d'un réglage. */
    private const val MAX_OLD_GAMES = 30.0

    fun read(file: File): SavedTuner? = readJson(file) { root ->
        if (root["version"].asInt == VERSION) parse(root) else parseOld(root).also { SafeFiles.keepCopy(file) }
    }

    fun toJson(saved: SavedTuner): String {
        val params = JsonObject()
        for ((key, results) in saved.results) {
            if (results.isEmpty()) continue
            val lines = JsonArray()
            for (result in results) {
                val line = JsonArray()
                listOf(result.value, result.games, result.reward).forEach { line.add(JsonPrimitive(it)) }
                lines.add(line)
            }
            params.add(key, lines)
        }
        val root = JsonObject()
        root.addProperty("version", VERSION)
        root.addProperty("games", saved.games)
        root.addProperty("wins", saved.wins)
        root.addProperty("reward", saved.reward)
        root.add("params", params)
        return Gson().toJson(root)
    }

    private fun parse(root: JsonObject): SavedTuner {
        val results = root["params"].asJsonObject.entrySet().associate { (key, lines) ->
            key to lines.asJsonArray.map { line ->
                val (value, games, reward) = line.asJsonArray.map { it.asDouble }
                SavedResult(value, games, reward)
            }
        }
        return SavedTuner(root["games"].asInt, root["wins"].asInt, root["reward"].asDouble, results)
    }

    private fun parseOld(root: JsonObject): SavedTuner {
        val results = root["params"].asJsonObject.entrySet().associate { (key, param) ->
            val old = oldResults(param.asJsonObject).filter { it.games > 0 }
            val weight = minOf(1.0, MAX_OLD_GAMES / old.sumOf { it.games }.coerceAtLeast(1.0))
            key to old.map { SavedResult(it.value, it.games * weight, it.reward.coerceIn(0.0, it.games) * weight) }
        }
        return SavedTuner(0, 0, 0.0, results)
    }

    /** Les trois façons d'écrire les essais d'un réglage avant la version 5. */
    private fun oldResults(param: JsonObject): List<SavedResult> {
        val values = param["values"] ?: return emptyList()
        // { "a": { "value": 3.5, "plays": 12, "totalReward": 7.0 }, … }
        if (values.isJsonObject) return values.asJsonObject.entrySet().map { oldResult(it.value.asJsonObject) }
        // [ { "value": 3.5, "plays": 12, "totalReward": 7.0 }, … ]
        val list = values.asJsonArray
        if (list.any { it.isJsonObject }) return list.map { oldResult(it.asJsonObject) }
        // [ 3.5, … ] avec les parties et les notes à part, dans le même ordre
        val bandit = param["bandit"]?.takeIf { it.isJsonObject }?.asJsonObject ?: return emptyList()
        val plays = bandit["plays"].asJsonArray
        val rewards = bandit["rewards"].asJsonArray
        return list.take(minOf(plays.size(), rewards.size())).mapIndexed { i, value ->
            SavedResult(value.asDouble, plays[i].asDouble, rewards[i].asDouble)
        }
    }

    private fun oldResult(entry: JsonObject) =
        SavedResult(entry["value"].asDouble, entry["plays"].asDouble, entry["totalReward"].asDouble)
}

/** Lit un fichier de l'apprentissage. Rend null s'il n'y en a pas, ou s'il est illisible : il est alors mis de côté. */
internal fun <T> readJson(file: File, parse: (JsonObject) -> T): T? {
    val text = try {
        if (!file.exists()) return null
        file.readText()
    } catch (e: IOException) {
        KiraLog.error("Lecture de ${file.name} impossible", e)
        return null
    }
    if (text.isBlank()) return null
    return try {
        parse(JsonParser().parse(text).asJsonObject)
    } catch (_: RuntimeException) {
        SafeFiles.setAside(file)
        null
    }
}
