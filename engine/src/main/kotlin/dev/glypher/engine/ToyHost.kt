package dev.glypher.engine

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MutableFrame
import dev.glypher.core.toys.Buzz
import dev.glypher.core.toys.Sense
import dev.glypher.core.toys.Sides
import dev.glypher.core.toys.Smoother
import dev.glypher.core.toys.Toy
import dev.glypher.core.toys.ToyBox
import dev.glypher.core.toys.ToyInfo
import dev.glypher.core.toys.ToyInput
import dev.glypher.core.toys.Way
import dev.glypher.glyph.MatrixChannel
import dev.glypher.glyph.MatrixDriver
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.log10
import kotlin.math.sqrt

/** What the toy on screen is showing. */
data class ToyState(
    val info: ToyInfo,
    val frame: Frame = Frame.BLANK,
    val readout: String = "",
    /** Set once a round is over. */
    val finished: Int? = null,
    /** The phone was turned over, so the matrix is what's being looked at. */
    val faceDown: Boolean = false,
)

/**
 * Runs one toy at a time: sensors and touches in, frames and vibrations out, 30 times a second.
 *
 * Opening a toy is the user asking for the matrix, so unlike glyphs its frames are shown even when
 * another Always-on Glyph Toy is selected. That ends the moment the toy or the app is closed.
 */
class ToyHost(
    private val context: Context,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
    private val driver: MatrixDriver,
    private val brightness: () -> Float,
    private val onFinished: (toy: ToyInfo, score: Int) -> Unit,
    private val onReleased: () -> Unit,
) {
    private val _state = MutableStateFlow<ToyState?>(null)
    val state: StateFlow<ToyState?> = _state.asStateFlow()

    /** True while frames are being sent, so the director keeps its hands off the matrix. */
    val playing: StateFlow<Boolean> get() = _playing
    private val _playing = MutableStateFlow(false)

    @Volatile var haptics = true

    private var toy: Toy? = null
    private var info: ToyInfo? = null
    private var job: Job? = null
    private val feel = Feel()

    private val lock = Any()
    private val taps = ArrayList<Pair<Int, Int>>()
    private val swipes = ArrayList<Way>()
    private val keys = ArrayList<Way>()
    @Volatile private var held = false

    fun tap(x: Int, y: Int) = synchronized(lock) { taps += x to y }
    fun swipe(way: Way) = synchronized(lock) { swipes += way }
    fun key(way: Way) = synchronized(lock) { keys += way }
    fun hold(on: Boolean) { held = on }

    /** Starts [id] afresh. */
    @Synchronized
    fun open(id: String, options: Map<String, String> = emptyMap()) {
        val next = ToyBox.byId(id) ?: return
        pause()
        info = next
        toy = next.start(options)
        _state.value = ToyState(next)
        resume()
    }

    /** Picks up where [pause] left off. Does nothing without an open toy. */
    @Synchronized
    fun resume() {
        val toy = toy ?: return
        val info = info ?: return
        if (job != null) return
        synchronized(lock) { taps.clear(); swipes.clear(); keys.clear() }
        feel.start(info.senses)
        driver.acquire()
        _playing.value = true
        job = scope.launch(dispatcher) { run(toy, info) }
    }

    /** Lets go of the matrix and the sensors but keeps the round, e.g. while another app is in front. */
    @Synchronized
    fun pause() {
        job?.cancel() ?: return
        job = null
        feel.stop()
        _playing.value = false
        driver.clear(MatrixChannel.APP)
        driver.release()
        onReleased()
    }

    @Synchronized
    fun close() {
        pause()
        toy = null
        info = null
        _state.value = null
    }

    private suspend fun run(toy: Toy, info: ToyInfo) {
        var last = SystemClock.elapsedRealtimeNanos()
        var over = toy.finished != null
        var rest = feel.settle()
        var side = feel.faceDown
        var said = ""
        var saidAt = 0L
        var settleAt = last + 500_000_000L
        while (scope.isActive) {
            val now = SystemClock.elapsedRealtimeNanos()
            val dt = ((now - last) / 1e9).coerceIn(0.001, 0.1)
            last = now
            // At the start, and after being turned over, however the phone is held counts as level.
            if (feel.faceDown != side) { side = feel.faceDown; settleAt = now + 600_000_000L }
            if (now > settleAt) { rest = feel.settle(); settleAt = Long.MAX_VALUE }
            val input = synchronized(lock) {
                feel.input(dt, now / 1e9, rest, taps.toList(), swipes.toList(), keys.toList(), held).also { taps.clear(); swipes.clear(); keys.clear() }
            }
            try {
                toy.step(input)
                val canvas = MutableFrame()
                toy.draw(canvas)
                val frame = canvas.toFrame()
                driver.submit(MatrixChannel.APP, frame, brightness())
                toy.takeBuzzes().forEach(feel::buzz)
                val finished = toy.finished
                if (finished != null && !over) onFinished(info, finished)
                over = finished != null
                // Digits that change thirty times a second can't be read.
                if (now - saidAt > 180_000_000L || finished != null) { toy.readout.let { if (it != said) { said = it; saidAt = now } } }
                _state.value = ToyState(info, frame, said, finished, side)
            } catch (e: RuntimeException) {
                android.util.Log.e("Glypher", "Toy ${info.id} failed; stopping it", e)
                scope.launch { close() }
                return
            }
            delay((FRAME_NS - (SystemClock.elapsedRealtimeNanos() - now)).coerceAtLeast(1_000_000) / 1_000_000)
        }
    }

    /** Sensors, microphone and vibration motor. Only what the open toy needs is switched on. */
    private inner class Feel : SensorEventListener {
        private val sensors = context.getSystemService(SensorManager::class.java)
        private val vibrator = context.getSystemService(Vibrator::class.java)
        private var thread: HandlerThread? = null
        private var recorder: AudioRecord? = null

        // Pull of gravity in phone coordinates, in g, and the hardest jolt since it was last read.
        @Volatile private var gx = 0.0
        @Volatile private var gy = -0.6
        @Volatile private var gz = -0.8
        @Volatile private var jolt = 0.0
        private val calmX = Smoother(); private val calmY = Smoother(); private val calmZ = Smoother()
        private var gravityAt = 0L
        private var sides = Sides()
        @Volatile private var heading: Double? = null
        @Volatile private var lux: Double? = null
        @Volatile private var magnet: Double? = null
        @Volatile private var loudness: Double? = null
        @Volatile var faceDown = false
            private set
        private var lastBuzz = 0L

        fun start(senses: Set<Sense>) {
            sides = Sides()
            faceDown = false
            val handler = Handler(HandlerThread("toy-sensors").also { it.start(); thread = it }.looper)
            fun listen(type: Int) = sensors.getDefaultSensor(type)?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME, handler) }
            listen(Sensor.TYPE_GRAVITY)
            listen(Sensor.TYPE_LINEAR_ACCELERATION)
            if (Sense.HEADING in senses) listen(Sensor.TYPE_ROTATION_VECTOR)
            if (Sense.LIGHT in senses) listen(Sensor.TYPE_LIGHT)
            if (Sense.MAGNET in senses) listen(Sensor.TYPE_MAGNETIC_FIELD)
            if (Sense.SOUND in senses) hear()
        }

        fun stop() {
            sensors.unregisterListener(this)
            thread?.quitSafely(); thread = null
            recorder?.let { r -> recorder = null; runCatching { r.stop() }; r.release() }
            heading = null; lux = null; magnet = null; loudness = null
        }

        /** How far the matrix leans when held the way it is now, so that counts as level in games. */
        fun settle(): Double = (-gy).coerceIn(0.0, 0.75)

        fun input(dt: Double, now: Double, rest: Double, taps: List<Pair<Int, Int>>, swipes: List<Way>, keys: List<Way>, held: Boolean): ToyInput {
            val back = faceDown
            val hit = jolt
            jolt = 0.0
            return ToyInput(
                dt, now, tiltX = if (back) -gx else gx, tiltY = -gy, tiltZ = if (back) gz else -gz, shake = hit,
                taps, swipes, keys, held, rest, back, heading, lux, magnet, loudness,
            )
        }

        override fun onSensorChanged(e: SensorEvent) {
            when (e.sensor.type) {
                // The sensor reports the push of the table, which is the pull of gravity turned round.
                Sensor.TYPE_GRAVITY -> {
                    val dt = (e.timestamp - gravityAt) / 1e9
                    gravityAt = e.timestamp
                    gx = calmX.next(-e.values[0] / G, dt); gy = calmY.next(-e.values[1] / G, dt); gz = calmZ.next(-e.values[2] / G, dt)
                    faceDown = sides.next(gz, e.timestamp / 1e9)
                }
                Sensor.TYPE_LINEAR_ACCELERATION -> {
                    // The motor shakes the sensor too; don't let a toy set itself off.
                    if (SystemClock.elapsedRealtime() - lastBuzz < 40) return
                    jolt = maxOf(jolt, sqrt((e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2]).toDouble()) / G)
                }
                Sensor.TYPE_ROTATION_VECTOR -> {
                    val m = FloatArray(9).also { SensorManager.getRotationMatrixFromVector(it, e.values) }
                    heading = (Math.toDegrees(SensorManager.getOrientation(m, FloatArray(3))[0].toDouble()) + 360) % 360
                }
                Sensor.TYPE_LIGHT -> lux = e.values[0].toDouble()
                Sensor.TYPE_MAGNETIC_FIELD -> magnet = sqrt((e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2]).toDouble())
            }
        }

        override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit

        /** Loudness only: each buffer is measured and overwritten, never kept. */
        @SuppressLint("MissingPermission")
        private fun hear() {
            if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
            val rate = 16_000
            val size = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(2_048)
            val r = try {
                AudioRecord(MediaRecorder.AudioSource.UNPROCESSED, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size)
            } catch (e: IllegalArgumentException) { return }
            if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); return }
            recorder = r
            runCatching { r.startRecording() }.onFailure { recorder = null; r.release(); return }
            scope.launch {
                val buffer = ShortArray(640)
                while (recorder === r) {
                    val n = r.read(buffer, 0, buffer.size, AudioRecord.READ_NON_BLOCKING)
                    if (n > 0) {
                        var sum = 0.0
                        for (k in 0 until n) sum += buffer[k].toDouble() * buffer[k]
                        loudness = 20 * log10((sqrt(sum / n) / 32_768).coerceAtLeast(1e-5))
                    }
                    delay(20)
                }
            }
        }

        fun buzz(b: Buzz) {
            if (!haptics) return
            val now = SystemClock.elapsedRealtime()
            if (b == Buzz.TICK && now - lastBuzz < 28) return
            lastBuzz = now
            vibrator.vibrate(EFFECTS.getValue(b))
        }
    }

    private companion object {
        const val G = 9.80665
        const val FRAME_NS = 33_000_000L
        val EFFECTS = mapOf(
            Buzz.TICK to VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK),
            Buzz.CLICK to VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK),
            Buzz.THUD to VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK),
            Buzz.WIN to VibrationEffect.createWaveform(longArrayOf(0, 25, 60, 25, 60, 60), intArrayOf(0, 110, 0, 170, 0, 255), -1),
            Buzz.LOSE to VibrationEffect.createWaveform(longArrayOf(0, 90, 50, 180), intArrayOf(0, 220, 0, 120), -1),
        )
    }
}
