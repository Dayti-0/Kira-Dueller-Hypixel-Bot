package best.spaghetcodes.kira.gametest

import java.util.concurrent.TimeUnit

/**
 * De vraies touches et de vrais clics, envoyés à la fenêtre du jeu par le système avec xdotool : ils
 * suivent le même chemin que ceux d'un joueur.
 */
object RealInput {

    private val window by lazy { run("search", "--onlyvisible", "--name", "^Minecraft").lines().last { it.isNotBlank() } }

    const val LEFT = 1
    const val RIGHT = 3

    fun press(vararg keys: String) {
        run("key", "--delay", "60", *keys)
    }

    fun type(text: String) {
        run("type", "--delay", "60", text)
    }

    /** [x] et [y] sont en pixels, depuis le coin en haut à gauche de l'image du jeu. */
    fun click(x: Int, y: Int) {
        run("mousemove", "--window", window, "$x", "$y", "sleep", "0.1", "click", "1")
    }

    /** Enfonce [button] et le garde ainsi jusqu'à [release]. */
    fun hold(button: Int) {
        run("mousedown", "$button")
    }

    fun release(button: Int) {
        run("mouseup", "$button")
    }

    private fun run(vararg arguments: String): String {
        val process = ProcessBuilder("xdotool", *arguments).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        check(process.waitFor(10, TimeUnit.SECONDS) && process.exitValue() == 0) { "xdotool ${arguments.toList()} : $output" }
        return output
    }
}
