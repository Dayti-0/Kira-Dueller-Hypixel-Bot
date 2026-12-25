package best.spaghetcodes.kira.utils

import java.util.PriorityQueue

/**
 * Tâche prévue dans une [TaskQueue]. [cancel] l'empêche de se lancer, ou de se répéter.
 */
class Task internal constructor(
    internal var dueAt: Long,
    internal val period: Long,
    internal val order: Long,
    internal val action: () -> Unit
) {
    @Volatile
    var isCancelled = false
        private set

    /** Vrai tant que la tâche doit encore se lancer : ni faite, ni annulée. */
    @Volatile
    var isPending = true
        internal set

    fun cancel() {
        isCancelled = true
        isPending = false
    }
}

/**
 * Actions différées ou répétées, toutes exécutées par celui qui appelle [runDue].
 *
 * Avant, chaque délai créait son propre thread, qui modifiait le jeu pendant que Minecraft
 * l'affichait. Ici, le jeu vide la file lui-même à chaque image : plus aucun accès simultané,
 * et [clear] arrête d'un coup tout ce qui était prévu.
 *
 * L'ajout et l'annulation peuvent venir de n'importe quel thread (le réseau, par exemple).
 */
class TaskQueue(
    private val clock: () -> Long,
    private val onError: (Exception) -> Unit
) {
    private val waiting = PriorityQueue<Task>(16, compareBy<Task>({ it.dueAt }, { it.order }))
    private var running: List<Task> = emptyList()
    private var nextOrder = 0L

    /** Lance [action] dans [delayMs] millisecondes, au plus tôt au prochain passage de [runDue]. */
    fun after(delayMs: Long, action: () -> Unit): Task = add(delayMs, 0L, action)

    fun after(delayMs: Int, action: () -> Unit): Task = after(delayMs.toLong(), action)

    /** Lance [action] au prochain passage : sert à revenir sur le thread du jeu. */
    fun post(action: () -> Unit): Task = after(0L, action)

    /** Lance [action] dans [delayMs], puis à nouveau [periodMs] après chaque exécution. */
    fun every(periodMs: Long, delayMs: Long = periodMs, action: () -> Unit): Task {
        require(periodMs > 0) { "Période invalide : $periodMs ms" }
        return add(delayMs, periodMs, action)
    }

    /** Exécute ce qui est arrivé à échéance. Ce qui est ajouté pendant l'exécution attend le passage suivant. */
    fun runDue() {
        val now = clock()
        val due = takeDue(now)
        if (due.isEmpty()) return

        for (task in due) {
            if (task.isCancelled) continue
            task.isPending = task.period > 0L
            try {
                task.action()
            } catch (e: Exception) {
                onError(e)
            }
            if (task.period > 0L && !task.isCancelled) reschedule(task)
        }
        synchronized(this) { running = emptyList() }
    }

    /** Annule tout, y compris ce qui restait à faire dans le passage en cours. */
    @Synchronized
    fun clear() {
        waiting.forEach(Task::cancel)
        waiting.clear()
        running.forEach(Task::cancel)
    }

    /** Nombre de tâches encore prévues. */
    @get:Synchronized
    val size: Int
        get() = waiting.count { !it.isCancelled }

    @Synchronized
    private fun add(delayMs: Long, period: Long, action: () -> Unit): Task {
        val task = Task(clock() + delayMs.coerceAtLeast(0L), period, nextOrder++, action)
        waiting.add(task)
        return task
    }

    @Synchronized
    private fun takeDue(now: Long): List<Task> {
        if (waiting.isEmpty() || waiting.peek().dueAt > now) return emptyList()
        val due = ArrayList<Task>()
        while (waiting.isNotEmpty() && waiting.peek().dueAt <= now) due.add(waiting.poll())
        running = due
        return due
    }

    @Synchronized
    private fun reschedule(task: Task) {
        task.dueAt = clock() + task.period
        waiting.add(task)
    }
}
