package dev.glypher.core.rules

import dev.glypher.core.model.AllOf
import dev.glypher.core.model.Always
import dev.glypher.core.model.AnyOf
import dev.glypher.core.model.AttributeEquals
import dev.glypher.core.model.BatteryBetween
import dev.glypher.core.model.Condition
import dev.glypher.core.model.ContextIs
import dev.glypher.core.model.DaysOfWeek
import dev.glypher.core.model.DisplayMode
import dev.glypher.core.model.DurationPolicy
import dev.glypher.core.model.FromApp
import dev.glypher.core.model.Not
import dev.glypher.core.model.OnEvent
import dev.glypher.core.model.Profile
import dev.glypher.core.model.Rule
import dev.glypher.core.model.TimeWindow
import dev.glypher.core.model.WhileContext

/** One thing on the matrix: a scene, why it is there, and since when (for animation continuity). */
data class Display(
    val sceneId: String,
    /** Null for the profile's idle scene. */
    val ruleId: String?,
    val since: Long,
)

/** The engine's answer: a base scene (takeover or idle) plus overlays drawn on top, bottom to top. */
data class Decision(
    val base: Display?,
    val overlays: List<Display>,
) {
    val isOff: Boolean get() = base == null && overlays.isEmpty()
}

/** Activation of an edge-triggered (or held) rule. */
data class Activation(
    val ruleId: String,
    val startedAt: Long,
    /** Null = no time limit (UntilDismissed). */
    val expiresAt: Long?,
    val dismissKey: String?,
    val event: ContextEvent?,
)

/** Everything the engine remembers between evaluations. Immutable; each evaluation returns a new one. */
data class EngineState(
    val activations: Map<String, Activation> = emptyMap(),
    /** When each rule last stopped showing; drives cooldown. */
    val lastEndedAt: Map<String, Long> = emptyMap(),
    /** Rules currently displayed and since when; drives minDisplay and animation continuity. */
    val shownSince: Map<String, Long> = emptyMap(),
    val idleSince: Long? = null,
)

enum class RuleStatus { SHOWING, ACTIVE_HIDDEN, INACTIVE, CONDITIONS_FALSE, COOLDOWN, DISABLED }

/** Why a rule is or is not on screen. Powers the "Why is this showing?" panel. */
data class RuleTrace(val ruleId: String, val status: RuleStatus, val reason: String)

data class Evaluation(val decision: Decision, val state: EngineState, val trace: List<RuleTrace>)

/**
 * Pure, deterministic rule evaluation. See docs/ARCHITECTURE.md "Rule engine" for the semantics.
 *
 * Summary:
 * - Rules are in priority order (index 0 is highest).
 * - [WhileContext] rules are active while their context is active (plus minDisplay hold).
 * - [OnEvent] rules start an activation per matching event; it lasts per the [DurationPolicy].
 * - The highest-priority active TAKEOVER becomes the base; with none, the idle scene is the base.
 * - Active OVERLAY rules with higher priority than the base are drawn on top (at most [maxOverlays]).
 */
class RuleEngine(
    private val maxOverlays: Int = 2,
    /** Duration used for edge-triggered rules with [DurationPolicy.WhileActive]. */
    private val defaultEventDurationMs: Long = 5_000,
    /** Looks up a scene's cycle length for [DurationPolicy.Loops]. */
    private val sceneCycleMs: (sceneId: String) -> Long? = { null },
) {

    fun evaluate(
        profile: Profile,
        snapshot: ContextSnapshot,
        newEvents: List<ContextEvent>,
        dismissedKeys: Set<String>,
        previous: EngineState,
        now: Long,
    ): Evaluation {
        val activations = previous.activations.toMutableMap()
        val lastEndedAt = previous.lastEndedAt.toMutableMap()
        val trace = ArrayList<RuleTrace>(profile.rules.size)

        // 1. Expire or dismiss existing activations.
        activations.values.toList().forEach { a ->
            val expired = a.expiresAt != null && now >= a.expiresAt
            val dismissed = a.dismissKey != null && a.dismissKey in dismissedKeys
            if (expired || dismissed) activations.remove(a.ruleId)
        }
        // Forget activations of rules that no longer exist.
        val ruleIds = profile.rules.map { it.id }.toSet()
        activations.keys.retainAll(ruleIds)

        // 2. Determine which rules are active, in priority order.
        data class Candidate(val rule: Rule, val since: Long)
        val candidates = ArrayList<Candidate>()

        for (rule in profile.rules) {
            if (!rule.enabled) {
                trace += RuleTrace(rule.id, RuleStatus.DISABLED, "Rule is switched off")
                continue
            }
            when (val trigger = rule.trigger) {
                is WhileContext, Always -> {
                    val contextOk = trigger !is WhileContext || snapshot.isActive(trigger.context)
                    val conditionsOk = conditionsHold(rule.conditions, snapshot, event = null)
                    val shownAt = previous.shownSince[rule.id]
                    val held = shownAt != null && now < shownAt + rule.action.minDisplayMs
                    when {
                        contextOk && conditionsOk -> candidates += Candidate(rule, shownAt ?: now)
                        held -> candidates += Candidate(rule, shownAt)
                        !contextOk -> trace += RuleTrace(rule.id, RuleStatus.INACTIVE, "${trigger.context} is not active")
                        else -> trace += RuleTrace(rule.id, RuleStatus.CONDITIONS_FALSE, "Conditions not met")
                    }
                }
                is OnEvent -> {
                    val matching = newEvents.filter { it.key == trigger.event && conditionsHold(rule.conditions, snapshot, it) }
                    val existing = activations[rule.id]
                    val coolingUntil = lastEndedAt[rule.id]?.plus(rule.action.cooldownMs)
                    val coolingDown = existing == null && coolingUntil != null && now < coolingUntil
                    if (matching.isNotEmpty() && !coolingDown) {
                        val event = matching.last()
                        activations[rule.id] = Activation(
                            ruleId = rule.id,
                            startedAt = existing?.startedAt ?: now,
                            expiresAt = expiryFor(rule, now),
                            dismissKey = event.dismissKey,
                            event = event,
                        )
                    }
                    val activation = activations[rule.id]
                    when {
                        activation != null -> candidates += Candidate(rule, activation.startedAt)
                        coolingDown -> trace += RuleTrace(rule.id, RuleStatus.COOLDOWN, "Cooling down until $coolingUntil")
                        else -> trace += RuleTrace(rule.id, RuleStatus.INACTIVE, "No ${trigger.event} event")
                    }
                }
            }
        }

        // 3. Pick the base and overlays.
        val baseIndex = candidates.indexOfFirst { it.rule.action.mode == DisplayMode.TAKEOVER }
        val baseCandidate = candidates.getOrNull(baseIndex)
        val overlaysAboveBase = (if (baseIndex == -1) candidates else candidates.subList(0, baseIndex))
            .filter { it.rule.action.mode == DisplayMode.OVERLAY }
        val shownOverlays = overlaysAboveBase.take(maxOverlays)

        val idleSceneId = profile.idleSceneId
        val idleSince = if (baseCandidate == null && idleSceneId != null) previous.idleSince ?: now else null
        val base = when {
            baseCandidate != null -> Display(baseCandidate.rule.action.sceneId, baseCandidate.rule.id, baseCandidate.since)
            idleSceneId != null && idleSince != null -> Display(idleSceneId, null, idleSince)
            else -> null
        }
        // Overlays are drawn bottom-to-top, so the highest priority goes last.
        val overlays = shownOverlays.reversed().map { Display(it.rule.action.sceneId, it.rule.id, it.since) }

        // 4. Bookkeeping: what is shown now, what stopped showing.
        val shownIds = buildSet {
            baseCandidate?.let { add(it.rule.id) }
            shownOverlays.forEach { add(it.rule.id) }
        }
        val shownSince = shownIds.associateWith { id -> previous.shownSince[id] ?: now }
        // Cooldown counts from the moment a rule stops being shown.
        previous.shownSince.keys.filter { it !in shownIds }.forEach { lastEndedAt[it] = now }

        candidates.forEach { c ->
            val status = if (c.rule.id in shownIds) RuleStatus.SHOWING else RuleStatus.ACTIVE_HIDDEN
            val reason = when {
                status == RuleStatus.SHOWING && c.rule.id == baseCandidate?.rule?.id -> "Highest-priority takeover"
                status == RuleStatus.SHOWING -> "Overlay above the current scene"
                c.rule.action.mode == DisplayMode.OVERLAY && baseIndex != -1 && candidates.indexOf(c) > baseIndex ->
                    "Hidden: '${baseCandidate!!.rule.name}' has higher priority"
                c.rule.action.mode == DisplayMode.OVERLAY -> "Hidden: more than $maxOverlays overlays"
                else -> "Hidden: '${baseCandidate!!.rule.name}' has higher priority"
            }
            trace += RuleTrace(c.rule.id, status, reason)
        }
        val order = profile.rules.withIndex().associate { it.value.id to it.index }
        trace.sortBy { order[it.ruleId] }

        return Evaluation(
            decision = Decision(base, overlays),
            state = EngineState(activations, lastEndedAt, shownSince, idleSince),
            trace = trace,
        )
    }

    private fun expiryFor(rule: Rule, now: Long): Long? = when (val d = rule.action.duration) {
        DurationPolicy.WhileActive -> now + maxOf(defaultEventDurationMs, rule.action.minDisplayMs)
        is DurationPolicy.ForMillis -> now + maxOf(d.millis, rule.action.minDisplayMs)
        // An intro plays before the loops start, so the activation lasts that much longer.
        is DurationPolicy.Loops -> now + (sceneCycleMs(rule.action.sceneId) ?: defaultEventDurationMs) * d.count.coerceIn(1, 1_000) +
            (rule.action.enterSceneId?.let(sceneCycleMs) ?: 0L)
        DurationPolicy.UntilDismissed -> null
    }

    companion object {
        fun conditionsHold(condition: Condition?, snapshot: ContextSnapshot, event: ContextEvent?): Boolean = when (condition) {
            null -> true
            is AllOf -> condition.conditions.all { conditionsHold(it, snapshot, event) }
            is AnyOf -> condition.conditions.any { conditionsHold(it, snapshot, event) }
            is Not -> !conditionsHold(condition.condition, snapshot, event)
            is TimeWindow -> inWindow(snapshot.minuteOfDay, condition.startMinute, condition.endMinute)
            is DaysOfWeek -> snapshot.dayOfWeek in condition.days
            is BatteryBetween -> snapshot.batteryLevel?.let { it in condition.min..condition.max } ?: false
            is ContextIs -> snapshot.isActive(condition.context) == condition.active
            is FromApp -> event?.sourcePackage != null && event.sourcePackage in condition.packages
            is AttributeEquals -> (event?.attributes?.get(condition.key) ?: snapshot.values[condition.key]) == condition.value
        }

        /** Half-open window [start, end) in minutes; wraps past midnight when start > end. */
        fun inWindow(minute: Int, start: Int, end: Int): Boolean = when {
            start == end -> true
            start < end -> minute in start until end
            else -> minute >= start || minute < end
        }
    }
}
