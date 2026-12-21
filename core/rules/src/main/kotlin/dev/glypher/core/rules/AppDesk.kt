package dev.glypher.core.rules

import dev.glypher.core.model.AppEvent
import dev.glypher.core.model.AppIds
import dev.glypher.core.model.AppPack
import dev.glypher.core.model.AppTimer
import dev.glypher.core.model.AppValue

/** The answer to a call from an app. [code] goes over the wire, so it never changes. */
enum class AppReply(val code: String) {
    OK("ok"),
    /** The user hasn't been asked yet. */
    ASK("ask"),
    /** The user said no, or switched the app off. */
    DENIED("denied"),
    NO_PACK("no_pack"),
    UNKNOWN_EVENT("unknown_event"),
    UNKNOWN_VALUE("unknown_value"),
    BAD_VALUE("bad_value"),
    BAD_GLYPH("bad_glyph"),
    /** Starting a moment, or playing a state. */
    WRONG_KIND("wrong_kind"),
    SLOW_DOWN("slow_down"),
    UNKNOWN_CALL("unknown_call"),
}

/**
 * What connected apps have told us: which of their states are on, until when, and their values. Pure
 * bookkeeping on wall-clock time; who may call at all is decided before anything gets here. Calls
 * come from binder threads, so everything is synchronized.
 */
class AppDesk(
    private val pack: (owner: String) -> AppPack?,
    private val now: () -> Long,
    private val onChange: (states: Set<String>, values: Map<String, String>) -> Unit,
    private val onMoment: (owner: String, moment: String) -> Unit,
) {
    /** [ends] is the time limit; [timer] a value whose end also ends it. */
    data class Running(val owner: String, val event: String, val ends: Long, val timer: String? = null, val then: String? = null)

    private val running = LinkedHashMap<String, Running>()
    /** owner → value id → text (a timer in `AppTimer`'s form). */
    private val values = HashMap<String, MutableMap<String, String>>()
    private val buckets = HashMap<String, Bucket>()

    private class Bucket(var tokens: Double, var at: Long)

    @Synchronized
    fun moment(owner: String, event: String, sent: Map<String, String> = emptyMap()): AppReply {
        val (e, bad) = check(owner, event, AppEvent.Kind.MOMENT, sent)
        if (e == null) return bad
        put(owner, sent)
        publish()
        onMoment(owner, e.id)
        return AppReply.OK
    }

    /** Starting a state that is already on just refreshes its time limit. */
    @Synchronized
    fun start(owner: String, event: String, sent: Map<String, String> = emptyMap()): AppReply {
        val (e, bad) = check(owner, event, AppEvent.Kind.STATE, sent)
        if (e == null) return bad
        put(owner, sent)
        running[AppIds.state(owner, e.id)] = Running(owner, e.id, now() + e.maxMinutes.coerceIn(1, MAX_MINUTES) * 60_000L, e.endsWith, e.then)
        publish()
        return AppReply.OK
    }

    @Synchronized
    fun update(owner: String, sent: Map<String, String>): AppReply {
        val pack = pack(owner) ?: return AppReply.NO_PACK
        if (!allowance(owner)) return AppReply.SLOW_DOWN
        problem(pack, sent)?.let { return it }
        put(owner, sent)
        publish()
        return AppReply.OK
    }

    /** [event] = null stops everything of [owner]. Never refused: an app must always be able to tidy up. */
    @Synchronized
    fun stop(owner: String, event: String?): AppReply {
        if (event != null && pack(owner)?.event(event) == null) return AppReply.UNKNOWN_EVENT
        running.values.removeAll { it.owner == owner && (event == null || it.event == event) }
        publish()
        return AppReply.OK
    }

    /** The app is gone or switched off. */
    @Synchronized
    fun forget(owner: String) {
        running.values.removeAll { it.owner == owner }
        values.remove(owner)
        buckets.remove(owner)
        publish()
    }

    /** Ends what has run its time. Returns when to look again, or null when nothing is waiting. */
    @Synchronized
    fun sweep(): Long? {
        val t = now()
        val over = running.values.filter { t >= endOf(it) }
        for (r in over) {
            running.remove(AppIds.state(r.owner, r.event))
            // Only a timer that ran out is an ending worth showing; hitting the time limit isn't. And
            // not one found long after the fact, because the phone slept through it.
            val end = timerEnd(r)
            if (r.then != null && end != null && t >= end && t - end < STALE_MS) onMoment(r.owner, r.then)
        }
        if (over.isNotEmpty()) publish()
        return running.values.minOfOrNull(::endOf)
    }

    @Synchronized fun isOn(owner: String, event: String): Boolean = AppIds.state(owner, event) in running

    @Synchronized fun valuesOf(owner: String): Map<String, String> = values[owner].orEmpty().toMap()

    /** Everything that should survive the process, one line each. */
    @Synchronized
    fun save(): String = (running.values.map { listOf("s", it.owner, it.event, "${it.ends}") } +
        values.flatMap { (o, m) -> m.map { (k, v) -> listOf("v", o, k, v) } }).joinToString("\n") { it.joinToString("\t") }

    @Synchronized
    fun load(text: String) {
        for (line in text.split('\n')) {
            val (kind, owner, id, rest) = line.split('\t', limit = 4).takeIf { it.size == 4 } ?: continue
            val pack = pack(owner) ?: continue
            if (kind == "v" && pack.value(id) != null) values.getOrPut(owner) { HashMap() }[id] = rest
            val e = pack.event(id) ?: continue
            if (kind == "s") running[AppIds.state(owner, id)] = Running(owner, id, rest.toLongOrNull() ?: continue, e.endsWith, e.then)
        }
        sweep()
        publish()
    }

    private fun timerEnd(r: Running): Long? = r.timer?.let { AppTimer.endOf(values[r.owner]?.get(it)) }
    private fun endOf(r: Running): Long = minOf(r.ends, timerEnd(r) ?: Long.MAX_VALUE)

    private fun check(owner: String, event: String, kind: AppEvent.Kind, sent: Map<String, String>): Pair<AppEvent?, AppReply> {
        val pack = pack(owner) ?: return null to AppReply.NO_PACK
        if (!allowance(owner)) return null to AppReply.SLOW_DOWN
        val e = pack.event(event) ?: return null to AppReply.UNKNOWN_EVENT
        if (e.kind != kind) return null to AppReply.WRONG_KIND
        problem(pack, sent)?.let { return null to it }
        return e to AppReply.OK
    }

    private fun problem(pack: AppPack, sent: Map<String, String>): AppReply? {
        for ((id, text) in sent) {
            val v = pack.value(id) ?: return AppReply.UNKNOWN_VALUE
            val ok = text.isEmpty() || when (v.kind) {
                AppValue.Kind.TIMER -> AppTimer.isValid(text)
                AppValue.Kind.NUMBER -> text.toDoubleOrNull()?.isFinite() == true
                AppValue.Kind.TEXT -> true
            }
            if (!ok) return AppReply.BAD_VALUE
        }
        return null
    }

    private fun put(owner: String, sent: Map<String, String>) {
        if (sent.isEmpty()) return
        val mine = values.getOrPut(owner) { HashMap() }
        for ((id, text) in sent) {
            val clean = text.filterNot(Char::isISOControl).take(MAX_TEXT)
            // 12.0 is how a language prints it, not what anyone wants to read.
            mine[id] = if (pack(owner)?.value(id)?.kind == AppValue.Kind.NUMBER) clean.removeSuffix(".0") else clean
        }
    }

    /** A few calls a second for as long as you like, with room for a burst. */
    private fun allowance(owner: String): Boolean {
        val t = now()
        val b = buckets.getOrPut(owner) { Bucket(BURST, t) }
        b.tokens = minOf(BURST, b.tokens + (t - b.at).coerceAtLeast(0) / 1000.0 * PER_SECOND)
        b.at = t
        if (b.tokens < 1) return false
        b.tokens--
        return true
    }

    private fun publish() = onChange(
        running.keys.toSet(),
        values.flatMap { (owner, mine) -> val p = pack(owner); mine.mapNotNull { (id, text) -> p?.value(id)?.takeIf { text.isNotEmpty() }?.let { AppIds.value(owner, it) to text } } }.toMap(),
    )

    companion object {
        const val MAX_MINUTES = 1_440
        const val MAX_TEXT = 120
        const val BURST = 30.0
        const val PER_SECOND = 10.0
        const val STALE_MS = 60_000L
    }
}
