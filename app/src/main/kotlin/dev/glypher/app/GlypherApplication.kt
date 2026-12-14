package dev.glypher.app

import android.app.Application
import android.app.NotificationManager
import dev.glypher.engine.GlypherRuntime

class GlypherApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Build the object graph early so system-bound services find it ready.
        GlypherRuntime.get(this)
        // Builds before 2026-12-15 ran a foreground service with an "engine" channel. Glypher posts
        // no notifications any more, so drop the leftover channel from App info.
        getSystemService(NotificationManager::class.java)?.deleteNotificationChannel("engine")
    }
}
