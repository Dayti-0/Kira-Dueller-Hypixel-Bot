package best.spaghetcodes.kira.core

import best.spaghetcodes.kira.utils.Clock
import org.apache.logging.log4j.LogManager

/**
 * Journal du mod : tout part dans le fichier latest.log de Minecraft, et les dernières lignes sont
 * gardées en mémoire pour la page « Diagnostic » et le rapport à copier.
 *
 * Une même erreur qui se répète (vingt fois par seconde, par exemple) n'est écrite qu'une fois par
 * [REPEAT_WINDOW_MS].
 */
object KiraLog {

    enum class Level { DEBUG, INFO, WARN, ERROR }

    data class Entry(val time: Long, val level: Level, val message: String)

    private const val CAPACITY = 250
    private const val REPEAT_WINDOW_MS = 10_000L

    private val logger = LogManager.getLogger("Kira")
    private val entries = ArrayDeque<Entry>(CAPACITY)
    private val lastSeen = HashMap<String, Long>()

    var errorCount = 0
        private set

    fun debug(message: String) = write(Level.DEBUG, message, null)

    fun info(message: String) = write(Level.INFO, message, null)

    fun warn(message: String, error: Throwable? = null) = write(Level.WARN, message, error)

    fun error(message: String, error: Throwable? = null) = write(Level.ERROR, message, error)

    @Synchronized
    fun recent(): List<Entry> = entries.toList()

    @Synchronized
    private fun write(level: Level, message: String, error: Throwable?) {
        val text = if (error == null) message else "$message ($error)"
        if (level == Level.ERROR) errorCount++
        if (error != null && isRepeat(text, error)) return

        if (entries.size == CAPACITY) entries.removeFirst()
        entries.addLast(Entry(System.currentTimeMillis(), level, text))

        when (level) {
            Level.DEBUG -> logger.debug(message)
            Level.INFO -> logger.info(message)
            Level.WARN -> if (error == null) logger.warn(message) else logger.warn(message, error)
            Level.ERROR -> if (error == null) logger.error(message) else logger.error(message, error)
        }
    }

    private fun isRepeat(text: String, error: Throwable): Boolean {
        val now = Clock.now()
        val key = text + error.stackTrace.firstOrNull()
        val previous = lastSeen[key]
        if (previous != null && now - previous < REPEAT_WINDOW_MS) return true
        if (lastSeen.size > CAPACITY) lastSeen.clear()
        lastSeen[key] = now
        return false
    }
}
