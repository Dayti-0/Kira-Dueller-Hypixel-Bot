package best.spaghetcodes.kira.utils

import best.spaghetcodes.kira.core.KiraLog
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Un seul thread, dans l'ordre d'arrivée, pour tout ce qui lit ou écrit des fichiers : le jeu
 * n'attend jamais le disque.
 */
object Background {

    private val executor = ThreadPoolExecutor(1, 1, 30L, TimeUnit.SECONDS, LinkedBlockingQueue()) { work ->
        Thread(work, "Kira-Fichiers").apply { isDaemon = true }
    }.apply { allowCoreThreadTimeOut(true) }

    fun run(action: () -> Unit) {
        executor.execute {
            try {
                action()
            } catch (e: Exception) {
                KiraLog.error("Erreur pendant l'accès à un fichier", e)
            }
        }
    }

    /** Attend que tout soit écrit, au plus [timeoutMs]. Sert à la fermeture du jeu et dans les tests. */
    fun flush(timeoutMs: Long = 5_000L): Boolean = try {
        executor.submit {}.get(timeoutMs, TimeUnit.MILLISECONDS)
        true
    } catch (e: Exception) {
        false
    }
}
