package dev.glypher.glyph

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import com.nothing.ketchum.Common
import com.nothing.ketchum.Glyph
import com.nothing.ketchum.GlyphMatrixFrame
import com.nothing.ketchum.GlyphMatrixManager
import com.nothing.ketchum.GlyphMatrixObject
import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Real driver backed by Nothing's Glyph Matrix SDK (com.nothing.ketchum, SDK 2.0).
 *
 * Design notes (see docs/RESEARCH.md for sources):
 * - `GlyphMatrixManager.getInstance()` is a process-wide singleton, so this driver owns it and
 *   reference-counts users (engine service, AOD toy, studio preview). Nobody else may call unInit().
 * - All SDK calls run on one dedicated thread; [submit] only stores the newest frame per channel
 *   and posts a send, so bursts are conflated (newest frame wins).
 * - Frames go through the documented bitmap pipeline: a 13x13 bitmap in a GlyphMatrixObject at
 *   100% scale / 0° rotation, rendered by GlyphMatrixFrame. SDK 2.0 requires `build(Context)`.
 * - The SDK never confirms illumination; framesSent counts successful hand-offs only.
 * - Connection callbacks carry a generation id so a stale callback after reconnect is ignored.
 */
class NothingMatrixDriver(context: Context) : MatrixDriver {
    private val appContext = context.applicationContext
    private val thread = HandlerThread("glyph-driver").apply { start() }
    private val handler = Handler(thread.looper)

    private val _state = MutableStateFlow(LinkState(LinkStatus.IDLE))
    override val state: StateFlow<LinkState> = _state.asStateFlow()
    private val _mirror = MutableStateFlow(Frame.BLANK)
    override val mirror: StateFlow<Frame> = _mirror.asStateFlow()

    // Confined to [thread].
    private var manager: GlyphMatrixManager? = null
    private var ready = false
    private var refs = 0
    private var generation = 0
    private var reconnectAttempts = 0
    private val pending = HashMap<MatrixChannel, Frame>()
    private val lastSent = HashMap<MatrixChannel, Frame>()
    private val bitmap: Bitmap = Bitmap.createBitmap(MatrixSpec.SIZE, MatrixSpec.SIZE, Bitmap.Config.ARGB_8888)
    private val argb = IntArray(MatrixSpec.CELLS)

    override fun acquire() {
        handler.post { if (refs++ == 0) connect() }
    }

    override fun release() {
        handler.post { if (refs > 0 && --refs == 0) disconnect() }
    }

    override fun submit(channel: MatrixChannel, frame: Frame, brightness: Float) {
        val scaled = Brightness.apply(frame, brightness)
        _mirror.value = scaled
        handler.post {
            pending[channel] = scaled
            flush(channel)
        }
    }

    override fun clear(channel: MatrixChannel) {
        _mirror.value = Frame.BLANK
        handler.post {
            pending.remove(channel)
            lastSent.remove(channel)
            val gm = manager ?: return@post
            if (!ready) return@post
            runCatching {
                when (channel) {
                    MatrixChannel.APP -> gm.closeAppMatrix()
                    MatrixChannel.TOY -> gm.turnOff()
                }
            }.onFailure { Log.w(TAG, "clear($channel) failed", it) }
        }
    }

    override fun invalidate() {
        handler.post { lastSent.clear() }
    }

    private fun flush(channel: MatrixChannel) {
        val frame = pending[channel] ?: return
        val gm = manager
        if (!ready || gm == null) return // re-sent from onConnected
        if (lastSent[channel] == frame) {
            pending.remove(channel)
            return
        }
        val result = runCatching {
            val data = renderForSdk(frame)
            when (channel) {
                MatrixChannel.APP -> gm.setAppMatrixFrame(data)
                MatrixChannel.TOY -> gm.setMatrixFrame(data)
            }
        }
        result.onSuccess {
            pending.remove(channel)
            lastSent[channel] = frame
            _state.update { it.copy(framesSent = it.framesSent + 1, lastError = null) }
        }.onFailure { t ->
            Log.w(TAG, "send on $channel failed", t)
            _state.update { it.copy(lastError = t.message ?: t.javaClass.simpleName) }
            scheduleReconnect()
        }
    }

    private fun renderForSdk(frame: Frame): IntArray {
        for (i in 0 until MatrixSpec.CELLS) {
            val v = frame[i]
            argb[i] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        bitmap.setPixels(argb, 0, MatrixSpec.SIZE, 0, 0, MatrixSpec.SIZE, MatrixSpec.SIZE)
        val obj = GlyphMatrixObject.Builder()
            .setImageSource(bitmap)
            .setPosition(0, 0)
            .setScale(100)
            .setOrientation(0)
            .setBrightness(255)
            .build()
        return GlyphMatrixFrame.Builder().addTop(obj).build(appContext).render()
    }

    private fun connect() {
        val supported = runCatching { Common.is25111p() }.getOrDefault(false)
        if (!supported) {
            _state.value = LinkState(LinkStatus.UNSUPPORTED, "This is not a Nothing Phone (4a) Pro (or the Glyph service is missing)")
            return
        }
        val myGeneration = ++generation
        _state.update { it.copy(status = LinkStatus.CONNECTING, detail = "") }
        try {
            val gm = GlyphMatrixManager.getInstance(appContext)
            manager = gm
            gm.init(object : GlyphMatrixManager.Callback {
                override fun onServiceConnected(name: ComponentName) {
                    handler.post { onConnected(gm, myGeneration) }
                }

                override fun onServiceDisconnected(name: ComponentName) {
                    handler.post {
                        if (myGeneration != generation) return@post
                        ready = false
                        _state.update { it.copy(status = LinkStatus.DISCONNECTED, detail = "Glyph service disconnected") }
                        scheduleReconnect()
                    }
                }
            })
        } catch (t: Throwable) {
            Log.e(TAG, "init failed", t)
            manager = null
            _state.update { it.copy(status = LinkStatus.ERROR, detail = "Could not start the Glyph SDK: ${t.message}") }
        }
    }

    private fun onConnected(gm: GlyphMatrixManager, myGeneration: Int) {
        if (myGeneration != generation) return
        val registered = runCatching { gm.register(Glyph.DEVICE_25111p) }
            .onFailure { Log.e(TAG, "register failed", it) }
            .getOrDefault(false)
        ready = registered
        if (!registered) {
            _state.update { it.copy(status = LinkStatus.ERROR, detail = "The Glyph service refused register(DEVICE_25111p)") }
            return
        }
        reconnectAttempts = 0
        val length = runCatching { Common.getDeviceMatrixLength() }.getOrDefault(-1)
        _state.update { it.copy(status = LinkStatus.CONNECTED, detail = "Registered as ${Glyph.DEVICE_25111p}, matrix $length x $length") }
        lastSent.clear()
        pending.keys.toList().forEach(::flush)
    }

    private fun disconnect() {
        generation++
        ready = false
        runCatching { manager?.unInit() }.onFailure { Log.w(TAG, "unInit failed", it) }
        manager = null
        pending.clear()
        lastSent.clear()
        _state.update { LinkState(LinkStatus.IDLE, framesSent = it.framesSent) }
    }

    private fun scheduleReconnect() {
        if (refs == 0 || reconnectAttempts >= MAX_RECONNECTS) return
        val delay = 500L shl reconnectAttempts++
        handler.postDelayed({
            if (refs > 0 && !ready) {
                runCatching { manager?.unInit() }.onFailure { Log.w(TAG, "unInit before reconnect failed", it) }
                manager = null
                connect()
            }
        }, delay)
    }

    private companion object {
        const val TAG = "GlyphDriver"
        const val MAX_RECONNECTS = 5
    }
}
