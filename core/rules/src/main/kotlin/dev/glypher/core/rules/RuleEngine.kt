package dev.glypher.core.rules

import dev.glypher.core.model.AllOf
import dev.glypher.core.model.Always
import dev.glypher.core.model.AnyOf
import dev.glypher.core.model.AttributeEquals
import dev.glypher.core.model.BatteryBetween
import dev.glypher.core.model.ContextKey
import dev.glypher.core.model.LookVariant
import dev.glypher.core.model.Shuffle
import dev.glypher.core.model.Condition
import dev.glypher.core.model.ContextIs
import dev.glypher.core.model.DaysOfWeek
import dev.glypher.core.model.DisplayMode
import dev.glypher.core.model.DurationPolicy
import dev.glypher.core.model.FromApp
import dev.glypher.core.model.FromWho
import dev.glypher.core.model.Not
import dev.glypher.core.model.EventKey
import dev.glypher.core.model.OnApp
import dev.glypher.core.model.OnEvent
import dev.glypher.core.model.Profile
import dev.glypher.core.model.Rule
import dev.glypher.core.model.TimeWindow
import dev.glypher.core.model.WhileApp
import dev.glypher.core.model.WhileContext
import dev.glypher.core.model.AppIds
import dev.glypher.core.model.Trigger

/** One thing on the matrix: a scene, why it is there, and since when (for animation continuity). */
data class Display(
    val sceneId: String,
    /** Null for the profile's idle scene. */
    val ruleId: String?,
    val since: Long,
    /** The app this is about (who sent the message, is calling or playing), when there is one. */
    val app: String? = null,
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
    /** The look chosen when it started; it doesn't change half way. */
    val sceneId: String? = null,
    /** Earlier notifications still waiting: it stays until they are gone too (UntilDismissed only). */
    val alsoWaiting: Set<String> = emptySet(),
)

/** Everything the engine remembers between evaluations. Immutable; each evaluation returns a new one. */
data class EngineState(
    val activations: Map<String, Activation> = emptyMap(),
    /** When each rule last stopped showing; drives cooldown. */
    val lastEndedAt: Map<String, Long> = emptyMap(),
    /** Rules currently displayed and since when; drives minDisplay and animation continuity. */
    val shownSince: Map<String, Long> = emptyMap(),
    val idleSince: Long? = null,
    /** Rules (and the idle scene) that were active last time; tells a new start from one that goes on. */
    val active: Set<String> = emptySet(),
    /** How often each has started; picks the next look for "a new one every time". */
    val starts: Map<String, Long> = emptyMap(),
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
        /** Local time in minutes since 1970, for looks that change by the hour or day. */
        localMinute: Long = 0,
    ): Evaluation {
        val activations = previous.activations.toMutableMap()
        val lastEndedAt = previous.lastEndedAt.toMutableMap()
        val trace = ArrayList<RuleTrace>(profile.rules.size)
        val starts = previous.starts.toMutableMap()
        fun started(key: String) { if (key !in previous.active) starts[key] = (starts[key] ?: -1) + 1 }

        // 1. Expire or dismiss existing activations.
        activations.values.toList().forEach { a ->
            val expired = a.expiresAt != null && now >= a.expiresAt
            val keys = a.alsoWaiting + listOfNotNull(a.dismissKey)
            val left = keys - dismissedKeys
            when {
                expired || keys.isNotEmpty() && left.isEmpty() -> activations.remove(a.ruleId)
                left.size < keys.size && a.expiresAt == null -> activations[a.ruleId] = a.copy(dismissKey = a.dismissKey?.takeIf { it in left } ?: left.last(), alsoWaiting = left)
                a.dismissKey in dismissedKeys -> activations.remove(a.ruleId)
            }
        }
        // Forget activations of rules that no longer exist.
        val ruleIds = profile.rules.map { it.id }.toSet()
        activations.keys.retainAll(ruleIds)

        // 2. Determine which rules are active, in priority order.
        data class Candidate(val rule: Rule, val since: Long, val sceneId: String, val app: String?)
        val candidates = ArrayList<Candidate>()
        val claimed = HashSet<ContextEvent>()

        for (rule in profile.rules) {
            if (!rule.enabled) {
                trace += RuleTrace(rule.id, RuleStatus.DISABLED, "Rule is switched off")
                continue
            }
            when (val trigger = rule.trigger) {
                is WhileContext, is WhileApp, Always -> {
                    val contextOk = when (trigger) {
                        is WhileContext -> snapshot.isActive(trigger.context)
                        is WhileApp -> AppIds.state(trigger.app, trigger.state) in snapshot.apps
                        else -> true
                    }
                    val conditionsOk = conditionsHold(rule.conditions, snapshot, event = null)
                    val shownAt = previous.shownSince[rule.id]
                    val held = shownAt != null && now < shownAt + rule.action.minDisplayMs
                    val choice = if (contextOk && conditionsOk || held) variantFor(rule, snapshot, null) else null
                    val look = { started(rule.id); choice?.sceneId ?: lookOf(rule, starts, localMinute) }
                    when {
                        choice != null && choice.sceneId == null -> trace += RuleTrace(rule.id, RuleStatus.CONDITIONS_FALSE, "Set to show nothing for ${choice.label}")
                        contextOk && conditionsOk -> candidates += Candidate(rule, shownAt ?: now, look(), appOf(rule, snapshot, event = null))
                        held -> candidates += Candidate(rule, shownAt, look(), appOf(rule, snapshot, event = null))
                        !contextOk -> trace += RuleTrace(rule.id, RuleStatus.INACTIVE, "${nameOf(trigger)} is not active")
                        else -> trace += RuleTrace(rule.id, RuleStatus.CONDITIONS_FALSE, "Conditions not met")
                    }
                }
                is OnEvent, is OnApp -> {
                    val matching = newEvents.filter { e ->
                        starts(trigger, e) && e !in claimed && conditionsHold(rule.conditions, snapshot, e) && variantFor(rule, snapshot, e).let { it == null || it.sceneId != null }
                    }
                    if (rule.exclusive) claimed += matching
                    val existing = activations[rule.id]
                    val coolingUntil = lastEndedAt[rule.id]?.plus(rule.action.cooldownMs)
                    val coolingDown = existing == null && coolingUntil != null && now < coolingUntil
                    if (matching.isNotEmpty() && !coolingDown) {
                        val event = matching.last()
                        started(rule.id)
                        val look = variantFor(rule, snapshot, event)?.sceneId ?: lookOf(rule, starts, localMinute)
                        activations[rule.id] = Activation(
                            ruleId = rule.id,
                            startedAt = existing?.startedAt ?: now,
                            expiresAt = expiryFor(rule, look, now),
                            dismissKey = event.dismissKey,
                            // What a message says is only needed to choose a rule; don't hold on to it.
                            event = event.copy(attributes = event.attributes - ContextEvent.TITLE - ContextEvent.TEXT),
                            sceneId = look,
                            alsoWaiting = if (rule.action.duration == DurationPolicy.UntilDismissed) existing?.let { it.alsoWaiting + listOfNotNull(it.dismissKey) }.orEmpty() else emptySet(),
                        )
                    }
                    val activation = activations[rule.id]
                    when {
                        activation != null -> candidates += Candidate(rule, activation.startedAt, activation.sceneId ?: rule.action.sceneId, appOf(rule, snapshot, activation.event))
                        coolingDown -> trace += RuleTrace(rule.id, RuleStatus.COOLDOWN, "Cooling down until $coolingUntil")
                        else -> trace += RuleTrace(rule.id, RuleStatus.INACTIVE, "No ${nameOf(trigger)} event")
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

        if (baseCandidate == null && profile.idleSceneId != null) started(Profile.IDLE_KEY)
        val idleSceneId = profile.idleSceneId?.let { id -> pick(Profile.IDLE_KEY, profile.idleShuffle, starts, localMinute) ?: id }
        val idleSince = if (baseCandidate == null && idleSceneId != null) previous.idleSince ?: now else null
        val base = when {
            baseCandidate != null -> Display(baseCandidate.sceneId, baseCandidate.rule.id, baseCandidate.since, baseCandidate.app)
            idleSceneId != null && idleSince != null -> Display(idleSceneId, null, idleSince)
            else -> null
        }
        // Overlays are drawn bottom-to-top, so the highest priority goes last.
        val overlays = shownOverlays.reversed().map { Display(it.sceneId, it.rule.id, it.since, it.app) }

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
            state = EngineState(
                activations, lastEndedAt, shownSince, idleSince,
                // Idle "starts" when it comes back on screen; rules when their moment begins, shown or not.
                active = candidates.mapTo(HashSet()) { it.rule.id }.also { if (idleSince != null) it += Profile.IDLE_KEY },
                starts = starts.filterKeys { it in ruleIds || it == Profile.IDLE_KEY },
            ),
            trace = trace,
        )
    }

    private fun starts(trigger: Trigger, e: ContextEvent) = when (trigger) {
        is OnEvent -> e.key == trigger.event
        is OnApp -> e.key == EventKey.CUSTOM && e.sourcePackage == trigger.app && e.attributes[ContextEvent.MOMENT] == trigger.moment
        else -> false
    }

    private fun nameOf(trigger: Trigger) = when (trigger) {
        is WhileContext -> trigger.context.name
        is OnEvent -> trigger.event.name
        is WhileApp -> trigger.state
        is OnApp -> trigger.moment
        Always -> "Always"
    }

    private fun lookOf(rule: Rule, starts: Map<String, Long>, localMinute: Long) = pick(rule.id, rule.action.shuffle, starts, localMinute) ?: rule.action.sceneId

    private fun pick(key: String, shuffle: Shuffle?, starts: Map<String, Long>, localMinute: Long): String? = shuffle?.let {
        LookPicker.pick(key, it.sceneIds, if (it.everyMinutes <= 0) starts[key] ?: 0 else LookPicker.slotAt(localMinute, it.everyMinutes))
    }

    /** The app or person look that applies right now, if any. */
    private fun variantFor(rule: Rule, snapshot: ContextSnapshot, event: ContextEvent?): LookVariant? {
        if (rule.action.variants.isEmpty()) return null
        val context = (rule.trigger as? WhileContext)?.context
        val person = event?.attributes?.get(ContextEvent.PERSON) ?: snapshot.values["call.name"].takeIf { context == ContextKey.CALL_RINGING || context == ContextKey.CALL_ACTIVE }
        val app = event?.sourcePackage ?: when (context) {
            ContextKey.MEDIA_PLAYING -> snapshot.values["media.app"]
            ContextKey.LIVE_PROGRESS -> snapshot.values["progress.app"]
            else -> null
        }
        // People first: "Sam" is more specific than "WhatsApp".
        return rule.action.variants.firstOrNull { it.match == LookVariant.Match.PERSON && person != null && it.value.trim().equals(person.trim(), ignoreCase = true) }
            ?: rule.action.variants.firstOrNull { it.match == LookVariant.Match.APP && it.value == app }
    }

    /** The app behind [rule] right now: the event's sender, or whoever is calling, playing or delivering. */
    private fun appOf(rule: Rule, snapshot: ContextSnapshot, event: ContextEvent?): String? = event?.sourcePackage ?: when ((rule.trigger as? WhileContext)?.context) {
        ContextKey.CALL_RINGING, ContextKey.CALL_ACTIVE -> snapshot.values["call.app"]
        ContextKey.MEDIA_PLAYING -> snapshot.values["media.app"]
        ContextKey.LIVE_PROGRESS -> snapshot.values["progress.app"]
        else -> null
    }

    private fun expiryFor(rule: Rule, sceneId: String, now: Long): Long? = when (val d = rule.action.duration) {
        DurationPolicy.WhileActive -> now + maxOf(defaultEventDurationMs, rule.action.minDisplayMs)
        is DurationPolicy.ForMillis -> now + maxOf(d.millis, rule.action.minDisplayMs)
        // An intro plays before the loops start, so the activation lasts that much longer.
        is DurationPolicy.Loops -> now + (sceneCycleMs(sceneId) ?: defaultEventDurationMs) * d.count.coerceIn(1, 1_000) +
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
            is FromWho -> WhoMatcher.matches(
                condition,
                app = event?.sourcePackage ?: snapshot.values["call.app"].takeIf { event == null },
                person = if (event != null) event.attributes[ContextEvent.PERSON] else snapshot.values["call.name"],
                chat = event?.attributes?.get(ContextEvent.CHAT), title = event?.attributes?.get(ContextEvent.TITLE), text = event?.attributes?.get(ContextEvent.TEXT),
            )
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
