package dev.glypher.engine.context

import android.Manifest
import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
import dev.glypher.core.model.ContextKey
import dev.glypher.core.model.EventKey
import dev.glypher.core.rules.CallDesk
import dev.glypher.core.rules.ContextEvent
import dev.glypher.engine.ContextHub
import dev.glypher.engine.safely
import java.time.LocalDateTime
import kotlin.math.abs

/**
 * A producer of context state/events. Sources are started by the engine service and must not do
 * any polling: they register callbacks/receivers and report changes into the [ContextHub].
 */
interface ContextSource {
    val name: String
    /** Runtime permissions required; the source reports itself unavailable without them. */
    val permissions: List<String> get() = emptyList()
    fun start(context: Context, hub: ContextHub)
    fun stop(context: Context)
}

private fun Context.has(permission: String) =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

/** Charging state, plug type, battery level, full/low, fast-charge heuristic. */
class BatterySource : ContextSource {
    override val name = "Battery"
    private var receiver: BroadcastReceiver? = null
    private var wasPlugged: Boolean? = null
    private var wasFull: Boolean? = null
    private var wasLow: Boolean? = null

    override fun start(context: Context, hub: ContextHub) {
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                val pct = if (level >= 0) level * 100 / scale else null
                val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
                val full = status == BatteryManager.BATTERY_STATUS_FULL || (plugged && pct == 100)
                // No public "fast charging" flag exists; use instantaneous current as a heuristic
                // (Dotwave uses the same approach). Units are microamperes on most devices.
                val bm = c.getSystemService(BatteryManager::class.java)
                val currentUa = bm?.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0L
                val fast = plugged && abs(currentUa) >= FAST_CHARGE_UA

                hub.setBattery(pct)
                hub.setActive(ContextKey.CHARGING, plugged && !full)
                hub.setActive(ContextKey.CHARGING_FAST, fast && !full)
                hub.setActive(ContextKey.BATTERY_FULL, full)
                hub.setActive(ContextKey.BATTERY_LOW, !plugged && pct != null && pct <= LOW_BATTERY)
                hub.setValues(mapOf("battery.plug" to plugTypeName(intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0))))
                if (wasPlugged != null && wasPlugged != plugged) {
                    hub.emitNow { ContextEvent(if (plugged) EventKey.CHARGER_CONNECTED else EventKey.CHARGER_DISCONNECTED, it) }
                }
                val low = !plugged && pct != null && pct <= LOW_BATTERY
                if (wasFull == false && full) hub.emitNow { ContextEvent(EventKey.BATTERY_FULL, it) }
                if (wasLow == false && low) hub.emitNow { ContextEvent(EventKey.BATTERY_LOW, it) }
                wasPlugged = plugged
                wasFull = full
                wasLow = low
            }
        }
        receiver = r
        // ACTION_BATTERY_CHANGED is sticky: registering delivers the current state immediately.
        ContextCompat.registerReceiver(context, r, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun stop(context: Context) {
        receiver?.let { safely("unregister $name") { context.unregisterReceiver(it) } }
        receiver = null
        wasPlugged = null
        wasFull = null
        wasLow = null
    }

    private fun plugTypeName(p: Int) = when (p) {
        BatteryManager.BATTERY_PLUGGED_AC -> "ac"
        BatteryManager.BATTERY_PLUGGED_USB -> "usb"
        BatteryManager.BATTERY_PLUGGED_WIRELESS -> "wireless"
        BatteryManager.BATTERY_PLUGGED_DOCK -> "dock"
        else -> "none"
    }

    private companion object {
        const val FAST_CHARGE_UA = 2_500_000L
        const val LOW_BATTERY = 15
    }
}

/** Screen on/off, keyguard, unlock events, and the minute clock (for time-window conditions). */
class ScreenAndTimeSource : ContextSource {
    override val name = "Screen & time"
    private var receiver: BroadcastReceiver? = null

    override fun start(context: Context, hub: ContextHub) {
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        fun refresh() {
            val interactive = context.getSystemService(android.os.PowerManager::class.java)?.isInteractive ?: true
            hub.setActive(ContextKey.SCREEN_ON, interactive)
            hub.setActive(ContextKey.SCREEN_OFF, !interactive)
            hub.setActive(ContextKey.LOCKED, keyguard?.isKeyguardLocked ?: false)
            val now = LocalDateTime.now()
            hub.setTime(now.hour * 60 + now.minute, now.dayOfWeek.value)
        }
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_USER_PRESENT) hub.emitNow { ContextEvent(EventKey.UNLOCKED, it) }
                val before = hub.snapshot.value.isActive(ContextKey.LOCKED)
                refresh()
                if (!before && hub.snapshot.value.isActive(ContextKey.LOCKED)) hub.emitNow { ContextEvent(EventKey.LOCKED, it) }
            }
        }
        receiver = r
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, r, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        refresh()
    }

    override fun stop(context: Context) {
        receiver?.let { safely("unregister $name") { context.unregisterReceiver(it) } }
        receiver = null
    }
}

/**
 * Camera in use and torch. CameraManager availability callbacks need no permission; a camera
 * becoming "unavailable" means some app opened it. We cannot tell which app.
 */
class CameraSource : ContextSource {
    override val name = "Camera"
    private val handler = Handler(Looper.getMainLooper())
    private var availability: CameraManager.AvailabilityCallback? = null
    private var torch: CameraManager.TorchCallback? = null

    override fun start(context: Context, hub: ContextHub) {
        val cm = context.getSystemService(CameraManager::class.java) ?: return
        val inUse = HashSet<String>()
        val torchOn = HashSet<String>()
        availability = object : CameraManager.AvailabilityCallback() {
            override fun onCameraAvailable(cameraId: String) { inUse -= cameraId; refresh(context, hub, inUse.isNotEmpty()) }
            override fun onCameraUnavailable(cameraId: String) { inUse += cameraId; refresh(context, hub, true) }
        }.also { cm.registerAvailabilityCallback(it, handler) }
        torch = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (enabled) torchOn += cameraId else torchOn -= cameraId
                val on = torchOn.isNotEmpty()
                // The first callbacks only report how things already are.
                if (on != hub.real(ContextKey.TORCH_ON)) hub.emitNow { ContextEvent(if (on) EventKey.TORCH_ON else EventKey.TORCH_OFF, it) }
                hub.setActive(ContextKey.TORCH_ON, on)
            }
        }.also { cm.registerTorchCallback(it, handler) }
    }

    private fun refresh(context: Context, hub: ContextHub, open: Boolean) {
        hub.setActive(ContextKey.CAMERA_IN_USE, open)
        if (!open) return hub.setActive(ContextKey.QR_SCANNING, false)
        // The scanner's screen may open just after the camera does, so look twice.
        for (wait in longArrayOf(0, 700)) handler.postDelayed({ if (hub.real(ContextKey.CAMERA_IN_USE)) hub.setActive(ContextKey.QR_SCANNING, Foreground.isScanner(context)) }, wait)
    }

    override fun stop(context: Context) {
        val cm = context.getSystemService(CameraManager::class.java) ?: return
        availability?.let(cm::unregisterAvailabilityCallback)
        torch?.let(cm::unregisterTorchCallback)
        availability = null
        torch = null
    }
}

/**
 * Ringing / in call, plus missed and ended events. Needs READ_PHONE_STATE.
 * The caller's name comes from the dialer's call notification (see GlypherNotificationListener),
 * so no contacts or call-log permission is needed.
 */
class CallSource : ContextSource {
    override val name = "Calls"
    override val permissions = listOf(Manifest.permission.READ_PHONE_STATE)
    private var callback: TelephonyCallback? = null

    override fun start(context: Context, hub: ContextHub) {
        if (!context.has(Manifest.permission.READ_PHONE_STATE)) {
            Log.i(TAG, "READ_PHONE_STATE not granted; call contexts disabled")
            return
        }
        val tm = context.getSystemService(TelephonyManager::class.java) ?: return
        val cb = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
            override fun onCallStateChanged(state: Int) = hub.calls.phone(
                when (state) {
                    TelephonyManager.CALL_STATE_RINGING -> CallDesk.Phase.RINGING
                    TelephonyManager.CALL_STATE_OFFHOOK -> CallDesk.Phase.ACTIVE
                    else -> CallDesk.Phase.IDLE
                },
            )
        }
        hub.telephonyHeard = true
        callback = cb
        tm.registerTelephonyCallback(ContextCompat.getMainExecutor(context), cb)
    }

    override fun stop(context: Context) {
        val tm = context.getSystemService(TelephonyManager::class.java)
        callback?.let { tm?.unregisterTelephonyCallback(it) }
        callback = null
    }

    private companion object { const val TAG = "CallSource" }
}

/** Do Not Disturb and headphones. */
class DeviceStateSource : ContextSource {
    override val name = "Do Not Disturb & audio"
    private var receiver: BroadcastReceiver? = null
    private var audioCallback: AudioDeviceCallback? = null

    override fun start(context: Context, hub: ContextHub) {
        val nm = context.getSystemService(NotificationManager::class.java)
        var dnd: Boolean? = null
        fun refreshDnd() {
            val on = nm != null && nm.currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL
            if (dnd != null && dnd != on) hub.emitNow { ContextEvent(if (on) EventKey.DND_ON else EventKey.DND_OFF, it) }
            dnd = on
            hub.setActive(ContextKey.DO_NOT_DISTURB, on)
        }
        receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) = refreshDnd()
        }.also {
            ContextCompat.registerReceiver(
                context, it, IntentFilter(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
        refreshDnd()

        val am = context.getSystemService(AudioManager::class.java) ?: return
        var headphones: Boolean? = null
        fun refreshHeadphones() {
            val outs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            val on = outs.any { it.type in HEADPHONE_TYPES }
            if (headphones != null && headphones != on) {
                hub.emitNow { ContextEvent(if (on) EventKey.HEADPHONES_CONNECTED else EventKey.HEADPHONES_DISCONNECTED, it) }
            }
            headphones = on
            hub.setActive(ContextKey.HEADPHONES, on)
        }
        audioCallback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = refreshHeadphones()
            override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = refreshHeadphones()
        }.also { am.registerAudioDeviceCallback(it, Handler(Looper.getMainLooper())) }
    }

    override fun stop(context: Context) {
        receiver?.let { safely("unregister $name") { context.unregisterReceiver(it) } }
        context.getSystemService(AudioManager::class.java)?.let { am -> audioCallback?.let(am::unregisterAudioDeviceCallback) }
        receiver = null
        audioCallback = null
    }

    private companion object {
        val HEADPHONE_TYPES = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
        )
    }
}

/** The media volume moving, by the buttons or any app. The level itself is read live as `{volume.percent}`. */
class VolumeSource : ContextSource {
    override val name = "Volume"
    private var receiver: BroadcastReceiver? = null
    private val handler = Handler(Looper.getMainLooper())
    private var settle: Runnable? = null

    override fun start(context: Context, hub: ContextHub) {
        val done = Runnable { hub.setActive(ContextKey.VOLUME_CHANGING, false) }
        settle = done
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                if (intent.getIntExtra(EXTRA_STREAM, -1) != AudioManager.STREAM_MUSIC) return
                val now = intent.getIntExtra(EXTRA_VALUE, -1)
                val before = intent.getIntExtra(EXTRA_PREVIOUS, -1)
                // Fired again for the same level when another app touches the stream; only real moves count.
                if (now < 0 || now == before) return
                // Stays up while presses keep coming, and lets go a moment after the last.
                handler.removeCallbacks(done)
                hub.setActive(ContextKey.VOLUME_CHANGING, true)
                handler.postDelayed(done, HOLD_MS)
            }
        }
        receiver = r
        ContextCompat.registerReceiver(context, r, IntentFilter(ACTION), ContextCompat.RECEIVER_EXPORTED)
    }

    override fun stop(context: Context) {
        receiver?.let { safely("unregister $name") { context.unregisterReceiver(it) } }
        receiver = null
        settle?.let(handler::removeCallbacks)
    }

    private companion object {
        const val HOLD_MS = 1_400L
        // Sent by the system to everyone; the names have been stable since Android 4 but aren't in the SDK.
        const val ACTION = "android.media.VOLUME_CHANGED_ACTION"
        const val EXTRA_STREAM = "android.media.EXTRA_VOLUME_STREAM_TYPE"
        const val EXTRA_VALUE = "android.media.EXTRA_VOLUME_STREAM_VALUE"
        const val EXTRA_PREVIOUS = "android.media.EXTRA_PREV_VOLUME_STREAM_VALUE"
    }
}
