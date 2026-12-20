package dev.glypher.engine.context

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import dev.glypher.core.model.AllOf
import dev.glypher.core.model.AnyOf
import dev.glypher.core.model.Condition
import dev.glypher.core.model.ContextIs
import dev.glypher.core.model.ContextKey
import dev.glypher.core.model.EventKey
import dev.glypher.core.model.Not
import dev.glypher.core.model.OnEvent
import dev.glypher.core.model.Rule
import dev.glypher.core.model.WhileContext
import dev.glypher.core.rules.ContextEvent
import dev.glypher.core.rules.GestureDetector
import dev.glypher.engine.ContextHub

/** True for rules that start on, or depend on, shaking or turning the phone over. */
internal fun Rule.needsMotion(): Boolean = when (val t = trigger) {
    is OnEvent -> t.event in GESTURES
    is WhileContext -> t.context == ContextKey.FACE_DOWN
    else -> false
} || conditions.needsMotion()

private val GESTURES = setOf(EventKey.SHAKE_SIDEWAYS, EventKey.SHAKE_UP_DOWN, EventKey.FLIPPED_FACE_DOWN, EventKey.FLIPPED_FACE_UP)

private fun Condition?.needsMotion(): Boolean = when (this) {
    is AllOf -> conditions.any { it.needsMotion() }
    is AnyOf -> conditions.any { it.needsMotion() }
    is Not -> condition.needsMotion()
    is ContextIs -> context == ContextKey.FACE_DOWN
    else -> false
}

/**
 * Shakes and flips from the ordinary (non-wake-up) accelerometer. It never keeps the phone awake:
 * once the processor sleeps, samples stop, so gestures work while the phone is in use or still awake.
 */
class MotionSource : ContextSource {
    override val name = "Motion"
    private var needed = false
    private var context: Context? = null
    private var hub: ContextHub? = null
    private var listener: SensorEventListener? = null

    @Synchronized
    fun setNeeded(value: Boolean) {
        needed = value
        refresh()
    }

    @Synchronized
    override fun start(context: Context, hub: ContextHub) {
        this.context = context
        this.hub = hub
        refresh()
    }

    @Synchronized
    override fun stop(context: Context) {
        unregister()
        this.context = null
        hub = null
    }

    private fun refresh() {
        val c = context ?: return
        val h = hub ?: return
        if (!needed) return unregister()
        if (listener != null) return
        val sm = c.getSystemService(SensorManager::class.java) ?: return
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER, false) ?: return
        val detector = GestureDetector()
        listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val gestures = detector.sample(e.timestamp / 1_000_000, e.values[0], e.values[1], e.values[2])
                detector.faceDown?.let { down -> if (h.snapshot.value.isActive(ContextKey.FACE_DOWN) != down) h.setActive(ContextKey.FACE_DOWN, down) }
                gestures.forEach { key -> h.emitNow { ContextEvent(key, it) } }
            }
            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
        }.also { sm.registerListener(it, sensor, SAMPLE_US) }
    }

    private fun unregister() {
        listener?.let { l ->
            context?.getSystemService(SensorManager::class.java)?.unregisterListener(l)
            hub?.setActive(ContextKey.FACE_DOWN, false)
        }
        listener = null
    }

    private companion object { const val SAMPLE_US = 40_000 }
}
