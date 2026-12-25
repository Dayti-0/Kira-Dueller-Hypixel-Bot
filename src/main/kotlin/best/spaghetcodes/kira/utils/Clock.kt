package best.spaghetcodes.kira.utils

/**
 * Heure du mod, en millisecondes.
 *
 * Elle part de l'heure du système au lancement puis suit une horloge qui ne recule jamais : un
 * changement d'heure ou une synchronisation de Windows en pleine partie ne fausse plus les délais.
 */
object Clock {

    private const val NANOS_PER_MS = 1_000_000L

    private val origin = System.currentTimeMillis() - System.nanoTime() / NANOS_PER_MS

    fun now(): Long = origin + System.nanoTime() / NANOS_PER_MS
}
