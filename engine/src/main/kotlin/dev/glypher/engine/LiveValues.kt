package dev.glypher.engine

import android.app.ActivityManager
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Values looked up only when a glyph on screen uses them, at most once a second each. There is no
 * polling: a glyph without `{net.down}` never causes network counters to be read.
 */
class LiveValues(private val context: Context) : (String) -> String? {
    private val cache = HashMap<String, Pair<Long, String?>>()
    private var traffic = Triple(0L, 0L, 0L)
    private var speed = 0.0 to 0.0

    @Synchronized
    override fun invoke(name: String): String? {
        if (name !in NAMES) return null
        val now = SystemClock.elapsedRealtime()
        // Volume is cheap to read and has to follow the buttons at once.
        if (name != "volume.percent") cache[name]?.let { (at, value) -> if (now - at < 950) return value }
        return (try { read(name, now) } catch (e: RuntimeException) { null }).also { cache[name] = now to it }
    }

    private fun read(name: String, now: Long): String? = when (name) {
        "battery.temp" -> battery()?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)?.let { "${it / 10}" }
        "battery.volts" -> battery()?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)?.let { "%.1f".format(it / 1000.0) }
        "battery.watts" -> {
            val volts = (battery()?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0) / 1000.0
            val amps = abs(context.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)) / 1_000_000.0
            "${(volts * amps).roundToInt()}"
        }
        "battery.time" -> context.getSystemService(BatteryManager::class.java).computeChargeTimeRemaining().takeIf { it > 0 }?.let { it / 60_000 }?.let { "%d:%02d".format(it / 60, it % 60) }
        "net.down" -> { measure(now); rate(speed.first) }
        "net.up" -> { measure(now); rate(speed.second) }
        "net.type" -> context.getSystemService(ConnectivityManager::class.java).let { it.getNetworkCapabilities(it.activeNetwork) }.let {
            when {
                it == null -> "Off"
                it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                it.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile"
                it.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Wired"
                else -> "Net"
            }
        }
        "storage.free" -> "${StatFs(Environment.getDataDirectory().path).availableBytes / 1_000_000_000}"
        "storage.percent" -> StatFs(Environment.getDataDirectory().path).let { "${100 - it.availableBytes * 100 / it.totalBytes}" }
        "ram.percent" -> ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }.let { "${100 - it.availMem * 100 / it.totalMem}" }
        "uptime" -> (now / 60_000).let { if (it >= 1440) "${it / 1440}d ${it / 60 % 24}h" else "${it / 60}:%02d".format(it % 60) }
        "volume.percent" -> context.getSystemService(AudioManager::class.java).let { "${it.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / it.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)}" }
        "screen.percent" -> "${Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 0) * 100 / 255}"
        "alarm.next" -> alarm()?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm")) }
        "alarm.in" -> alarm()?.let { (it - System.currentTimeMillis()).coerceAtLeast(0) / 60_000 }?.let { "%d:%02d".format(it / 60, it % 60) }
        else -> null
    }

    private fun battery(): Intent? = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    private fun alarm(): Long? = context.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime

    private fun measure(now: Long) {
        val (at, down, up) = traffic
        if (now - at < 950) return
        val d = TrafficStats.getTotalRxBytes()
        val u = TrafficStats.getTotalTxBytes()
        val seconds = (now - at) / 1000.0
        speed = if (at == 0L || seconds > 10) 0.0 to 0.0 else (d - down) / seconds to (u - up) / seconds
        traffic = Triple(now, d, u)
    }

    /** Bytes per second in as few characters as possible: 0, 85K, 3.2M. */
    private fun rate(v: Double): String = when {
        v < 1_000 -> "0"
        v < 1_000_000 -> "${(v / 1_000).roundToInt()}K"
        v < 10_000_000 -> "%.1fM".format(v / 1_000_000)
        else -> "${(v / 1_000_000).roundToInt()}M"
    }

    private companion object {
        val NAMES = setOf(
            "battery.temp", "battery.volts", "battery.watts", "battery.time", "net.down", "net.up", "net.type", "storage.free", "storage.percent",
            "ram.percent", "uptime", "volume.percent", "screen.percent", "alarm.next", "alarm.in",
        )
    }
}
