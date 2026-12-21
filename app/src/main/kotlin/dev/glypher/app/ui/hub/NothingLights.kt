package dev.glypher.app.ui.hub

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings

/**
 * Nothing's own light shows that can cover Glypher (RESEARCH.md §3), whether they are on, and where
 * to switch them off. Read-only: apps can't change these, and Nothing offers no API for them.
 *
 * The setting names were found on a Phone (4a) Pro and are not documented, so a value we can't read
 * or don't know is [State.UNKNOWN], never a guess.
 */
enum class NothingLight(val title: String, val covers: String, val steps: String, private val pages: () -> List<Intent>) {
    RINGTONE(
        "Ringtone lights", "Calls, instead of your call glyph",
        "Tap Default Ringtone and choose the one that is sound only. Do the same for contacts with their own ringtone: Glypher can't check those.",
        { listOf(Intent("android.settings.ACTION_CONTACT_RINGTONES_LEST"), Intent(Settings.ACTION_SOUND_SETTINGS)) },
    ),
    NOTIFICATIONS(
        "Notification lights", "Messages, instead of your notification glyphs",
        "Tap Default sound and choose the one that is sound only. Apps listed there with a sound of their own need the same.",
        { listOf(Intent("com.nothing.settings.ACTION_GLYPH_NOTIFICATION_RINGTONES_LIST"), Intent(Settings.ACTION_SOUND_SETTINGS)) },
    ),
    CHARGING(
        "Charging meter", "Plugging in, instead of your charging glyph",
        "In the Glyph app, open Flip to Glyph and switch off the charging meter.", { listOf(glyphApp()) },
    ),
    PROGRESS(
        "Glyph Progress", "Deliveries and rides, such as Swiggy or Uber",
        "In the Glyph app, switch off Glyph Progress. Glypher reads the same notifications and shows them with your Live progress glyph.", { listOf(glyphApp()) },
    ),
    MUSIC(
        "Music visualisation", "Everything, while music plays",
        "In the Glyph app, switch off music visualisation.", { listOf(glyphApp()) },
    );

    enum class State { ON, OFF, UNKNOWN }

    fun state(context: Context): State = when (this) {
        RINGTONE -> sound(context, RingtoneManager.TYPE_RINGTONE)
        NOTIFICATIONS -> sound(context, RingtoneManager.TYPE_NOTIFICATION)
        CHARGING -> flag { Settings.System.getString(context.contentResolver, "flip_to_glyph_charging_meter_enabled") }
        PROGRESS -> flag { Settings.System.getString(context.contentResolver, "glyph_progress_main_switch") }
        MUSIC -> flag { Settings.Global.getString(context.contentResolver, "led_effect_music_enalbe") } // Nothing's spelling.
    }

    /** Opens the nearest page Android lets us open. False when there is none. */
    fun open(context: Context): Boolean = pages().any { page ->
        try { context.startActivity(Intent(page).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (e: Exception) { false }
    }

    companion object {
        fun on(context: Context): List<NothingLight> = entries.filter { it.state(context) == State.ON }

        private fun flag(read: () -> String?): State = try {
            when (read()) { "1" -> State.ON; "0" -> State.OFF; else -> State.UNKNOWN }
        } catch (e: SecurityException) { State.UNKNOWN }

        private fun sound(context: Context, type: Int): State = soundState(try { RingtoneManager.getActualDefaultRingtoneUri(context, type) } catch (e: SecurityException) { return State.UNKNOWN })

        /** Nothing marks a sound chosen without its lights in the address itself. */
        internal fun soundState(uri: Uri?): State = soundState(uri?.toString())
        internal fun soundState(uri: String?): State = when {
            uri == null -> State.OFF // No sound at all, so no lights either.
            "soundOnly=1" in uri -> State.OFF
            "soundOnly=0" in uri -> State.ON
            else -> State.UNKNOWN
        }
    }
}

private fun glyphApp() = Intent(Intent.ACTION_MAIN).setComponent(ComponentName("com.nothing.glyph", "com.nothing.glyph.MainActivity"))
