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
import dev.glypher.core.model.ContextKey
import dev.glypher.core.model.EventKey
import dev.glypher.core.rules.ContextEvent
import dev.glypher.engine.GlypherRuntime
import dev.glypher.engine.safely

/**
 * Notification access powers four contexts without any other permission:
 * - NOTIFICATION events (package, dismiss key) for per-app rules,
 * - the caller's name from the dialer's CallStyle notification,
 * - live progress (ongoing notifications with a progress bar, e.g. deliveries),
 * - media sessions (MediaSessionManager requires an enabled listener component).
 *
 * Privacy: notification titles/text are never stored or logged. Only values that a scene can show
 * (caller name, media title/artist, progress) are kept in memory, and only while relevant.
 */
class GlypherNotificationListener : NotificationListenerService() {

    private val handler = Handler(Looper.getMainLooper())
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
        activeNotifications?.forEach { inspect(it, posted = false) }
        hub.setValues(mapOf("listener.connected" to "true"))
    }

    override fun onListenerDisconnected() {
        sessions?.removeOnActiveSessionsChangedListener(sessionListener)
        controllers.forEach { (c, cb) -> c.unregisterCallback(cb) }
        controllers.clear()
        GlypherRuntime.get(this).hub.apply {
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

    /** Notifications that stand for an ongoing state, by key. */
    private val alarms = HashSet<String>()
    private val navigation = HashSet<String>()
    private val timers = HashSet<String>()
    private val screenRecordings = HashSet<String>()

    private fun endProgress(hub: dev.glypher.engine.ContextHub) {
        progressKey = null
        hub.setActive(ContextKey.LIVE_PROGRESS, false)
        hub.setValues(mapOf("progress.percent" to null, "progress.app" to null))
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
    private fun count(hub: dev.glypher.engine.ContextHub) = safely("count notifications") {
        val waiting = activeNotifications.orEmpty().count { it.isClearable && it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }
        hub.setValues(mapOf("notif.count" to waiting.toString()))
    }

    private fun inspect(sbn: StatusBarNotification, posted: Boolean) {
        if (sbn.packageName == packageName) return
        val hub = GlypherRuntime.get(this).hub
        val n = sbn.notification
        val extras = n.extras

        // Caller name from the dialer's incoming-call notification (CallStyle carries a Person).
        if (n.category == Notification.CATEGORY_CALL) {
            val person = extras.getParcelable(Notification.EXTRA_CALL_PERSON, android.app.Person::class.java)
            person?.name?.toString()?.takeIf { it.isNotBlank() }?.let { hub.setValues(mapOf("call.name" to it)) }
            return
        }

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
        val max = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        if (ongoing && max > 0) {
            val progress = extras.getInt(Notification.EXTRA_PROGRESS, 0)
            progressKey = sbn.key
            lastPercent = progress * 100 / max
            hub.setActive(ContextKey.LIVE_PROGRESS, true)
            hub.setValues(mapOf("progress.percent" to lastPercent.toString(), "progress.app" to sbn.packageName))
            return
        }
        // The progress notification turned into something else (e.g. "Download complete").
        if (sbn.key == progressKey) endProgress(hub)

        // Ordinary alerting notifications become events. Skip ongoing, group summaries and silent updates.
        val isSummary = n.flags and Notification.FLAG_GROUP_SUMMARY != 0
        val onlyAlertOnce = n.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0
        if (posted && !ongoing && !isSummary && !(onlyAlertOnce && sbn.isOngoing)) {
            // Who a message is from, so a person can have their own look. In memory only.
            val sender = runCatching { Notification.MessagingStyle.Message.getMessagesFromBundleArray(extras.getParcelableArray(Notification.EXTRA_MESSAGES, android.os.Parcelable::class.java)) }.getOrNull()
                ?.lastOrNull()?.senderPerson?.name?.toString()
                ?: extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.takeIf { n.category == Notification.CATEGORY_MESSAGE }
            latestKey = sbn.key
            hub.setValues(mapOf("notif.person" to sender, "notif.app" to appLabel(sbn.packageName)))
            hub.emitNow { now ->
                ContextEvent(
                    EventKey.NOTIFICATION, now, sourcePackage = sbn.packageName, dismissKey = sbn.key,
                    attributes = sender?.let { mapOf(ContextEvent.PERSON to it) }.orEmpty(),
                )
            }
        }
    }

    private fun trackSessions(list: List<MediaController>) {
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
        val playing = list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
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
}
