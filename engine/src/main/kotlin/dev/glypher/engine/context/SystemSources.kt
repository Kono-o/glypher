package dev.glypher.engine.context

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.database.ContentObserver
import android.location.LocationManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import dev.glypher.core.model.ContextKey
import dev.glypher.core.model.EventKey
import dev.glypher.core.rules.ContextEvent
import dev.glypher.engine.ContextHub
import dev.glypher.engine.safely

/** Dark theme, battery saver and location being switched on and off. */
class SystemModesSource : ContextSource {
    override val name = "Theme, power saver & location"
    private var receiver: BroadcastReceiver? = null
    private var callbacks: ComponentCallbacks? = null

    override fun start(context: Context, hub: ContextHub) {
        fun Configuration.dark() = uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        var dark = context.resources.configuration.dark()
        hub.setActive(ContextKey.DARK_THEME, dark)
        callbacks = object : ComponentCallbacks {
            override fun onConfigurationChanged(c: Configuration) {
                if (c.dark() == dark) return
                dark = c.dark()
                hub.setActive(ContextKey.DARK_THEME, dark)
                hub.emitNow { ContextEvent(if (dark) EventKey.DARK_ON else EventKey.DARK_OFF, it) }
            }
            @Deprecated("Deprecated in Java")
            override fun onLowMemory() = Unit
        }.also(context::registerComponentCallbacks)

        val power = context.getSystemService(PowerManager::class.java)
        val location = context.getSystemService(LocationManager::class.java)
        hub.setActive(ContextKey.POWER_SAVER, power?.isPowerSaveMode == true)
        var locating = location?.isLocationEnabled
        receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) = when (intent.action) {
                PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> {
                    val on = power?.isPowerSaveMode == true
                    if (on != hub.real(ContextKey.POWER_SAVER)) hub.emitNow { ContextEvent(if (on) EventKey.POWER_SAVER_ON else EventKey.POWER_SAVER_OFF, it) }
                    hub.setActive(ContextKey.POWER_SAVER, on)
                }
                else -> {
                    val on = location?.isLocationEnabled
                    if (on != null && locating != null && on != locating) hub.emitNow { ContextEvent(if (on) EventKey.LOCATION_ON else EventKey.LOCATION_OFF, it) }
                    locating = on
                }
            }
        }.also {
            val filter = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED).apply { addAction(LocationManager.MODE_CHANGED_ACTION) }
            ContextCompat.registerReceiver(context, it, filter, ContextCompat.RECEIVER_EXPORTED)
        }
    }

    override fun stop(context: Context) {
        receiver?.let { safely("unregister $name") { context.unregisterReceiver(it) } }
        callbacks?.let(context::unregisterComponentCallbacks)
        receiver = null
        callbacks = null
    }
}

/**
 * Photos, videos and screenshots, noticed the moment the phone files them. Android tells any app
 * *that* something was added; Glypher never opens, lists or names the files, so it needs no
 * permission to your pictures.
 */
class GallerySource : ContextSource {
    override val name = "Photos & videos"
    private var observer: ContentObserver? = null

    override fun start(context: Context, hub: ContextHub) {
        var lastImage = 0L
        var lastVideo = 0L
        observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean, uris: Collection<Uri>, flags: Int) {
                if (flags and ContentResolver.NOTIFY_DELETE != 0 || flags and ContentResolver.NOTIFY_INSERT == 0) return
                val now = SystemClock.elapsedRealtime()
                val video = uris.any { "/video/" in it.path.orEmpty() }
                // One shot arrives as several changes while it is being processed.
                if (now - (if (video) lastVideo else lastImage) < SETTLE_MS) return
                if (video) lastVideo = now else lastImage = now
                val camera = hub.real(ContextKey.CAMERA_IN_USE)
                hub.emitNow { ContextEvent(if (video) EventKey.VIDEO_SAVED else if (camera) EventKey.PHOTO_TAKEN else EventKey.IMAGE_SAVED, it) }
            }
        }.also { o ->
            safely("watch the gallery") {
                context.contentResolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, o)
                context.contentResolver.registerContentObserver(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, o)
            }
        }
    }

    override fun stop(context: Context) {
        observer?.let(context.contentResolver::unregisterContentObserver)
        observer = null
    }

    private companion object { const val SETTLE_MS = 900L }
}

/** Which screen is in front, for telling a code scanner from a camera. Only with usage access. */
object Foreground {
    private val SCANNER = Regex("qr|barcode|scanner|codescan", RegexOption.IGNORE_CASE)

    fun allowed(context: Context): Boolean =
        context.getSystemService(AppOpsManager::class.java)?.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED

    fun isScanner(context: Context): Boolean {
        if (!allowed(context)) return false
        val usage = context.getSystemService(UsageStatsManager::class.java) ?: return false
        val now = System.currentTimeMillis()
        val events = usage.queryEvents(now - 20_000, now + 1_000) ?: return false
        val event = UsageEvents.Event()
        var front: String? = null
        while (events.getNextEvent(event)) if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) front = "${event.packageName}/${event.className}"
        return front?.let(SCANNER::containsMatchIn) == true
    }
}
