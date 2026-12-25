package dev.glypher.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A profile is an ordered rule list plus an idle scene. Order is priority: index 0 wins.
 * Exactly one profile is active at a time.
 */
@Serializable
data class Profile(
    val id: String,
    val name: String,
    /** Shown when no takeover rule is active. Null = matrix off when idle. */
    val idleSceneId: String?,
    val rules: List<Rule> = emptyList(),
    /**
     * Hand-overs the user set for one particular pair of moments: destination key → source key →
     * transition. Keys are rule ids, or [IDLE_KEY] for the idle scene. These beat the destination
     * rule's own transition, which beats the app-wide setting.
     */
    val routes: Map<String, Map<String, Transition>> = emptyMap(),
    /** Looks taking turns as the idle scene. */
    val idleShuffle: Shuffle? = null,
    /** Glyphs for particular people and apps. They become rules of their own in [expanded]. */
    val who: List<WhoRule> = emptyList(),
    /** After the notification animation, show the icon of the app that sent it. */
    val appIcons: Boolean = false,
) {
    fun route(from: String, to: String): Transition? = routes[to]?.get(from)

    /** Sets the hand-over [from] → [to]; null or AUTO goes back to the default. */
    fun withRoute(from: String, to: String, kind: Transition?): Profile {
        val into = routes[to].orEmpty().let { if (kind == null || kind == Transition.AUTO) it - from else it + (from to kind) }
        return copy(routes = if (into.isEmpty()) routes - to else routes + (to to into))
    }

    /**
     * The profile as the engine runs it: every [WhoRule] turned into ordinary rules, placed just above
     * the general rule for the same thing, so they beat it but never, say, an alarm.
     */
    fun expanded(): Profile {
        val ready = who.filter { it.enabled && it.isReady }
        if (ready.isEmpty() && !appIcons) return this
        val notification = OnEvent(EventKey.NOTIFICATION)
        val ringing = WhileContext(ContextKey.CALL_RINGING)
        val messages = { like: Rule? -> ready.mapNotNull { it.messageRule(like) } }
        val calls = { like: Rule? -> ready.mapNotNull { it.callRule(like) } }
        val firstMessage = rules.indexOfFirst { it.trigger == notification }
        val firstCall = rules.indexOfFirst { it.trigger == ringing }
        return copy(
            rules = buildList {
                if (firstCall < 0) addAll(calls(null))
                if (firstMessage < 0) addAll(messages(null))
                rules.forEachIndexed { i, rule ->
                    if (i == firstCall) addAll(calls(rule))
                    if (i == firstMessage) addAll(messages(rule))
                    add(if (appIcons && rule.trigger == notification) rule.withAppIcon() else rule)
                }
            },
        )
    }

    /**
     * The rule's own glyph becomes the intro, and the sender's icon what stays. It takes the matrix over,
     * because an icon drawn on top of a clock can't be read. Per-app choices still win.
     */
    private fun Rule.withAppIcon(): Rule {
        // A rule already set to the icon has no other glyph to lead in with.
        val lead = action.enterSceneId ?: action.sceneId.takeIf { it != IconIds.THEIRS }
        return copy(action = action.copy(sceneId = IconIds.THEIRS, enterSceneId = lead, shuffle = null, mode = DisplayMode.TAKEOVER))
    }

    companion object {
        const val IDLE_KEY = "idle"
    }
}

/**
 * "When Sam or Alex writes to me in WhatsApp or Discord mentioning 'urgent', show the cat; when they
 * call, show the running person." An empty list means "any".
 */
@Serializable
data class WhoRule(
    val id: String,
    /** What the user calls it; blank = described by who and where. */
    val name: String = "",
    val enabled: Boolean = true,
    /** Package names. */
    val apps: List<String> = emptyList(),
    /** People or chats, as the apps show them: one person's aliases, or several people. */
    val names: List<String> = emptyList(),
    /**
     * Names that only count in some apps: "lonely mc" on Discord, "Mayank" on WhatsApp. A name not in
     * here counts in every app of [apps]. Keys are entries of [names].
     */
    val nameApps: Map<String, List<String>> = emptyMap(),
    /** At least one of these must be in the message. Calls have no text, so they ignore this. */
    val words: List<String> = emptyList(),
    /** The picture a message turns into after its notification animation. Null = none: just the animation. */
    val messageSceneId: String? = null,
    /** The notification animation for their messages. Null = the one chosen for notifications in Events. */
    val signalSceneId: String? = null,
    /** Null = the usual ringing glyph. */
    val callSceneId: String? = null,
    /** Keep the picture up until the notification is gone, instead of a few seconds. */
    val stay: Boolean = false,
    /** Names picked from contacts, to the contact's lookup key, so a rename in contacts carries over. */
    val contacts: Map<String, String> = emptyMap(),
    /** How their message comes in over what was showing. AUTO = as the usual notification does. */
    val transition: Transition = Transition.AUTO,
    /** How the notification animation turns into their picture. AUTO = the usual hand-over. */
    val handover: Transition = Transition.AUTO,
) {
    /** It says who or where, and shows something. Otherwise it would claim every notification. */
    val isReady: Boolean get() = (apps.isNotEmpty() || names.isNotEmpty() || words.isNotEmpty()) && (messageSceneId != null || signalSceneId != null || callSceneId != null)

    /** [old] is now called [new], everywhere this rule mentions it. */
    fun renamed(old: String, new: String): WhoRule = if (old == new) this else copy(
        names = names.map { if (it == old) new else it }.distinctBy { it.lowercase() },
        nameApps = nameApps.entries.associate { (k, v) -> (if (k == old) new else k) to v },
        contacts = contacts.entries.associate { (k, v) -> (if (k == old) new else k) to v },
    )

    fun mapScenes(swap: (String) -> String?) = copy(messageSceneId = messageSceneId?.let(swap), signalSceneId = signalSceneId?.let(swap), callSceneId = callSceneId?.let(swap))

    /**
     * Their message: the notification animation plays as the intro, hands over to the picture with the
     * usual transitions, and the picture stays for two rounds (or until the notification is gone when it
     * [stay]s), after which whatever was showing comes back. Without a picture it is just the animation,
     * shown the way the usual notification is.
     */
    internal fun messageRule(like: Rule?): Rule? {
        if (messageSceneId == null && signalSceneId == null) return null
        val usual = like?.action ?: RuleAction(signalSceneId ?: messageSceneId!!, duration = DurationPolicy.Loops(2))
        val signal = signalSceneId ?: usual.sceneId
        val action = if (messageSceneId == null) plain(usual, signal) else plain(usual, messageSceneId).copy(
            mode = DisplayMode.TAKEOVER, enterSceneId = signal, duration = if (stay) DurationPolicy.UntilDismissed else DurationPolicy.Loops(2),
            introHandover = handover,
        )
        val timed = if (transition == Transition.AUTO) action else action.copy(transition = transition)
        return rule("message", OnEvent(EventKey.NOTIFICATION), like, FromWho(apps.toSet(), names, words, pinned()), timed).copy(exclusive = true)
    }

    /** With only words to go by there is no telling whose call it is. */
    internal fun callRule(like: Rule?): Rule? = callSceneId?.takeIf { apps.isNotEmpty() || names.isNotEmpty() }?.let { scene ->
        rule("call", WhileContext(ContextKey.CALL_RINGING), like, FromWho(apps.toSet(), names, only = pinned()), plain(like?.action ?: RuleAction(scene), scene))
    }

    private fun pinned() = nameApps.filterKeys { it in names }.filterValues { it.isNotEmpty() }.mapValues { it.value.toSet() }

    /** Every app the rule can hear from: its own, and those its names are tied to. */
    val allApps: List<String> get() = (apps + pinned().values.flatten()).distinct()

    private fun plain(usual: RuleAction, scene: String) =
        usual.copy(sceneId = scene, enterSceneId = null, exitSceneId = null, shuffle = null, variants = emptyList(), cooldownMs = 0)

    private fun rule(kind: String, trigger: Trigger, like: Rule?, who: Condition, action: RuleAction) = Rule(
        "$PREFIX$kind.$id", name.ifBlank { names.firstOrNull() ?: "People & apps" }, trigger, action,
        conditions = like?.conditions?.let { AllOf(listOf(it, who)) } ?: who,
    )

    companion object {
        const val PREFIX = "who."
    }
}

/**
 * "When [trigger] (and [conditions]) show [action].sceneId."
 * See docs/ARCHITECTURE.md "Rule engine" for exact semantics.
 */
@Serializable
data class Rule(
    val id: String,
    val name: String,
    val trigger: Trigger,
    val action: RuleAction,
    val conditions: Condition? = null,
    val enabled: Boolean = true,
    /** An event that starts this rule is not passed on to the rules below. */
    val exclusive: Boolean = false,
)

@Serializable
sealed interface Trigger

/** Level trigger: the rule is active while the context is active. */
@Serializable
@SerialName("while")
data class WhileContext(val context: ContextKey) : Trigger

/** Edge trigger: each matching event starts (or restarts) an activation. */
@Serializable
@SerialName("on")
data class OnEvent(val event: EventKey) : Trigger

/** Level trigger: a connected app says something is going on, e.g. a workout. [app] is the pack's owner. */
@Serializable
@SerialName("while_app")
data class WhileApp(val app: String, val state: String) : Trigger

/** Edge trigger: a connected app says something happened. */
@Serializable
@SerialName("on_app")
data class OnApp(val app: String, val moment: String) : Trigger

/** Goes on for a while, rather than happening and being over. */
val Trigger.lasts: Boolean get() = this is WhileContext || this is WhileApp || this is Always

/** Always active (subject to conditions), e.g. "between 23:00 and 07:00 show the night clock". */
@Serializable
@SerialName("always")
data object Always : Trigger

/** Continuous states the engine tracks. */
@Serializable
enum class ContextKey {
    /** The volume moved in the last moment and a level is worth showing. */
    VOLUME_CHANGING,
    SCREEN_ON,
    SCREEN_OFF,
    LOCKED,
    CHARGING,
    CHARGING_FAST,
    BATTERY_FULL,
    BATTERY_LOW,
    CALL_RINGING,
    CALL_ACTIVE,
    CAMERA_IN_USE,
    TORCH_ON,
    MEDIA_PLAYING,
    LIVE_PROGRESS,
    DO_NOT_DISTURB,
    HEADPHONES,
    FACE_DOWN,
    TIMER_RUNNING,
    /** Set and cleared through the integration API; the name is in Condition/variables. */
    CUSTOM,
    /** Something is looking for Bluetooth devices (e.g. the pairing screen is open). */
    BLUETOOTH_SCANNING,
    /** A Bluetooth device is being paired. */
    BLUETOOTH_PAIRING,
    /** Wi-Fi is joining a network (authenticating, getting an address). */
    WIFI_CONNECTING,
    /** An alarm is going off (the clock app's full-screen alarm notification). */
    ALARM_RINGING,
    /** Turn-by-turn navigation is running. */
    NAVIGATING,
    /** Some app is recording from the microphone. */
    MIC_IN_USE,
    /** The camera and the microphone at the same time. */
    VIDEO_RECORDING,
    SCREEN_RECORDING,
    /** A code scanner has the camera open. Needs usage access to tell it from any other camera app. */
    QR_SCANNING,
    DARK_THEME,
    POWER_SAVER,
}

/** Instantaneous happenings. */
@Serializable
enum class EventKey {
    NOTIFICATION,
    CALL_MISSED,
    CALL_ENDED,
    VOLUME_CHANGED,
    CHARGER_CONNECTED,
    CHARGER_DISCONNECTED,
    UNLOCKED,
    TIMER_FINISHED,
    CUSTOM,
    BLUETOOTH_CONNECTED,
    BLUETOOTH_DISCONNECTED,
    BLUETOOTH_PAIRED,
    BLUETOOTH_PAIR_FAILED,
    WIFI_CONNECTED,
    WIFI_FAILED,
    WIFI_DISCONNECTED,
    BATTERY_FULL,
    BATTERY_LOW,
    HEADPHONES_CONNECTED,
    HEADPHONES_DISCONNECTED,
    SILENT_ON,
    SILENT_OFF,
    DND_ON,
    DND_OFF,
    AIRPLANE_ON,
    AIRPLANE_OFF,
    /** A progress notification (download, delivery) reached the end. */
    PROGRESS_DONE,
    /** Gestures, from the accelerometer (only listened to while a rule uses one). */
    SHAKE_SIDEWAYS,
    SHAKE_UP_DOWN,
    FLIPPED_FACE_DOWN,
    FLIPPED_FACE_UP,
    LOCKED,
    TORCH_ON,
    TORCH_OFF,
    PHOTO_TAKEN,
    VIDEO_SAVED,
    /** A picture appeared while no camera was open: a screenshot or a download. */
    IMAGE_SAVED,
    VIDEO_STARTED,
    SCREEN_RECORDING_ENDED,
    ALARM_STOPPED,
    VIBRATE_ON,
    DARK_ON,
    DARK_OFF,
    POWER_SAVER_ON,
    POWER_SAVER_OFF,
    LOCATION_ON,
    LOCATION_OFF,
}

@Serializable
sealed interface Condition

@Serializable
@SerialName("all")
data class AllOf(val conditions: List<Condition>) : Condition

@Serializable
@SerialName("any")
data class AnyOf(val conditions: List<Condition>) : Condition

@Serializable
@SerialName("not")
data class Not(val condition: Condition) : Condition

/** Local time window in minutes since midnight; may wrap past midnight (e.g. 1380..420). */
@Serializable
@SerialName("time")
data class TimeWindow(val startMinute: Int, val endMinute: Int) : Condition

/** ISO days, 1 = Monday .. 7 = Sunday. */
@Serializable
@SerialName("days")
data class DaysOfWeek(val days: Set<Int>) : Condition

@Serializable
@SerialName("battery")
data class BatteryBetween(val min: Int = 0, val max: Int = 100) : Condition

@Serializable
@SerialName("context")
data class ContextIs(val context: ContextKey, val active: Boolean = true) : Condition

/** Matches the source app of the triggering event (notifications, live progress). */
@Serializable
@SerialName("app")
data class FromApp(val packages: Set<String>) : Condition

/** Matches who a message or call is from, through which app, and what it mentions. Empty = any. */
@Serializable
@SerialName("who")
data class FromWho(
    val apps: Set<String> = emptySet(),
    val names: List<String> = emptyList(),
    val words: List<String> = emptyList(),
    /** Names that only count in these apps, whatever [apps] says. */
    val only: Map<String, Set<String>> = emptyMap(),
) : Condition

/** Matches an event or snapshot attribute, e.g. key "custom.name" equals "washer". */
@Serializable
@SerialName("attr")
data class AttributeEquals(val key: String, val value: String) : Condition

@Serializable
data class RuleAction(
    val sceneId: String,
    val mode: DisplayMode = DisplayMode.TAKEOVER,
    val duration: DurationPolicy = DurationPolicy.WhileActive,
    /** Once shown, keep showing at least this long (anti-flicker). */
    val minDisplayMs: Long = 0,
    /** After an activation ends, ignore new events for this long. */
    val cooldownMs: Long = 0,
    /** How this rule's look arrives on screen. AUTO uses the app-wide setting. */
    val transition: Transition = Transition.AUTO,
    /**
     * Optional intro: played once when the rule takes over, before [sceneId] starts looping
     * (e.g. a plug sliding in before the charging ring).
     */
    val enterSceneId: String? = null,
    /**
     * Optional outro: played once after the rule stops (its context ended), before the next look
     * appears. Skipped when something more important interrupts.
     */
    val exitSceneId: String? = null,
    /** How the look leaves once its moment is over. AUTO = however the next look arrives. */
    val exitTransition: Transition = Transition.AUTO,
    /** How the intro hands over to [sceneId]. AUTO = straight on. */
    val introHandover: Transition = Transition.AUTO,
    /** How [sceneId] hands over to the outro. AUTO = a quick fade. */
    val outroHandover: Transition = Transition.AUTO,
    /** Several looks taking turns instead of just [sceneId]. */
    val shuffle: Shuffle? = null,
    /** Other looks for particular apps or people; the first match wins over [sceneId]. */
    val variants: List<LookVariant> = emptyList(),
    /** Finishing effects laid over the whole picture. Null uses the app-wide one; empty means none. */
    val effects: List<LayerEffect>? = null,
    /**
     * A toy or game (by its id in the toy box) to start when the rule takes over, instead of only
     * showing [sceneId]. A rule held by a state plays it for as long as the state lasts; one started
     * by an event plays one round.
     */
    val toyId: String? = null,
) {
    /** Every look this action can show, main look first. */
    val sceneIds: List<String> get() = (listOf(sceneId) + shuffle?.sceneIds.orEmpty() + variants.mapNotNull { it.sceneId } + listOfNotNull(enterSceneId, exitSceneId)).distinct()

    /**
     * Swaps scene ids; [swap] returns null for a look that is gone. Returns null when no main look is
     * left. Optional parts that lose their look are dropped.
     */
    fun mapScenes(swap: (String) -> String?): RuleAction? {
        val pool = shuffle?.let { s -> s.copy(sceneIds = s.sceneIds.mapNotNull(swap)) }?.takeIf { it.sceneIds.size > 1 }
        return copy(
            sceneId = swap(sceneId) ?: pool?.sceneIds?.first() ?: return null,
            enterSceneId = enterSceneId?.let(swap), exitSceneId = exitSceneId?.let(swap), shuffle = pool,
            variants = variants.mapNotNull { v -> if (v.sceneId == null) v else swap(v.sceneId)?.let { v.copy(sceneId = it) } },
        )
    }
}

/**
 * Looks that take turns. Order is shuffled, but every look gets its turn before any repeats, and
 * the same one never comes up twice in a row (see `LookPicker`).
 */
@Serializable
data class Shuffle(
    val sceneIds: List<String>,
    /** How long one look stays, in minutes of local time. 0 = a new one each time the moment starts. */
    val everyMinutes: Int = DAILY,
) {
    companion object {
        const val EVERY_TIME = 0
        const val HOURLY = 60
        const val DAILY = 1_440
        const val WEEKLY = 10_080
    }
}

/** "For WhatsApp, show Envelope." [sceneId] null = show nothing for this app or person. */
@Serializable
data class LookVariant(
    val match: Match,
    /** Package name, or the person's name as the phone shows it. */
    val value: String,
    val label: String,
    val sceneId: String?,
) {
    @Serializable
    enum class Match { APP, PERSON }
}

@Serializable
enum class DisplayMode {
    /** Replaces everything with lower priority. */
    TAKEOVER,
    /** Drawn on top of the current takeover/idle scene. */
    OVERLAY,
}

@Serializable
sealed interface DurationPolicy {
    /** Level triggers: as long as the context is active. Edge triggers: falls back to 5 s. */
    @Serializable
    @SerialName("while_active")
    data object WhileActive : DurationPolicy

    @Serializable
    @SerialName("for")
    data class ForMillis(val millis: Long) : DurationPolicy

    /** Play the scene's cycle N times (needs Scene.cycleMs or a frames layer). */
    @Serializable
    @SerialName("loops")
    data class Loops(val count: Int) : DurationPolicy

    /** Until the triggering notification is removed or the user dismisses it in-app. */
    @Serializable
    @SerialName("until_dismissed")
    data object UntilDismissed : DurationPolicy
}

/** How one look hands over to the next on the matrix. */
@Serializable
enum class Transition {
    /** Use the app-wide default (Settings). */
    AUTO,
    /** Instant switch. */
    CUT,
    /** Cross-fade. */
    FADE,
    /** Old look fades out completely before the new one fades in. */
    DIP,
    /** LEDs flip over one by one in a fixed random order, like a dot-matrix refresh. */
    DISSOLVE,
    /** A line sweeps from top to bottom. */
    WIPE_DOWN,
    /** A line sweeps from bottom to top. */
    WIPE_UP,
    /** A clock hand sweeps round clockwise from 12. */
    SWEEP,
    /** A circle opens from the centre. */
    IRIS,
    /** The old look slides up and away as the new one rises in. */
    PUSH_UP,
    /** Every lit LED flies outwards while the new picture's LEDs fly in. */
    STARDUST,
    /** The new look spirals out of the centre. */
    VORTEX,
    /** Opens from the middle row to the top and bottom. */
    SHUTTER,
    /** A ragged, glowing front burns outwards. */
    PLASMA,
    /** The old look streams off the top as the new one rises in, LED by LED. */
    RECHARGE,
    /** Odd and even rows slide in from opposite sides. */
    SPLIT,
    /** Opens from the middle column to both sides. */
    CURTAIN,
    /** Rows jitter sideways and swap over one at a time. */
    GLITCH,
    /** A lightning bolt strikes, the matrix flashes, and the new look is left glowing. */
    ZAP,
    /** Corner to corner. */
    DIAGONAL,
    /** Four slats open together. */
    BLINDS,
    CHECKER,
    /** A wave runs outwards with echoes behind it. */
    RIPPLE,
    /** Spokes shoot out and fill in. */
    STARBURST,
    PUSH_DOWN, PUSH_LEFT, PUSH_RIGHT,
    /** The old look rushes past; the new one grows out of the centre. */
    ZOOM,
    /** Turns over like a coin. */
    FLIP,
    /** The old look drips away. */
    MELT,
    /** The new look falls in, drop by drop. */
    RAINFALL,
    /** Opens along a jumping waveform. */
    WAVEFORM,
    PIXELATE,
    /** The new look drops in and bounces. */
    BOUNCE,
    FLASH,
}
