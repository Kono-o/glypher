package dev.glypher.engine.context

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.net.NetworkInfo
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import dev.glypher.core.model.ContextKey
import dev.glypher.core.model.EventKey
import dev.glypher.core.rules.ContextEvent
import dev.glypher.engine.ContextHub
import dev.glypher.engine.safely

private fun Context.granted(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

internal fun ContextHub.event(key: EventKey) = emitNow { ContextEvent(key, it) }

/**
 * Bluetooth scanning, pairing, and connect/disconnect. Needs the "Nearby devices" permissions
 * (BLUETOOTH_SCAN for discovery broadcasts, BLUETOOTH_CONNECT for bond and link broadcasts).
 * Device names are kept in memory only, for templates like "{bluetooth.name}".
 */
class BluetoothSource : ContextSource {
    override val name = "Bluetooth"
    override val permissions = listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    private var receiver: BroadcastReceiver? = null

    @SuppressLint("MissingPermission") // checked in start()
    override fun start(context: Context, hub: ContextHub) {
        val scan = context.granted(Manifest.permission.BLUETOOTH_SCAN)
        val connect = context.granted(Manifest.permission.BLUETOOTH_CONNECT)
        if (!scan && !connect) {
            Log.i("BluetoothSource", "Nearby devices permission not granted; Bluetooth moments disabled")
            return
        }
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        if (scan) safely("read discovery state") { hub.setActive(ContextKey.BLUETOOTH_SCANNING, adapter?.isDiscovering == true) }
        val bonding = HashSet<String>()
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                val device: BluetoothDevice? = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                val deviceName = if (connect) device?.let(::runCatchingName) else null
                when (intent.action) {
                    BluetoothAdapter.ACTION_DISCOVERY_STARTED -> hub.setActive(ContextKey.BLUETOOTH_SCANNING, true)
                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> hub.setActive(ContextKey.BLUETOOTH_SCANNING, false)
                    BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                        val address = device?.address ?: return
                        val state = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE)
                        val previous = intent.getIntExtra(BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE, BluetoothDevice.BOND_NONE)
                        if (state == BluetoothDevice.BOND_BONDING) bonding += address else bonding -= address
                        hub.setActive(ContextKey.BLUETOOTH_PAIRING, bonding.isNotEmpty())
                        if (previous == BluetoothDevice.BOND_BONDING) {
                            hub.setValues(mapOf("bluetooth.name" to deviceName))
                            hub.event(if (state == BluetoothDevice.BOND_BONDED) EventKey.BLUETOOTH_PAIRED else EventKey.BLUETOOTH_PAIR_FAILED)
                        }
                    }
                    BluetoothDevice.ACTION_ACL_CONNECTED -> {
                        hub.setValues(mapOf("bluetooth.name" to deviceName))
                        hub.event(EventKey.BLUETOOTH_CONNECTED)
                    }
                    BluetoothDevice.ACTION_ACL_DISCONNECTED -> hub.event(EventKey.BLUETOOTH_DISCONNECTED)
                }
            }
        }
        val filter = IntentFilter().apply {
            if (scan) {
                addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
                addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            }
            if (connect) {
                addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
                addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
                addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            }
        }
        // System broadcasts: must be exported to be delivered.
        ContextCompat.registerReceiver(context, r, filter, ContextCompat.RECEIVER_EXPORTED)
        receiver = r
    }

    @SuppressLint("MissingPermission")
    private fun runCatchingName(device: BluetoothDevice): String? = try {
        device.alias ?: device.name
    } catch (e: SecurityException) {
        null
    }

    override fun stop(context: Context) {
        receiver?.let { safely("unregister $name") { context.unregisterReceiver(it) } }
        receiver = null
    }
}

/**
 * Wi-Fi joining, joined, failed and dropped, from the (sticky) Wi-Fi network-state broadcast.
 * The first delivery is the current state and only sets a baseline.
 */
class WifiSource : ContextSource {
    override val name = "Wi-Fi"
    private var receiver: BroadcastReceiver? = null

    @Suppress("DEPRECATION") // NetworkInfo.DetailedState is still the only source of "connecting".
    override fun start(context: Context, hub: ContextHub) {
        var baseline = true
        var connecting = false
        var connected = false
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                val info: NetworkInfo = intent.getParcelableExtra(WifiManager.EXTRA_NETWORK_INFO, NetworkInfo::class.java) ?: return
                val state = info.detailedState
                val nowConnecting = state in CONNECTING_STATES
                val nowConnected = state == NetworkInfo.DetailedState.CONNECTED
                if (!baseline) {
                    when {
                        nowConnected && !connected -> hub.event(EventKey.WIFI_CONNECTED)
                        !nowConnected && !nowConnecting && connecting && !connected -> hub.event(EventKey.WIFI_FAILED)
                        state == NetworkInfo.DetailedState.FAILED -> hub.event(EventKey.WIFI_FAILED)
                        !nowConnected && connected && !nowConnecting -> hub.event(EventKey.WIFI_DISCONNECTED)
                    }
                }
                baseline = false
                connecting = nowConnecting
                connected = nowConnected
                hub.setActive(ContextKey.WIFI_CONNECTING, nowConnecting)
            }
        }
        ContextCompat.registerReceiver(context, r, IntentFilter(WifiManager.NETWORK_STATE_CHANGED_ACTION), ContextCompat.RECEIVER_EXPORTED)
        receiver = r
    }

    override fun stop(context: Context) {
        receiver?.let { safely("unregister $name") { context.unregisterReceiver(it) } }
        receiver = null
    }

    @Suppress("DEPRECATION")
    private companion object {
        val CONNECTING_STATES = setOf(
            NetworkInfo.DetailedState.CONNECTING,
            NetworkInfo.DetailedState.AUTHENTICATING,
            NetworkInfo.DetailedState.OBTAINING_IPADDR,
            NetworkInfo.DetailedState.VERIFYING_POOR_LINK,
            NetworkInfo.DetailedState.CAPTIVE_PORTAL_CHECK,
        )
    }
}

/** Microphone in use (any app), ringer mode and airplane mode changes. No permissions needed. */
class AudioAndModesSource : ContextSource {
    override val name = "Microphone & modes"
    private var receiver: BroadcastReceiver? = null
    private var recording: AudioManager.AudioRecordingCallback? = null

    override fun start(context: Context, hub: ContextHub) {
        val am = context.getSystemService(AudioManager::class.java)
        if (am != null) {
            fun refresh(inUse: Boolean) {
                hub.setActive(ContextKey.MIC_IN_USE, inUse)
                val filming = inUse && hub.real(ContextKey.CAMERA_IN_USE)
                if (filming && !hub.real(ContextKey.VIDEO_RECORDING)) hub.event(EventKey.VIDEO_STARTED)
                hub.setActive(ContextKey.VIDEO_RECORDING, filming)
            }
            refresh(am.activeRecordingConfigurations.isNotEmpty())
            recording = object : AudioManager.AudioRecordingCallback() {
                override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>) {
                    refresh(configs.isNotEmpty())
                }
            }.also { am.registerAudioRecordingCallback(it, Handler(Looper.getMainLooper())) }
        }
        var ringer = am?.ringerMode
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                when (intent.action) {
                    AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                        val mode = intent.getIntExtra(AudioManager.EXTRA_RINGER_MODE, AudioManager.RINGER_MODE_NORMAL)
                        val wasQuiet = ringer != null && ringer != AudioManager.RINGER_MODE_NORMAL
                        val quiet = mode != AudioManager.RINGER_MODE_NORMAL
                        // Vibrate has a moment of its own; Silent also covers phones set to show one for both.
                        if (ringer != null && ringer != mode) {
                            if (mode == AudioManager.RINGER_MODE_VIBRATE) hub.event(EventKey.VIBRATE_ON)
                            else if (quiet) hub.event(EventKey.SILENT_ON)
                            else if (wasQuiet) hub.event(EventKey.SILENT_OFF)
                        }
                        ringer = mode
                    }
                    Intent.ACTION_AIRPLANE_MODE_CHANGED -> {
                        val on = intent.getBooleanExtra("state", Settings.Global.getInt(c.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1)
                        hub.event(if (on) EventKey.AIRPLANE_ON else EventKey.AIRPLANE_OFF)
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
        }
        ContextCompat.registerReceiver(context, r, filter, ContextCompat.RECEIVER_EXPORTED)
        receiver = r
    }

    override fun stop(context: Context) {
        receiver?.let { safely("unregister $name") { context.unregisterReceiver(it) } }
        context.getSystemService(AudioManager::class.java)?.let { am -> recording?.let(am::unregisterAudioRecordingCallback) }
        receiver = null
        recording = null
    }
}
