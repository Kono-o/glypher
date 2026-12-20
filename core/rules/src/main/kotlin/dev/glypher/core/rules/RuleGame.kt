package dev.glypher.core.rules

import dev.glypher.core.model.OnEvent
import dev.glypher.core.model.Rule

/**
 * Starts the game a rule asks for ([dev.glypher.core.model.RuleAction.toyId]) and says when to put
 * it away. Pure: the host opens and closes the toy.
 *
 * - It starts when its rule takes over, and only if no toy is open already: one the user opened
 *   themselves is never replaced.
 * - A rule held by a state (face down, charging…) keeps its game while the state lasts.
 * - A rule started by an event plays one round, which stays up [keepAfterMs] once it's over.
 * - Nothing runs longer than [longestMs], and a game the user closed or swapped is left alone.
 */
class RuleGame(private val keepAfterMs: Long = 4_000, private val longestMs: Long = 15 * 60_000L) {
    sealed interface Step {
        data class Open(val toyId: String) : Step
        data object Close : Step
        data object Stay : Step
    }

    private var ruleId: String? = null
    private var toyId: String? = null
    private var held = false
    private var startedAt = 0L
    private var overAt: Long? = null
    private var lastBase: String? = null

    /** The rule whose game is running, if it was a rule that started it. */
    val running: String? get() = ruleId

    /**
     * [base] is the rule on screen now, [open] the toy open now and [over] whether its round has
     * ended. [allowed] is false while the matrix belongs to someone else.
     */
    fun step(rules: List<Rule>, base: String?, open: String?, over: Boolean, allowed: Boolean, now: Long): Step {
        val arrived = base != lastBase
        lastBase = base
        if (ruleId != null) {
            if (open != toyId) forget()
            else {
                val done = if (held) base != ruleId else if (!over) { overAt = null; false } else now - (overAt ?: now.also { overAt = it }) >= keepAfterMs
                if (done || now - startedAt >= longestMs) { forget(); return Step.Close }
                return Step.Stay
            }
        }
        if (!arrived || base == null || open != null || !allowed) return Step.Stay
        val rule = rules.firstOrNull { it.id == base && it.enabled } ?: return Step.Stay
        val toy = rule.action.toyId ?: return Step.Stay
        ruleId = base; toyId = toy; held = rule.trigger !is OnEvent; startedAt = now; overAt = null
        return Step.Open(toy)
    }

    private fun forget() { ruleId = null; toyId = null; overAt = null }
}
