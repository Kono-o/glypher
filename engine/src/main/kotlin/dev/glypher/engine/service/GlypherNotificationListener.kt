package dev.glypher.engine.service

import android.app.Notification
import android.content.ComponentName
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.telecom.TelecomManager
import dev.glypher.core.model.ContextKey
import dev.glypher.core.model.EventKey
import dev.glypher.core.model.MediaPlayers
import dev.glypher.core.rules.Arrival
import dev.glypher.core.rules.ContextEvent
import dev.glypher.engine.GlypherRuntime
import dev.glypher.engine.safely

/**
 * Notification access powers four contexts without any other permission:
 * - NOTIFICATION events (package, dismiss key) for per-app rules,
 * - the caller's name from the dialer's CallStyle notification, and calls in apps like WhatsApp,
 * - live progress (ongoing notifications with a progress bar, e.g. deliveries),
 * - media sessions (MediaSessionManager requires an enabled listener component).
 *
 * Privacy: notification titles/text are never stored or logged. Only values that a scene can show
 * (caller name, media title/artist, progress) are kept in memory, and only while relevant. The names of
 * the last few senders are also held in memory, to be offered when choosing people. A message's text
 * is read only while some rule looks for words in it, and is dropped once the rules have been checked.
 */
class GlypherNotificationListener : NotificationListenerService() {

    private val handler = Handler(Looper.getMainLooper())
    /** Reading the notifications already up is a binder call meant for a worker thread. */
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor { Thread(it, "glypher-notifications") }
    private var sessions: MediaSessionManager? = null
    private val controllers = HashMap<MediaController, MediaController.Callback>()
    private val sessionListener = MediaSessionManager.OnActiveSessionsChangedListener { list -> trackSessions(list.orEmpty()) }

    override fun onListenerConnected() {
        val hub = GlypherRuntime.get(this).hub
        val msm = getSystemService(MediaSessionManager::class.java)
        sessions = msm
        val me = ComponentName(this, GlypherNotificationListener::class.java)
        safely("track media sessions") {
            msm.addOnActiveSessionsChangedListener(sessionListener, me, handler)
            trackSessions(msm.getActiveSessions(me))
        }
        hub.mediaChanged = { publishMedia(players) }
        // Reading what's already there is a binder call meant for a worker thread; the results are
        // looked at back on the main thread, with every other notification callback.
        worker.execute {
            val waiting = runCatching { activeNotifications }.getOrNull()
            handler.post { waiting?.forEach { inspect(it, posted = false) } }
        }
        hub.setValues(mapOf("listener.connected" to "true"))
    }

    override fun onListenerDisconnected() {
        sessions?.removeOnActiveSessionsChangedListener(sessionListener)
        controllers.forEach { (c, cb) -> c.unregisterCallback(cb) }
        controllers.clear()
        GlypherRuntime.get(this).hub.apply {
            mediaChanged = null
            calls.forgetApps()
            setActive(ContextKey.MEDIA_PLAYING, false)
            setActive(ContextKey.LIVE_PROGRESS, false)
            setActive(ContextKey.ALARM_RINGING, false)
            setActive(ContextKey.NAVIGATING, false)
            setActive(ContextKey.TIMER_RUNNING, false)
            setActive(ContextKey.SCREEN_RECORDING, false)
            setValues(mapOf("listener.connected" to null))
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        inspect(sbn, posted = true)
        count(GlypherRuntime.get(this).hub)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        val hub = GlypherRuntime.get(this).hub
        hub.dismiss(sbn.key)
        hub.calls.gone(sbn.key)
        if (sbn.key == latestKey) hub.setValues(mapOf("notif.person" to null, "notif.app" to null))
        count(hub)
        if (sbn.key == progressKey) endProgress(hub)
        track(hub, sbn.key, null)
    }

    private var progressKey: String? = null
    /** The notification `{notif.person}` and `{notif.app}` are about; both are forgotten with it. */
    private var latestKey: String? = null

    private fun appLabel(name: String): String? = runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(name, 0)).toString() }.getOrNull()

    private var lastPercent = 0
    private val arrival = Arrival()

    /** Notifications that stand for an ongoing state, by key. */
    private val alarms = HashSet<String>()
    private val navigation = HashSet<String>()
    private val timers = HashSet<String>()
    private val screenRecordings = HashSet<String>()

    private fun endProgress(hub: dev.glypher.engine.ContextHub) {
        progressKey = null
        hub.setActive(ContextKey.LIVE_PROGRESS, false)
        hub.setValues(mapOf("progress.percent" to null, "progress.app" to null, "progress.minutes" to null))
        if (lastPercent >= 90) hub.emitNow { ContextEvent(EventKey.PROGRESS_DONE, it) }
        lastPercent = 0
    }

    /** Files [key] under the state it represents (or none), and refreshes those contexts. */
    private fun track(hub: dev.glypher.engine.ContextHub, key: String, into: MutableSet<String>?) {
        listOf(alarms, navigation, timers, screenRecordings).forEach { if (it !== into) it.remove(key) }
        into?.add(key)
        if (alarms.isEmpty() && hub.real(ContextKey.ALARM_RINGING)) hub.emitNow { ContextEvent(EventKey.ALARM_STOPPED, it) }
        if (screenRecordings.isEmpty() && hub.real(ContextKey.SCREEN_RECORDING)) hub.emitNow { ContextEvent(EventKey.SCREEN_RECORDING_ENDED, it) }
        hub.setActive(ContextKey.SCREEN_RECORDING, screenRecordings.isNotEmpty())
        hub.setActive(ContextKey.ALARM_RINGING, alarms.isNotEmpty())
        hub.setActive(ContextKey.NAVIGATING, navigation.isNotEmpty())
        hub.setActive(ContextKey.TIMER_RUNNING, timers.isNotEmpty())
    }

    /** How many notifications are waiting, for the `{notif.count}` value. Only the number is kept. */
    private fun count(hub: dev.glypher.engine.ContextHub) = worker.execute {
        safely("count notifications") {
            val waiting = activeNotifications.orEmpty().count { it.isClearable && it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }
            hub.setValues(mapOf("notif.count" to waiting.toString()))
        }
    }

    private fun isPhoneApp(name: String) = name in PHONE_APPS || name == runCatching { getSystemService(TelecomManager::class.java)?.defaultDialerPackage }.getOrNull()

    /** A call in the phone app or in any other. Returns false when it only looks like one (e.g. "Missed call"). */
    private fun call(hub: dev.glypher.engine.ContextHub, sbn: StatusBarNotification): Boolean {
        val n = sbn.notification
        val extras = n.extras
        val type = extras.getInt(Notification.EXTRA_CALL_TYPE, 0)
        val ongoing = n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE) != 0
        val named = extras.getParcelable(Notification.EXTRA_CALL_PERSON, android.app.Person::class.java)?.name?.toString()?.takeIf { it.isNotBlank() }
        if (hub.telephonyHeard && isPhoneApp(sbn.packageName)) {
            hub.calls.phoneCaller(sbn.key, sbn.packageName, named)
            named?.let { meet(hub, it, sbn.packageName, callPhoto(extras)) }
            return true
        }
        if (type == 0 && !ongoing && n.fullScreenIntent == null) return false
        val name = named ?: extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.takeIf { it.isNotBlank() }
        val ringing = when (type) {
            CALL_INCOMING, CALL_SCREENING -> true
            0 -> n.fullScreenIntent != null && !extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)
            else -> false
        }
        hub.calls.app(sbn.key, sbn.packageName, name, ringing)
        name?.let { meet(hub, it, sbn.packageName, callPhoto(extras) ?: n.getLargeIcon()) }
        return true
    }

    private fun callPhoto(extras: android.os.Bundle) = extras.getParcelable(Notification.EXTRA_CALL_PERSON, android.app.Person::class.java)?.icon

    /**
     * Somebody wrote or called: offer them when choosing people, with their picture, and keep the picture
     * of anyone the user already chose. Pictures of anybody else stay in memory only.
     */
    private fun meet(hub: dev.glypher.engine.ContextHub, name: String, app: String, icon: android.graphics.drawable.Icon?) {
        if (icon == null) { hub.met(name, app); return }
        // Loading a picture may read a file or another app's resources: never on the main thread.
        worker.execute {
            safely("meet a sender") {
                val photo = dev.glypher.engine.Faces.bitmap(this, icon)
                hub.met(name, app, photo)
                if (photo != null && dev.glypher.engine.Faces.key(name) in hub.chosenNames && !dev.glypher.engine.Faces.has(this, name)) {
                    dev.glypher.engine.Faces.save(this, name, photo)
                }
            }
        }
    }

    private fun inspect(sbn: StatusBarNotification, posted: Boolean) {
        if (sbn.packageName == packageName) return
        val runtime = GlypherRuntime.get(this)
        if (posted) runtime.icons.need(sbn.packageName)
        val hub = runtime.hub
        val n = sbn.notification
        val extras = n.extras

        if (n.category == Notification.CATEGORY_CALL && call(hub, sbn)) return
        // A call notification can turn into an ordinary one ("Missed call") under the same key.
        hub.calls.gone(sbn.key)

        val ongoing = n.flags and Notification.FLAG_ONGOING_EVENT != 0

        // States carried by notifications: a ringing alarm (full-screen alarm notification),
        // turn-by-turn navigation, and a running countdown timer.
        val state = when {
            n.category == Notification.CATEGORY_ALARM && n.fullScreenIntent != null -> alarms
            // The system's recorder keeps a notification up for as long as it records.
            ongoing && sbn.packageName == "com.android.systemui" && n.channelId == "screen_record" -> screenRecordings
            n.category == Notification.CATEGORY_NAVIGATION && ongoing -> navigation
            ongoing && extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN) && n.`when` > System.currentTimeMillis() -> timers
            else -> null
        }
        track(hub, sbn.key, state)
        if (state != null) return

        // Live progress: an ongoing notification with a determinate progress bar.
        // Android's Live Updates (ProgressStyle) fill in the same two numbers. Deliveries and rides that
        // only say "arriving in 12 mins" count too; the words are read here and forgotten.
        val max = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val live = n.flags and Notification.FLAG_PROMOTED_ONGOING != 0 || sbn.packageName in Arrival.APPS
        val minutes = if (!ongoing || !live) null else (listOf(if (android.os.Build.VERSION.SDK_INT >= 36) n.shortCriticalText else null) +
            listOf(Notification.EXTRA_TITLE, Notification.EXTRA_TEXT, Notification.EXTRA_SUB_TEXT, Notification.EXTRA_BIG_TEXT).map(extras::getCharSequence))
            .firstNotNullOfOrNull { it?.let { text -> Arrival.minutes(text.toString()) } }
        if (ongoing && (max > 0 || minutes != null)) {
            progressKey = sbn.key
            lastPercent = if (max > 0) (extras.getInt(Notification.EXTRA_PROGRESS, 0).toLong() * 100 / max).toInt() else arrival.percent(sbn.key, minutes!!)
            hub.setActive(ContextKey.LIVE_PROGRESS, true)
            hub.setValues(mapOf("progress.percent" to lastPercent.toString(), "progress.app" to sbn.packageName, "progress.minutes" to minutes?.toString()))
            return
        }
        // The progress notification turned into something else (e.g. "Download complete").
        if (sbn.key == progressKey) endProgress(hub)

        // Ordinary alerting notifications become events. Skip ongoing, group summaries and silent updates.
        val isSummary = n.flags and Notification.FLAG_GROUP_SUMMARY != 0
        val onlyAlertOnce = n.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0
        if (ongoing || isSummary) return
        // Who a message is from, so a person can have their own look. In memory only.
        val message = runCatching { Notification.MessagingStyle.Message.getMessagesFromBundleArray(extras.getParcelableArray(Notification.EXTRA_MESSAGES, android.os.Parcelable::class.java)) }.getOrNull()?.lastOrNull()
        // No sender means the user wrote it: the app only added their reply to the notification.
        if (message != null && message.senderPerson == null) return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.takeIf { it.isNotBlank() }
        val sender = message?.senderPerson?.name?.toString() ?: title?.takeIf { n.category == Notification.CATEGORY_MESSAGE }
        val chat = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.takeIf { it.isNotBlank() }
        // A group's own picture is the large icon; a person's is on their message, or the large icon in a chat with them alone.
        chat?.let { meet(hub, it, sbn.packageName, n.getLargeIcon()) }
        (sender ?: title?.takeIf { n.category == Notification.CATEGORY_SOCIAL || n.category == Notification.CATEGORY_EMAIL })
            ?.let { meet(hub, it, sbn.packageName, message?.senderPerson?.icon ?: n.getLargeIcon().takeIf { chat == null }) }
        if (posted && !(onlyAlertOnce && sbn.isOngoing)) {
            latestKey = sbn.key
            hub.setValues(mapOf("notif.person" to sender, "notif.app" to appLabel(sbn.packageName)))
            val text = if (hub.wantsText) message?.text ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT) else null
            hub.emitNow { now ->
                ContextEvent(
                    EventKey.NOTIFICATION, now, sourcePackage = sbn.packageName, dismissKey = sbn.key,
                    attributes = buildMap {
                        sender?.let { put(ContextEvent.PERSON, it) }
                        chat?.let { put(ContextEvent.CHAT, it) }
                        title?.let { put(ContextEvent.TITLE, it) }
                        text?.let { put(ContextEvent.TEXT, it.toString()) }
                    },
                )
            }
        }
    }

    private var players: List<MediaController> = emptyList()

    private fun trackSessions(list: List<MediaController>) {
        players = list
        controllers.forEach { (c, cb) -> c.unregisterCallback(cb) }
        controllers.clear()
        list.forEach { controller ->
            val cb = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = publishMedia(list)
                override fun onMetadataChanged(metadata: MediaMetadata?) = publishMedia(list)
            }
            controller.registerCallback(cb, handler)
            controllers[controller] = cb
        }
        publishMedia(list)
    }

    private fun publishMedia(list: List<MediaController>) {
        val hub = GlypherRuntime.get(this).hub
        val choices = hub.mediaChoices
        // Only players the user counts as music: a clip in a feed is not.
        val playing = list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING && MediaPlayers.allows(it.packageName, choices) }
        hub.setActive(ContextKey.MEDIA_PLAYING, playing != null)
        val md = playing?.metadata
        hub.setValues(
            mapOf(
                "media.title" to md?.getString(MediaMetadata.METADATA_KEY_TITLE),
                "media.artist" to md?.getString(MediaMetadata.METADATA_KEY_ARTIST),
                "media.app" to playing?.packageName,
            ),
        )
    }

    private companion object {
        /** Parts of the system that may show a phone call besides the default phone app. */
        val PHONE_APPS = setOf("com.android.server.telecom", "com.android.incallui", "com.android.dialer", "com.google.android.dialer")

        // Values of Notification.EXTRA_CALL_TYPE (the constants themselves are hidden).
        const val CALL_INCOMING = 1
        const val CALL_SCREENING = 3
    }
}
