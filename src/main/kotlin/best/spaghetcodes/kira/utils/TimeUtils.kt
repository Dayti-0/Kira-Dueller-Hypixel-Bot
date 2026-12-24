package best.spaghetcodes.kira.utils

import java.util.*

object TimeUtils {

    /**
     * Call a function after delay ms (right away if the delay is negative)
     */
    fun setTimeout(function: () -> Unit, delay: Int): Timer? {
        try {
            val timer = newTimer()
            timer.schedule(
                object : TimerTask() {
                    override fun run() {
                        try {
                            runSafely(function)
                        } finally {
                            // Chaque Timer garde un thread : sans cela, il en restait un par appel
                            timer.cancel()
                        }
                    }
                }, delay.toLong().coerceAtLeast(0L)
            )
            return timer
        } catch (e: Exception) {
            println("Error scheduling timer with ${delay}ms: " + e.message)
        }
        return null
    }

    /**
     * Call a function every interval ms after delay ms
     */
    fun setInterval(function: () -> Unit, delay: Int, interval: Int): Timer? {
        // Vérifié avant de créer le Timer, sinon son thread resterait ouvert pour rien
        if (interval <= 0) {
            println("Error scheduling timer with ${delay}ms delay and ${interval}ms interval")
            return null
        }
        try {
            val timer = newTimer()
            timer.schedule(
                object : TimerTask() {
                    private var failed = false

                    override fun run() {
                        // Une erreur passagère n'arrête plus la répétition, et n'est écrite qu'une fois
                        failed = !runSafely(function, log = !failed) || failed
                    }
                }, delay.toLong().coerceAtLeast(0L), interval.toLong()
            )
            return timer
        } catch (e: Exception) {
            println("Error scheduling timer with ${delay}ms delay and ${interval}ms interval: " + e.message)
        }
        return null
    }

    // Thread « daemon » : il ne retient pas la fermeture du jeu
    private fun newTimer() = Timer("Kira timer", true)

    private fun runSafely(function: () -> Unit, log: Boolean = true): Boolean {
        return try {
            function()
            true
        } catch (e: Exception) {
            if (log) {
                println("Error in timer: $e")
                e.printStackTrace()
            }
            false
        }
    }

}
