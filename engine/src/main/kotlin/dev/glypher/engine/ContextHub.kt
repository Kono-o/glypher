package dev.glypher.engine

import dev.glypher.core.model.ContextKey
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
    private val _snapshot = MutableStateFlow(ContextSnapshot())

    /** Effective snapshot: real state with simulator overrides applied. */
    val snapshot: StateFlow<ContextSnapshot> = _snapshot.asStateFlow()

    private val _events = MutableSharedFlow<ContextEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<ContextEvent> = _events.asSharedFlow()

    private val _dismissals = MutableSharedFlow<String>(extraBufferCapacity = 64)
    val dismissals: SharedFlow<String> = _dismissals.asSharedFlow()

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

    /** Simulator: force a context on/off; null removes the override. */
    fun simulate(key: ContextKey, active: Boolean?) {
        simulated.update { if (active == null) it - key else it + (key to active) }
        publish()
    }

    fun clearSimulation() {
        simulated.value = emptyMap()
        publish()
    }

    private fun publish() {
        val r = real.value
        val overrides = simulated.value
        val active = (r.active + overrides.filterValues { it }.keys) - overrides.filterValues { !it }.keys
        _snapshot.value = r.copy(active = active)
    }
}
