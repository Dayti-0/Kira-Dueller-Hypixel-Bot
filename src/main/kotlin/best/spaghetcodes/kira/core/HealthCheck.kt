package best.spaghetcodes.kira.core

/** Un point vérifié par [Diagnostics], montré sur la page « Diagnostic » et dans le rapport. */
class HealthCheck(val state: State, val title: String, val detail: String) {
    enum class State { OK, INFO, WARNING }
}
