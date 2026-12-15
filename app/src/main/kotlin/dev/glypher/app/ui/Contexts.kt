package dev.glypher.app.ui

import dev.glypher.core.model.ContextKey
import dev.glypher.core.model.EventKey
import dev.glypher.core.model.OnEvent
import dev.glypher.core.model.Profile
import dev.glypher.core.model.Rule
import dev.glypher.core.model.SceneCategory
import dev.glypher.core.model.Trigger
import dev.glypher.core.model.WhileContext
import dev.glypher.core.render.BuiltInPresets

/** How a moment shows up on Home. */
enum class MomentGroup(val title: String) {
    EVERYDAY("Moments"),
    WHILE("While something's happening"),
    WHEN("When something happens"),
}

/**
 * The moments Glypher has looks for. Each maps to one rule of the active profile (found by its
 * built-in id, or by its trigger if the user rebuilt it), except the clock, which is the
 * profile's idle scene.
 */
enum class GlyphContext(
    val title: String,
    val blurb: String,
    val category: SceneCategory,
    val group: MomentGroup,
    val ruleId: String?,
    val trigger: Trigger?,
) {
    CLOCK("Clock", "Shown when nothing else is happening", SceneCategory.CLOCK, MomentGroup.EVERYDAY, null, null),
    CHARGING("Charging", "While the phone is plugged in", SceneCategory.CHARGING, MomentGroup.EVERYDAY, "builtin.rule.charging", WhileContext(ContextKey.CHARGING)),
    INCOMING_CALL("Incoming call", "While the phone rings", SceneCategory.CALL, MomentGroup.EVERYDAY, "builtin.rule.call", WhileContext(ContextKey.CALL_RINGING)),
    ON_CALL("On a call", "For as long as a call is connected", SceneCategory.IN_CALL, MomentGroup.EVERYDAY, "builtin.rule.call.active", WhileContext(ContextKey.CALL_ACTIVE)),
    CAMERA("Camera", "While any app uses the camera", SceneCategory.CAMERA, MomentGroup.EVERYDAY, "builtin.rule.camera", WhileContext(ContextKey.CAMERA_IN_USE)),
    MUSIC("Music", "While something is playing", SceneCategory.MUSIC, MomentGroup.EVERYDAY, "builtin.rule.music", WhileContext(ContextKey.MEDIA_PLAYING)),
    PROGRESS("Live progress", "Deliveries, rides and downloads", SceneCategory.PROGRESS, MomentGroup.EVERYDAY, "builtin.rule.progress", WhileContext(ContextKey.LIVE_PROGRESS)),
    NOTIFICATIONS("Notifications", "A short flourish on top for each one", SceneCategory.NOTIFICATION, MomentGroup.EVERYDAY, "builtin.rule.notification", OnEvent(EventKey.NOTIFICATION)),

    ALARM("Alarm ringing", "Until you stop or snooze it", SceneCategory.ALARM, MomentGroup.WHILE, "builtin.rule.alarm", WhileContext(ContextKey.ALARM_RINGING)),
    TIMER("Timer running", "While a countdown is going", SceneCategory.TIMER, MomentGroup.WHILE, "builtin.rule.timer", WhileContext(ContextKey.TIMER_RUNNING)),
    BT_SCANNING("Bluetooth scanning", "While looking for devices", SceneCategory.SEARCHING, MomentGroup.WHILE, "builtin.rule.bt.scanning", WhileContext(ContextKey.BLUETOOTH_SCANNING)),
    BT_PAIRING("Bluetooth pairing", "While a device is pairing", SceneCategory.SEARCHING, MomentGroup.WHILE, "builtin.rule.bt.pairing", WhileContext(ContextKey.BLUETOOTH_PAIRING)),
    WIFI_CONNECTING("Wi-Fi connecting", "While joining a network", SceneCategory.SEARCHING, MomentGroup.WHILE, "builtin.rule.wifi.connecting", WhileContext(ContextKey.WIFI_CONNECTING)),
    NAVIGATING("Navigating", "While turn-by-turn directions run", SceneCategory.NAVIGATION, MomentGroup.WHILE, "builtin.rule.nav", WhileContext(ContextKey.NAVIGATING)),
    MIC("Microphone in use", "While any app is recording", SceneCategory.RECORDING, MomentGroup.WHILE, "builtin.rule.mic", WhileContext(ContextKey.MIC_IN_USE)),

    BT_PAIRED("Bluetooth paired", "A new device paired", SceneCategory.SUCCESS, MomentGroup.WHEN, "builtin.rule.bt.paired", OnEvent(EventKey.BLUETOOTH_PAIRED)),
    BT_PAIR_FAILED("Pairing failed", "A device didn't pair", SceneCategory.FAILURE, MomentGroup.WHEN, "builtin.rule.bt.failed", OnEvent(EventKey.BLUETOOTH_PAIR_FAILED)),
    BT_CONNECTED("Bluetooth connected", "Earbuds, watch or car joined", SceneCategory.CONNECTED, MomentGroup.WHEN, "builtin.rule.bt.connected", OnEvent(EventKey.BLUETOOTH_CONNECTED)),
    BT_DISCONNECTED("Bluetooth disconnected", "A device went away", SceneCategory.DISCONNECTED, MomentGroup.WHEN, "builtin.rule.bt.disconnected", OnEvent(EventKey.BLUETOOTH_DISCONNECTED)),
    WIFI_CONNECTED("Wi-Fi connected", "Joined a network", SceneCategory.CONNECTED, MomentGroup.WHEN, "builtin.rule.wifi.connected", OnEvent(EventKey.WIFI_CONNECTED)),
    WIFI_FAILED("Wi-Fi failed", "Couldn't join a network", SceneCategory.FAILURE, MomentGroup.WHEN, "builtin.rule.wifi.failed", OnEvent(EventKey.WIFI_FAILED)),
    WIFI_DISCONNECTED("Wi-Fi disconnected", "Left or lost a network", SceneCategory.DISCONNECTED, MomentGroup.WHEN, "builtin.rule.wifi.disconnected", OnEvent(EventKey.WIFI_DISCONNECTED)),
    CHARGER_IN("Charger connected", "Plugged in", SceneCategory.CONNECTED, MomentGroup.WHEN, "builtin.rule.charger.in", OnEvent(EventKey.CHARGER_CONNECTED)),
    CHARGER_OUT("Charger disconnected", "Unplugged", SceneCategory.DISCONNECTED, MomentGroup.WHEN, "builtin.rule.charger.out", OnEvent(EventKey.CHARGER_DISCONNECTED)),
    BATTERY_FULL("Battery full", "Charged to 100%", SceneCategory.SUCCESS, MomentGroup.WHEN, "builtin.rule.battery.full", OnEvent(EventKey.BATTERY_FULL)),
    BATTERY_LOW("Battery low", "Dropped to 15%", SceneCategory.ALERT, MomentGroup.WHEN, "builtin.rule.battery.low", OnEvent(EventKey.BATTERY_LOW)),
    HEADPHONES_IN("Headphones connected", "Wired or wireless", SceneCategory.CONNECTED, MomentGroup.WHEN, "builtin.rule.headphones.in", OnEvent(EventKey.HEADPHONES_CONNECTED)),
    HEADPHONES_OUT("Headphones disconnected", "Taken off or switched off", SceneCategory.DISCONNECTED, MomentGroup.WHEN, "builtin.rule.headphones.out", OnEvent(EventKey.HEADPHONES_DISCONNECTED)),
    DOWNLOAD_DONE("Download finished", "A progress bar reached the end", SceneCategory.SUCCESS, MomentGroup.WHEN, "builtin.rule.download.done", OnEvent(EventKey.PROGRESS_DONE)),
    MISSED_CALL("Missed call", "A call you didn't pick up", SceneCategory.ALERT, MomentGroup.WHEN, "builtin.rule.missed", OnEvent(EventKey.CALL_MISSED)),
    SILENT("Silent mode on", "Ringer switched to silent or vibrate", SceneCategory.ALERT, MomentGroup.WHEN, "builtin.rule.silent", OnEvent(EventKey.SILENT_ON)),
    DND("Do Not Disturb on", "Focus time started", SceneCategory.ALERT, MomentGroup.WHEN, "builtin.rule.dnd", OnEvent(EventKey.DND_ON)),
    AIRPLANE("Airplane mode on", "Radios switched off", SceneCategory.ALERT, MomentGroup.WHEN, "builtin.rule.airplane", OnEvent(EventKey.AIRPLANE_ON)),
    UNLOCKED("Unlocked", "Each time you unlock the phone", SceneCategory.SUCCESS, MomentGroup.WHEN, "builtin.rule.unlocked", OnEvent(EventKey.UNLOCKED)),
    ;

    /** One-shots offer every success/failure/alert look, not just their own category. */
    val pickerCategories: Set<SceneCategory>
        get() = if (group == MomentGroup.WHEN) setOf(category, SceneCategory.SUCCESS, SceneCategory.FAILURE, SceneCategory.CONNECTED, SceneCategory.DISCONNECTED, SceneCategory.ALERT)
        else setOf(category)

    fun rule(profile: Profile): Rule? =
        if (ruleId == null) null else profile.rules.firstOrNull { it.id == ruleId } ?: profile.rules.firstOrNull { it.trigger == trigger }

    /** Scene currently chosen for this moment, or null when it is off / missing. */
    fun sceneId(profile: Profile): String? = if (this == CLOCK) profile.idleSceneId else rule(profile)?.action?.sceneId

    fun isOn(profile: Profile): Boolean = if (this == CLOCK) profile.idleSceneId != null else rule(profile)?.enabled == true

    fun setOn(profile: Profile, on: Boolean): Profile = when {
        this == CLOCK -> profile.copy(idleSceneId = if (on) profile.idleSceneId ?: BuiltInPresets.clock.id else null)
        else -> {
            val r = rule(profile) ?: return profile
            profile.copy(rules = profile.rules.map { if (it.id == r.id) it.copy(enabled = on) else it })
        }
    }

    fun choose(profile: Profile, sceneId: String): Profile = when {
        this == CLOCK -> profile.copy(idleSceneId = sceneId)
        else -> {
            val r = rule(profile) ?: return profile
            profile.copy(rules = profile.rules.map { if (it.id == r.id) it.copy(enabled = true, action = it.action.copy(sceneId = sceneId)) else it })
        }
    }

    /** Moments backed by a rule can have an intro, an outro and their own transition. */
    val hasSequence: Boolean get() = ruleId != null

    /** Only things that last (charging, a call…) end in a way an outro can follow. */
    val canHaveOutro: Boolean get() = trigger is WhileContext

    fun action(profile: Profile): dev.glypher.core.model.RuleAction? = rule(profile)?.action

    fun updateAction(profile: Profile, f: (dev.glypher.core.model.RuleAction) -> dev.glypher.core.model.RuleAction): Profile {
        val r = rule(profile) ?: return profile
        return profile.copy(rules = profile.rules.map { if (it.id == r.id) it.copy(action = f(it.action)) else it })
    }
}
