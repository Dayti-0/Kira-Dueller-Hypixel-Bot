package best.spaghetcodes.kira.bot.control

/**
 * Décide quand retenter une connexion perdue : quelques secondes d'abord, puis de plus en plus
 * rarement, et plus du tout après [MAX_ATTEMPTS] essais. Avant, le jeu réessayait sans fin toutes
 * les 30 secondes, même sur un compte banni.
 */
class ReconnectPlan(private val random: (Int, Int) -> Int) {

    var attempts = 0
        private set

    fun reset() {
        attempts = 0
    }

    /** Délai avant le prochain essai, ou null s'il faut abandonner. */
    fun nextDelayMs(serverRestart: Boolean): Int? {
        val attempt = attempts++
        return when {
            attempt >= MAX_ATTEMPTS -> null
            attempt == 0 && serverRestart -> random(400, 800)
            attempt == 0 -> random(5000, 7000)
            else -> WAIT_SECONDS[(attempt - 1).coerceAtMost(WAIT_SECONDS.lastIndex)] * 1000
        }
    }

    companion object {
        const val MAX_ATTEMPTS = 10
        private val WAIT_SECONDS = intArrayOf(30, 30, 60, 60, 120, 120, 300)

        /** Une sanction ne se règle pas en réessayant. */
        fun isBan(reason: String): Boolean {
            val lower = reason.lowercase()
            return "banned" in lower || "banni" in lower || "blocked from logging in" in lower
        }
    }
}
