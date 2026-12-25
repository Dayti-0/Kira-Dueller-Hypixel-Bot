package best.spaghetcodes.kira.bot.control

import best.spaghetcodes.kira.bot.player.Movement
import best.spaghetcodes.kira.utils.Clock
import best.spaghetcodes.kira.utils.RandomUtils
import best.spaghetcodes.kira.utils.Task
import best.spaghetcodes.kira.utils.Tasks

/** Petite danse accroupie après une victoire. La recherche de partie attend qu'elle soit finie. */
object Celebration {

    private val steps = ArrayList<Task>()
    private var endsAt = 0L

    fun start() {
        cancel()
        var delay = 0
        val cycles = RandomUtils.randomIntInRange(4, 6)
        for (cycle in 1..cycles) {
            steps += Tasks.session.after(delay, Movement::startSneaking)
            delay += RandomUtils.randomIntInRange(70, 140)
            steps += Tasks.session.after(delay, Movement::stopSneaking)
            if (cycle < cycles) delay += RandomUtils.randomIntInRange(60, 110)
        }
        endsAt = Clock.now() + delay + 200
    }

    fun cancel() {
        if (steps.isEmpty()) return
        steps.forEach(Task::cancel)
        steps.clear()
        endsAt = 0L
        Movement.stopSneaking()
    }

    fun remainingMs(): Int = (endsAt - Clock.now()).coerceAtLeast(0L).toInt()
}
