package dev.glypher.engine

import android.os.Handler
import android.os.Looper
import dev.glypher.core.model.AppIds
import dev.glypher.core.model.ContextKey
import dev.glypher.core.model.EventKey
import dev.glypher.core.rules.CallDesk
import dev.glypher.core.rules.ContextEvent
import dev.glypher.core.rules.ContextSnapshot
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The single place context sources report into and the director reads from.
 *
 * Real sources set [ContextKey]s and values; the in-app simulator sets *overrides* that win over
 * real state, so rules can be tested without making calls or plugging in a charger.
 */
class ContextHub(private val monotonicClock: () -> Long) {

    private val real = MutableStateFlow(ContextSnapshot())
    private val simulated = MutableStateFlow<Map<ContextKey, Boolean>>(emptyMap())
    private val simulatedValues = HashMap<ContextKey, Map<String, String>>()
    private val _snapshot = MutableStateFlow(ContextSnapshot())

    /** Effective snapshot: real state with simulator overrides applied. */
    val snapshot: StateFlow<ContextSnapshot> = _snapshot.asStateFlow()

    private val _events = MutableSharedFlow<ContextEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<ContextEvent> = _events.asSharedFlow()

    private val _dismissals = MutableSharedFlow<String>(extraBufferCapacity = 64)
    val dismissals: SharedFlow<String> = _dismissals.asSharedFlow()

    private val main = Handler(Looper.getMainLooper())

    /** Calls from telephony and from apps, joined into the call contexts. Use on the main thread. */
    val calls = CallDesk(
        onState = { s ->
            // The name first, so a person's own ringtone glyph is right from the first frame.
            setValues(mapOf("call.name" to s.name, "call.app" to s.app))
            setActive(ContextKey.CALL_ACTIVE, s.active)
            setActive(ContextKey.CALL_RINGING, s.ringing)
        },
        onOver = { answered, name, app ->
            emitNow { ContextEvent(if (answered) EventKey.CALL_ENDED else EventKey.CALL_MISSED, it, app, attributes = name?.let { n -> mapOf(ContextEvent.PERSON to n) }.orEmpty()) }
        },
        later = { ms, run -> main.postDelayed(run, ms) },
    )

    /** Telephony tells us about phone calls; otherwise the phone app's notification has to do. */
    @Volatile var telephonyHeard = false

    /** Some rule looks for words, so notification events have to carry their text. */
    @Volatile var wantsText = false

    /** The user's music players, see `MediaPlayers`. */
    @Volatile var mediaChoices: Map<String, Boolean> = emptyMap()
        set(value) { field = value; main.post { mediaChanged?.invoke() } }

    /** Set by the notification listener while it is connected: looks at the players again. */
    @Volatile var mediaChanged: (() -> Unit)? = null

    /** Somebody who wrote or called lately. */
    data class Sender(val name: String, val app: String, val photo: android.graphics.Bitmap? = null)

    /** Names in the user's People & apps rules, compared without case. Their pictures are kept, see `Faces`. */
    @Volatile var chosenNames: Set<String> = emptySet()

    private val _senders = MutableStateFlow<List<Sender>>(emptyList())

    /** Offered when choosing people, newest first. In memory only; gone when the app is closed. */
    val senders: StateFlow<List<Sender>> = _senders.asStateFlow()

    fun met(name: String, app: String, photo: android.graphics.Bitmap? = null) = _senders.update { list ->
        val before = list.firstOrNull { it.name == name && it.app == app }
        (listOf(Sender(name, app, photo ?: before?.photo)) + list.filterNot { it === before }).take(MAX_SENDERS)
    }

    /** What the phone itself reports, whatever the simulator pretends. */
    fun real(key: ContextKey): Boolean = real.value.isActive(key)

    val simulatorOverrides: StateFlow<Map<ContextKey, Boolean>> = simulated.asStateFlow()

    fun setActive(key: ContextKey, active: Boolean) {
        real.update { s -> s.copy(active = if (active) s.active + key else s.active - key) }
        publish()
    }

    fun setValues(values: Map<String, String?>) {
        real.update { s ->
            val next = s.values.toMutableMap()
            values.forEach { (k, v) -> if (v == null) next.remove(k) else next[k] = v }
            s.copy(values = next)
        }
        publish()
    }

    /** What connected apps say: states as `AppIds.state`, values under their full names. */
    fun setApps(states: Set<String>, values: Map<String, String>) {
        real.update { s -> s.copy(apps = states, values = s.values.filterKeys { !AppIds.isApp(it) && !it.startsWith(AppIds.LIVE) } + values) }
        publish()
    }

    fun setBattery(level: Int?) {
        real.update { it.copy(batteryLevel = level) }
        setValues(mapOf("battery.level" to level?.toString()))
    }

    fun setTime(minuteOfDay: Int, dayOfWeek: Int) {
        real.update { it.copy(minuteOfDay = minuteOfDay, dayOfWeek = dayOfWeek) }
        publish()
    }

    fun emit(event: ContextEvent) {
        _events.tryEmit(event)
    }

    fun emitNow(event: (now: Long) -> ContextEvent) = emit(event(monotonicClock()))

    fun dismiss(key: String) {
        _dismissals.tryEmit(key)
    }

    /**
     * Simulator: force a context on/off; null removes the override. [values] are sample template
     * values (song title, percent...) that apply while the override is on, so scenes look real.
     */
    @Synchronized
    fun simulate(key: ContextKey, active: Boolean?, values: Map<String, String> = emptyMap()) {
        if (active == true) simulatedValues[key] = values else simulatedValues.remove(key)
        simulated.update { if (active == null) it - key else it + (key to active) }
        publish()
    }

    private val _simulatedBattery = MutableStateFlow<Int?>(null)
    val simulatedBattery: StateFlow<Int?> = _simulatedBattery.asStateFlow()

    /** Simulator: pretend the battery is at [level]; null goes back to the real one. */
    @Synchronized
    fun simulateBattery(level: Int?) {
        _simulatedBattery.value = level
        publish()
    }

    @Synchronized
    fun clearSimulation() {
        simulatedValues.clear()
        _simulatedBattery.value = null
        simulated.value = emptyMap()
        publish()
    }

    private fun publish() {
        val r = real.value
        val overrides = simulated.value
        val active = (r.active + overrides.filterValues { it }.keys) - overrides.filterValues { !it }.keys
        val values = simulatedValues.values.fold(r.values) { acc, v -> acc + v }
        val battery = _simulatedBattery.value
        _snapshot.value = r.copy(
            active = active, batteryLevel = battery ?: r.batteryLevel,
            values = if (battery == null) values else values + ("battery.level" to battery.toString()),
        )
    }

    private companion object { const val MAX_SENDERS = 40 }
}
