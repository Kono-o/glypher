package dev.glypher.engine

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.ln

/**
 * Auto dimming: the light sensor reports only when the room light changes (no polling), and the matrix
 * follows it, from a quarter in the dark to full in daylight. Off, it stops listening and gives 1.
 */
internal class AmbientLight(context: Context, private val apply: (Float) -> Unit) : SensorEventListener {
    private val sensors = context.getSystemService(SensorManager::class.java)
    private val light = sensors?.getDefaultSensor(Sensor.TYPE_LIGHT)
    private val _level = MutableStateFlow(1f)
    val level: StateFlow<Float> = _level.asStateFlow()

    var enabled = false
        set(on) {
            if (field == on) return
            field = on
            if (on && light != null) sensors?.registerListener(this, light, SensorManager.SENSOR_DELAY_NORMAL)
            else { sensors?.unregisterListener(this); set(1f) }
        }

    override fun onSensorChanged(e: SensorEvent) {
        // Lux spans 0 to tens of thousands; the eye hears it as a log. 1 lux → 0.25, ~1000 lux and up → 1.
        val lux = e.values.firstOrNull() ?: return
        val k = (0.25f + 0.75f * (ln(1.0 + lux) / ln(1000.0)).toFloat()).coerceIn(0.25f, 1f)
        // Steps of a twentieth, so tiny flickers in the reading don't keep re-sending the picture.
        set((k * 20).toInt() / 20f)
    }

    private fun set(k: Float) { if (_level.value != k) { _level.value = k; apply(k) } }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
