package dev.glypher.app

import android.app.Application
import dev.glypher.engine.GlypherRuntime

class GlypherApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Build the object graph early so system-bound services find it ready.
        GlypherRuntime.get(this)
    }
}
