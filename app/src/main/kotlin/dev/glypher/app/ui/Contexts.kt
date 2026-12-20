package dev.glypher.app.ui

import dev.glypher.core.model.ContextKey
import dev.glypher.core.model.DurationPolicy
import dev.glypher.core.model.EventKey
import dev.glypher.core.model.OnEvent
import dev.glypher.core.model.Profile
import dev.glypher.core.model.Rule
import dev.glypher.core.model.RuleAction
import dev.glypher.core.model.SceneCategory
import dev.glypher.core.model.Shuffle
import dev.glypher.core.model.Trigger
import dev.glypher.core.model.WhileContext
import dev.glypher.core.render.BuiltInPresets

/** How a moment shows up on Home. */
enum class MomentGroup(val title: String) {
    EVERYDAY("Moments"),
    WHILE("While something's happening"),
    WHEN("When something happens"),
    YOURS("Your rules"),
}

/**
 * The moments Glypher has looks for. Each maps to one rule of the active profile (found by its
 * built-in id, or by its trigger if the user rebuilt it), except the clock, which is the
 * profile's idle scene.
 */
enum class GlyphContext(
    override val title: String,
    override val blurb: String,
    override val category: SceneCategory,
    override val group: MomentGroup,
    override val ruleId: String?,
    override val trigger: Trigger?,
    /** Looks with this tag were made for this moment and are offered first. */
    override val tag: String = "",
) : Moment {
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
    BT_SCANNING("Bluetooth scanning", "While looking for devices", SceneCategory.SEARCHING, MomentGroup.WHILE, "builtin.rule.bt.scanning", WhileContext(ContextKey.BLUETOOTH_SCANNING), "bluetooth"),
    BT_PAIRING("Bluetooth pairing", "While a device is pairing", SceneCategory.SEARCHING, MomentGroup.WHILE, "builtin.rule.bt.pairing", WhileContext(ContextKey.BLUETOOTH_PAIRING), "bluetooth"),
    WIFI_CONNECTING("Wi-Fi connecting", "While joining a network", SceneCategory.SEARCHING, MomentGroup.WHILE, "builtin.rule.wifi.connecting", WhileContext(ContextKey.WIFI_CONNECTING), "wifi"),
    NAVIGATING("Navigating", "While turn-by-turn directions run", SceneCategory.NAVIGATION, MomentGroup.WHILE, "builtin.rule.nav", WhileContext(ContextKey.NAVIGATING)),
    MIC("Microphone in use", "While any app is recording", SceneCategory.RECORDING, MomentGroup.WHILE, "builtin.rule.mic", WhileContext(ContextKey.MIC_IN_USE)),

    BT_PAIRED("Bluetooth paired", "A new device paired", SceneCategory.SUCCESS, MomentGroup.WHEN, "builtin.rule.bt.paired", OnEvent(EventKey.BLUETOOTH_PAIRED), "paired"),
    BT_PAIR_FAILED("Pairing failed", "A device didn't pair", SceneCategory.FAILURE, MomentGroup.WHEN, "builtin.rule.bt.failed", OnEvent(EventKey.BLUETOOTH_PAIR_FAILED), "bluetooth"),
    BT_CONNECTED("Bluetooth connected", "Earbuds, watch or car joined", SceneCategory.CONNECTED, MomentGroup.WHEN, "builtin.rule.bt.connected", OnEvent(EventKey.BLUETOOTH_CONNECTED), "bluetooth"),
    BT_DISCONNECTED("Bluetooth disconnected", "A device went away", SceneCategory.DISCONNECTED, MomentGroup.WHEN, "builtin.rule.bt.disconnected", OnEvent(EventKey.BLUETOOTH_DISCONNECTED), "bluetooth"),
    WIFI_CONNECTED("Wi-Fi connected", "Joined a network", SceneCategory.CONNECTED, MomentGroup.WHEN, "builtin.rule.wifi.connected", OnEvent(EventKey.WIFI_CONNECTED), "wifi"),
    WIFI_FAILED("Wi-Fi failed", "Couldn't join a network", SceneCategory.FAILURE, MomentGroup.WHEN, "builtin.rule.wifi.failed", OnEvent(EventKey.WIFI_FAILED), "wifi"),
    WIFI_DISCONNECTED("Wi-Fi disconnected", "Left or lost a network", SceneCategory.DISCONNECTED, MomentGroup.WHEN, "builtin.rule.wifi.disconnected", OnEvent(EventKey.WIFI_DISCONNECTED), "wifi"),
    CHARGER_IN("Charger connected", "Plugged in", SceneCategory.CONNECTED, MomentGroup.WHEN, "builtin.rule.charger.in", OnEvent(EventKey.CHARGER_CONNECTED), "charger"),
    CHARGER_OUT("Charger disconnected", "Unplugged", SceneCategory.DISCONNECTED, MomentGroup.WHEN, "builtin.rule.charger.out", OnEvent(EventKey.CHARGER_DISCONNECTED), "charger"),
    BATTERY_FULL("Battery full", "Charged to 100%", SceneCategory.SUCCESS, MomentGroup.WHEN, "builtin.rule.battery.full", OnEvent(EventKey.BATTERY_FULL), "full"),
    BATTERY_LOW("Battery low", "Dropped to 15%", SceneCategory.ALERT, MomentGroup.WHEN, "builtin.rule.battery.low", OnEvent(EventKey.BATTERY_LOW), "low"),
    HEADPHONES_IN("Earphones connected", "Buds in, wired or wireless", SceneCategory.CONNECTED, MomentGroup.WHEN, "builtin.rule.headphones.in", OnEvent(EventKey.HEADPHONES_CONNECTED), "earphones"),
    HEADPHONES_OUT("Earphones disconnected", "Taken off or switched off", SceneCategory.DISCONNECTED, MomentGroup.WHEN, "builtin.rule.headphones.out", OnEvent(EventKey.HEADPHONES_DISCONNECTED), "earphones"),
    DOWNLOAD_DONE("Download finished", "A progress bar reached the end", SceneCategory.SUCCESS, MomentGroup.WHEN, "builtin.rule.download.done", OnEvent(EventKey.PROGRESS_DONE), "download"),
    MISSED_CALL("Missed call", "A call you didn't pick up", SceneCategory.ALERT, MomentGroup.WHEN, "builtin.rule.missed", OnEvent(EventKey.CALL_MISSED), "missed"),
    CALL_ENDED("Call ended", "After you hang up", SceneCategory.DISCONNECTED, MomentGroup.WHEN, "builtin.rule.call.ended", OnEvent(EventKey.CALL_ENDED), "ended"),
    SILENT("Silent mode on", "Ringer switched to silent or vibrate", SceneCategory.ALERT, MomentGroup.WHEN, "builtin.rule.silent", OnEvent(EventKey.SILENT_ON), "silent"),
    DND("Do Not Disturb on", "Focus time started", SceneCategory.ALERT, MomentGroup.WHEN, "builtin.rule.dnd", OnEvent(EventKey.DND_ON), "dnd"),
    AIRPLANE("Airplane mode on", "Radios switched off", SceneCategory.ALERT, MomentGroup.WHEN, "builtin.rule.airplane", OnEvent(EventKey.AIRPLANE_ON), "airplane"),
    SILENT_OFF("Ringer back on", "Silent or vibrate switched off", SceneCategory.SUCCESS, MomentGroup.WHEN, "builtin.rule.silent.off", OnEvent(EventKey.SILENT_OFF), "soundon"),
    DND_OFF("Do Not Disturb off", "Focus time over", SceneCategory.SUCCESS, MomentGroup.WHEN, "builtin.rule.dnd.off", OnEvent(EventKey.DND_OFF), "dndoff"),
    AIRPLANE_OFF("Airplane mode off", "Radios back on", SceneCategory.SUCCESS, MomentGroup.WHEN, "builtin.rule.airplane.off", OnEvent(EventKey.AIRPLANE_OFF), "landed"),
    UNLOCKED("Unlocked", "Each time you unlock the phone", SceneCategory.SUCCESS, MomentGroup.WHEN, "builtin.rule.unlocked", OnEvent(EventKey.UNLOCKED), "unlock"),
    ;
    override val key: String get() = name
}

/** Anything with a look of its own: a built-in moment or one of the user's rules. */
interface Moment {
    val key: String
    val title: String
    val blurb: String
    val category: SceneCategory
    val group: MomentGroup
    /** Null for the clock, which is the profile's idle look rather than a rule. */
    val ruleId: String?
    val trigger: Trigger?
    val tag: String
    val custom: Boolean get() = false

    /** One-shots offer every success/failure/alert look, not just their own category. */
    val pickerCategories: Set<SceneCategory>
        get() = if (trigger is OnEvent && category != SceneCategory.NOTIFICATION) setOf(category) + ONE_SHOTS else setOf(category)

    fun rule(profile: Profile): Rule? =
        if (ruleId == null) null
        else profile.rules.firstOrNull { it.id == ruleId } ?: profile.rules.firstOrNull { it.trigger == trigger && !CustomMoment.isCustom(it.id) }

    /** Scene currently chosen for this moment, or null when it is off / missing. */
    fun sceneId(profile: Profile): String? = if (ruleId == null) profile.idleSceneId else rule(profile)?.action?.sceneId

    fun isOn(profile: Profile): Boolean = if (ruleId == null) profile.idleSceneId != null else rule(profile)?.enabled == true

    fun setOn(profile: Profile, on: Boolean): Profile =
        if (ruleId == null) profile.copy(idleSceneId = if (on) profile.idleSceneId ?: BuiltInPresets.clock.id else null)
        else updateRule(profile) { it.copy(enabled = on) }

    fun choose(profile: Profile, sceneId: String): Profile =
        if (ruleId == null) profile.copy(idleSceneId = sceneId)
        else updateRule(profile) { it.copy(enabled = true, action = it.action.copy(sceneId = sceneId)) }

    fun shuffle(profile: Profile): Shuffle? = if (ruleId == null) profile.idleShuffle else rule(profile)?.action?.shuffle

    /** Sets the looks taking turns. The first one doubles as the main look, shown where only one fits. */
    fun setShuffle(profile: Profile, shuffle: Shuffle?): Profile {
        val main = shuffle?.sceneIds?.let { ids -> sceneId(profile)?.takeIf { it in ids } ?: ids.firstOrNull() }
        return if (ruleId == null) profile.copy(idleShuffle = shuffle, idleSceneId = main ?: profile.idleSceneId)
        else updateRule(profile) { it.copy(action = it.action.copy(shuffle = shuffle, sceneId = main ?: it.action.sceneId)) }
    }

    /** Moments backed by a rule can have an intro, an outro and their own transition. */
    val hasSequence: Boolean get() = ruleId != null

    /** Only things that last (charging, a call…) end in a way an outro can follow. */
    val canHaveOutro: Boolean get() = trigger is WhileContext

    fun action(profile: Profile): RuleAction? = rule(profile)?.action

    fun updateAction(profile: Profile, f: (RuleAction) -> RuleAction): Profile = updateRule(profile) { it.copy(action = f(it.action)) }

    fun updateRule(profile: Profile, f: (Rule) -> Rule): Profile {
        val r = rule(profile) ?: return profile
        return profile.copy(rules = profile.rules.map { if (it.id == r.id) f(it) else it })
    }

    /** Whether this moment knows which app, or which person, it is about. */
    val knowsApp: Boolean get() = trigger == OnEvent(EventKey.NOTIFICATION) || trigger == WhileContext(ContextKey.MEDIA_PLAYING) || trigger == WhileContext(ContextKey.LIVE_PROGRESS)
    val knowsPerson: Boolean get() = trigger in PEOPLE

    companion object {
        val ONE_SHOTS = setOf(SceneCategory.SUCCESS, SceneCategory.FAILURE, SceneCategory.CONNECTED, SceneCategory.DISCONNECTED, SceneCategory.ALERT)
        private val PEOPLE = setOf<Trigger>(
            OnEvent(EventKey.NOTIFICATION), OnEvent(EventKey.CALL_MISSED), OnEvent(EventKey.CALL_ENDED), WhileContext(ContextKey.CALL_RINGING), WhileContext(ContextKey.CALL_ACTIVE),
        )

        /** Every moment of [profile]: the built-in ones, then the user's rules. */
        fun all(profile: Profile?): List<Moment> = GlyphContext.entries + profile?.rules.orEmpty().filter { CustomMoment.isCustom(it.id) }.map(::CustomMoment)
        fun byKey(profile: Profile?, key: String): Moment? = all(profile).firstOrNull { it.key == key }
        fun of(profile: Profile, rule: Rule): Moment? = all(profile).firstOrNull { it.rule(profile)?.id == rule.id }
    }
}

/** A rule the user made. */
class CustomMoment(private val source: Rule) : Moment {
    private val kind = TriggerCatalog.of(source.trigger)
    override val key get() = source.id
    override val title get() = source.name
    override val blurb get() = kind?.blurb ?: "Your rule"
    override val category get() = kind?.category ?: SceneCategory.AMBIENT
    override val group get() = MomentGroup.YOURS
    override val ruleId get() = source.id
    override val trigger get() = source.trigger
    override val tag get() = kind?.tag.orEmpty()
    override val custom get() = true

    companion object {
        private const val PREFIX = "user.rule."
        fun isCustom(ruleId: String) = ruleId.startsWith(PREFIX)

        fun create(kind: TriggerCatalog.Kind) = Rule(
            PREFIX + java.util.UUID.randomUUID(), kind.title, kind.trigger,
            RuleAction(kind.look, duration = if (kind.trigger is OnEvent) DurationPolicy.Loops(1) else DurationPolicy.WhileActive, cooldownMs = if (kind.trigger is OnEvent) 500 else 0),
        )
    }
}

/** Everything a rule can start on, grouped the way the picker shows it. */
object TriggerCatalog {
    data class Kind(val shelf: String, val title: String, val blurb: String, val trigger: Trigger, val category: SceneCategory, val look: String, val tag: String = "", val icon: String)

    private fun on(shelf: String, title: String, blurb: String, key: EventKey, look: String, icon: String, category: SceneCategory = SceneCategory.AMBIENT, tag: String = "") = Kind(shelf, title, blurb, OnEvent(key), category, "builtin.$look", tag, icon)
    private fun whileOn(shelf: String, title: String, blurb: String, key: ContextKey, look: String, icon: String, category: SceneCategory = SceneCategory.AMBIENT, tag: String = "") = Kind(shelf, title, blurb, WhileContext(key), category, "builtin.$look", tag, icon)

    private const val MOVE = "Move the phone"
    private const val PHONE = "The phone itself"
    private const val POWER = "Power"
    private const val PEOPLE = "Calls and messages"
    private const val SOUND = "Sound"
    private const val LINKS = "Connections"
    private const val APPS = "Apps"

    val kinds: List<Kind> = listOf(
        on(MOVE, "Shake side to side", "A quick shake left and right", EventKey.SHAKE_SIDEWAYS, "fun.dice", "?", tag = "gesture"),
        on(MOVE, "Shake up and down", "A quick shake up and down", EventKey.SHAKE_UP_DOWN, "fun.confetti", "Gift", tag = "gesture"),
        on(MOVE, "Turn face down", "Laid screen down, matrix up", EventKey.FLIPPED_FACE_DOWN, "fun.swirl", "Arrow", tag = "gesture"),
        on(MOVE, "Turn face up", "Picked up or turned back over", EventKey.FLIPPED_FACE_UP, "fun.cool", "Cool", tag = "gesture"),
        whileOn(MOVE, "While face down", "For as long as it lies screen down", ContextKey.FACE_DOWN, "ambient.plasma", "Eye"),
        on(PHONE, "Unlock", "Each time you unlock", EventKey.UNLOCKED, "unlock.spring", "Unlocked", SceneCategory.SUCCESS, "unlock"),
        whileOn(PHONE, "While locked", "Until you unlock", ContextKey.LOCKED, "clock.night", "Lock", SceneCategory.CLOCK),
        whileOn(PHONE, "While the screen is on", "Screen lit", ContextKey.SCREEN_ON, "ambient.atom", "Idea"),
        whileOn(PHONE, "While the screen is off", "Screen dark", ContextKey.SCREEN_OFF, "clock", "Moon", SceneCategory.CLOCK),
        whileOn(PHONE, "While the torch is on", "Flashlight", ContextKey.TORCH_ON, "clock.lighthouse", "Idea"),
        whileOn(POWER, "While charging", "Plugged in", ContextKey.CHARGING, "charging", "Bolt", SceneCategory.CHARGING),
        whileOn(POWER, "While charging fast", "High-power charging only", ContextKey.CHARGING_FAST, "charging.storm", "Bolt", SceneCategory.CHARGING),
        whileOn(POWER, "While full", "Still plugged in at 100%", ContextKey.BATTERY_FULL, "ambient.plasma", "Battery"),
        whileOn(POWER, "While the battery is low", "15% or less", ContextKey.BATTERY_LOW, "ambient.eye", "Skull"),
        on(POWER, "Charger in", "Plugged in", EventKey.CHARGER_CONNECTED, "charger.bolt", "Plug", SceneCategory.CONNECTED, "charger"),
        on(POWER, "Charger out", "Unplugged", EventKey.CHARGER_DISCONNECTED, "charger.left", "Plug", SceneCategory.DISCONNECTED, "charger"),
        on(PEOPLE, "Notification", "Any app, or just the ones you pick", EventKey.NOTIFICATION, "notification.chat", "Chat", SceneCategory.NOTIFICATION),
        whileOn(PEOPLE, "Phone ringing", "Incoming call", ContextKey.CALL_RINGING, "call.phone", "Call", SceneCategory.CALL),
        whileOn(PEOPLE, "On a call", "While connected", ContextKey.CALL_ACTIVE, "incall.phone", "Call outline", SceneCategory.IN_CALL),
        on(PEOPLE, "Call ended", "After you hang up", EventKey.CALL_ENDED, "ended.hangup", "Hang up", SceneCategory.DISCONNECTED, "ended"),
        on(PEOPLE, "Missed call", "One you didn't pick up", EventKey.CALL_MISSED, "missed.arrow", "Missed", SceneCategory.ALERT, "missed"),
        on(SOUND, "Earphones in", "Wired or wireless", EventKey.HEADPHONES_CONNECTED, "earphones.in", "Earbuds", SceneCategory.CONNECTED, "earphones"),
        on(SOUND, "Earphones out", "Disconnected", EventKey.HEADPHONES_DISCONNECTED, "earphones.out", "Earbud", SceneCategory.DISCONNECTED, "earphones"),
        whileOn(SOUND, "While earphones are in", "Connected", ContextKey.HEADPHONES, "music.buds", "Headphones", SceneCategory.MUSIC),
        whileOn(SOUND, "While music plays", "Any player", ContextKey.MEDIA_PLAYING, "music.waveform", "Note", SceneCategory.MUSIC),
        whileOn(SOUND, "While Do Not Disturb is on", "Focus time", ContextKey.DO_NOT_DISTURB, "clock.night", "No entry", SceneCategory.CLOCK),
        on(SOUND, "Silenced", "Ringer to silent or vibrate", EventKey.SILENT_ON, "silent.mute", "Mute", SceneCategory.ALERT, "silent"),
        on(LINKS, "Wi-Fi connected", "Joined a network", EventKey.WIFI_CONNECTED, "wifi.bounce", "Wi-Fi", SceneCategory.CONNECTED, "wifi"),
        on(LINKS, "Wi-Fi lost", "Left a network", EventKey.WIFI_DISCONNECTED, "wifi.melt", "Wi-Fi", SceneCategory.DISCONNECTED, "wifi"),
        on(LINKS, "Bluetooth connected", "Any device", EventKey.BLUETOOTH_CONNECTED, "bluetooth.waves", "Bluetooth", SceneCategory.CONNECTED, "bluetooth"),
        on(LINKS, "Bluetooth disconnected", "Any device", EventKey.BLUETOOTH_DISCONNECTED, "bluetooth.sink", "Bluetooth", SceneCategory.DISCONNECTED, "bluetooth"),
        whileOn(APPS, "While the camera is open", "Any app", ContextKey.CAMERA_IN_USE, "camera.video", "Camera", SceneCategory.CAMERA),
        whileOn(APPS, "While recording sound", "Microphone in use", ContextKey.MIC_IN_USE, "rec.waveform", "Mic", SceneCategory.RECORDING),
        whileOn(APPS, "While navigating", "Turn-by-turn directions", ContextKey.NAVIGATING, "nav.car", "Car", SceneCategory.NAVIGATION),
        whileOn(APPS, "While a timer runs", "Countdowns", ContextKey.TIMER_RUNNING, "timer.flip", "Clock", SceneCategory.TIMER),
        whileOn(APPS, "While something is on its way", "Deliveries, rides, downloads", ContextKey.LIVE_PROGRESS, "progress.waveform", "Van", SceneCategory.PROGRESS),
    )
    val shelves = kinds.map { it.shelf }.distinct()
    fun of(trigger: Trigger): Kind? = kinds.firstOrNull { it.trigger == trigger }
}
