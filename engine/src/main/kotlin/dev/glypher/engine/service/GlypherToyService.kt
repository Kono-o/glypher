package dev.glypher.engine.service

import android.app.Service
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import dev.glypher.engine.GlypherRuntime
import dev.glypher.glyph.ToyEvent
import dev.glypher.glyph.ToyEvents

/**
 * Glypher's Always-on Glyph Toy. On the Phone (4a) Pro this is the only toy type third parties get
 * (README: "DEVICE_25111p does not support Glyph Touch and only features AOD toys").
 *
 * The user selects it in Settings > Glyph Interface > Flip to Glyph > Always-on Glyph Toy. While
 * selected, the system binds this service and sends EVENT_AOD about once a minute. We use each
 * tick to wake the director and mirror the current picture on the toy channel. The app channel
 * outranks the AOD toy, so whenever the engine is drawing, the toy content is underneath it.
 */
class GlypherToyService : Service() {

    private val handler = object : Handler(Looper.getMainLooper()) {
        override fun handleMessage(msg: Message) {
            val event = ToyEvents.parse(msg) ?: return super.handleMessage(msg)
            val runtime = GlypherRuntime.get(this@GlypherToyService)
            if (event == ToyEvent.AOD) {
                runtime.director.poke()
                runtime.director.pushToToy()
            }
        }
    }
    private val messenger = Messenger(handler)

    private companion object {
        const val HOLDER = "toy"
    }

    override fun onBind(intent: Intent?): IBinder {
        val runtime = GlypherRuntime.get(this)
        runtime.setToyBound(true)
        runtime.hold(HOLDER)
        runtime.director.pushToToy()
        return messenger.binder
    }

    override fun onUnbind(intent: Intent?): Boolean {
        GlypherRuntime.get(this).apply {
            setToyBound(false)
            release(HOLDER)
        }
        return false
    }
}
