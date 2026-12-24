package dev.glypher.app.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import dev.glypher.app.BuildConfig
import dev.glypher.data.SettingsRepository
import dev.glypher.engine.GlypherRuntime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** One published version of Glypher. */
data class Release(val version: Version, val notes: String, val apkUrl: String, val size: Long, val sha256: String?)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object Latest : UpdateState
    data class Available(val release: Release, val prompt: Boolean = false) : UpdateState
    data class Downloading(val release: Release, val bytes: Long) : UpdateState {
        val part: Float get() = if (release.size > 0) (bytes.toFloat() / release.size).coerceIn(0f, 1f) else 0f
    }
    /** Downloaded and checked; installing takes one tap. */
    data class Ready(val release: Release, val file: File) : UpdateState
    data class Installing(val release: Release) : UpdateState
    data class Failed(val reason: String, val release: Release? = null) : UpdateState
}

/**
 * Updates Glypher from its own GitHub releases: look, download, check, hand to Android's installer.
 * Android only accepts an update signed with the same key as the installed app, so a tampered file
 * cannot be installed even if every check here were fooled. Nothing about the phone is sent.
 */
class Updater private constructor(private val context: Context, private val scope: CoroutineScope, private val settings: SettingsRepository) {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()
    val installed: Version = Version.parse(BuildConfig.VERSION_NAME) ?: Version(0, 0, 0)

    private var job: Job? = null
    private val folder get() = File(context.cacheDir, "updates")

    /**
     * True from the moment the app is opened until GitHub has answered. Not tied to the process: the
     * toy and the notification listener keep that alive for days, through many openings of the app.
     */
    @Volatile private var justOpened = true

    /** The app's screen was newly opened, as opposed to returned to: the next check asks GitHub and may pop up again. */
    fun opened() {
        justOpened = true
    }

    /**
     * Check on foreground entry, without interrupting a download. The first one after the app is
     * opened always asks GitHub; later ones at most every few hours, leaving a downloaded update be.
     */
    fun checkQuietly() {
        if (job?.isActive == true) return
        if (!justOpened && (state.value is UpdateState.Ready || state.value is UpdateState.Installing)) return
        job = scope.launch(Dispatchers.IO) {
            try {
                if (!settings.settings.first().autoUpdate) return@launch
                val last = settings.note(LAST_CHECK)?.toLongOrNull()
                if (!justOpened && !checkDue(last, System.currentTimeMillis())) return@launch
                val found = latest()
                currentCoroutineContextActive()
                if (!settings.settings.first().autoUpdate) return@launch
                justOpened = false
                settings.setNote(LAST_CHECK, System.currentTimeMillis().toString())
                val next = releaseResult(installed, found, automatic = true, dismissed = settings.note(DISMISSED)?.let(Version::parse))
                _state.value = afterCheck(state.value, next)
            } catch (_: IOException) {
                // Leave the current offer intact and retry on the next foreground entry.
            }
        }
    }

    /** "Later": this release won't pop up again. The next one will. */
    fun dismissPrompt(offer: UpdateState.Available) {
        _state.compareAndSet(offer, offer.copy(prompt = false))
        scope.launch(Dispatchers.IO) { settings.setNote(DISMISSED, offer.release.version.toString()) }
    }

    fun check() = start {
        _state.value = UpdateState.Checking
        val found = latest()
        settings.setNote(LAST_CHECK, System.currentTimeMillis().toString())
        _state.value = releaseResult(installed, found, automatic = false)
    }

    fun download(release: Release) = start { fetch(release) }

    fun cancel() {
        val release = (_state.value as? UpdateState.Downloading)?.release
        job?.cancel()
        job = null
        _state.value = release?.let { UpdateState.Available(it) } ?: UpdateState.Idle
    }

    /** False until the user lets Glypher install apps, which Android asks for once. */
    fun mayInstall(): Boolean = context.packageManager.canRequestPackageInstalls()
    fun askToInstall(from: Context) = from.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", context.packageName, null)))

    fun install(ready: UpdateState.Ready) = start {
        _state.value = UpdateState.Installing(ready.release)
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(ready.file.length())
            setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("glypher", 0, ready.file.length()).use { out ->
                ready.file.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val result = Intent(context, InstallResult::class.java)
            session.commit(PendingIntent.getBroadcast(context, id, result, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE).intentSender)
        }
    }

    internal fun installFailed(reason: String) {
        val release = (_state.value as? UpdateState.Installing)?.release
        _state.value = UpdateState.Failed(reason, release)
    }

    /** The version that just arrived by an update, once; null on every other start. */
    suspend fun justUpdatedFrom(): Version? {
        val seen = settings.note(SEEN)?.let(Version::parse)
        if (seen != installed) settings.setNote(SEEN, installed.toString())
        if (seen == null || seen >= installed) return null
        withContext(Dispatchers.IO) { folder.deleteRecursively() }
        return seen
    }

    private fun start(work: suspend () -> Unit) {
        job?.cancel()
        job = scope.launch(Dispatchers.IO) {
            val release = when (val s = _state.value) { is UpdateState.Available -> s.release; is UpdateState.Ready -> s.release; is UpdateState.Failed -> s.release; else -> null }
            try {
                work()
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                Log.w(TAG, "Update failed", e)
                _state.value = UpdateState.Failed(e.message?.takeIf { e is UpdateException } ?: "Couldn't reach GitHub. Check your connection.", release)
            } catch (e: SecurityException) {
                _state.value = UpdateState.Failed("Android wouldn't let Glypher install this.", release)
            }
        }
    }

    private class UpdateException(message: String) : IOException(message)

    private fun latest(): Release? {
        val connection = open(LATEST)
        try {
            return when (connection.responseCode) {
                200 -> try { parse(connection.inputStream.bufferedReader().readText()) } catch (e: JSONException) { throw UpdateException("GitHub's answer made no sense. Try again later.") }
                404 -> null // nothing released yet
                403, 429 -> throw UpdateException("GitHub is busy. Try again in an hour.")
                else -> throw UpdateException("GitHub said no (${connection.responseCode}).")
            }
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun fetch(release: Release) {
        val target = File(folder.apply { mkdirs() }, "glypher-${release.version}.apk")
        folder.listFiles()?.forEach { if (it != target) it.delete() }
        if (!(target.exists() && target.length() == release.size && matches(target, release))) {
            _state.value = UpdateState.Downloading(release, 0)
            val part = File(folder, "download.part")
            val connection = open(release.apkUrl)
            try {
                if (connection.responseCode != 200) throw UpdateException("The download isn't there (${connection.responseCode}).")
                connection.inputStream.use { input ->
                    part.outputStream().use { out ->
                        val buffer = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            currentCoroutineContextActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                            total += n
                            _state.value = UpdateState.Downloading(release, total)
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
            if (!matches(part, release)) { part.delete(); throw UpdateException("The download arrived damaged. Try again.") }
            part.renameTo(target)
        }
        // One more look before offering it: this must be Glypher, and not an older one.
        val info = context.packageManager.getPackageArchiveInfo(target.path, PackageManager.PackageInfoFlags.of(0))
        if (info?.packageName != context.packageName) { target.delete(); throw UpdateException("That file isn't Glypher.") }
        _state.value = UpdateState.Ready(release, target)
    }

    private suspend fun currentCoroutineContextActive() = kotlinx.coroutines.currentCoroutineContext().ensureActive()

    private fun matches(file: File, release: Release): Boolean {
        if (release.size > 0 && file.length() != release.size) return false
        val expected = release.sha256 ?: return true
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) { val n = input.read(buffer); if (n < 0) break; digest.update(buffer, 0, n) }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }.equals(expected, ignoreCase = true)
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        setRequestProperty("Accept", if (url == LATEST) "application/vnd.github+json" else "application/octet-stream")
        setRequestProperty("User-Agent", "Glypher")
    }

    companion object {
        const val REPO = "Kono-o/glypher"
        const val PAGE = "https://github.com/$REPO"
        private const val LATEST = "https://api.github.com/repos/$REPO/releases/latest"
        private const val TAG = "GlypherUpdate"
        private const val LAST_CHECK = "update_checked"
        private const val SEEN = "version_seen"
        private const val DISMISSED = "update_dismissed"
        private const val EVERY_MS = 3 * 3_600_000L
        internal fun checkDue(last: Long?, now: Long) = last == null || now - last !in 0 until EVERY_MS

        /** A download that is waiting stays, unless there is something to pop up about. */
        internal fun afterCheck(before: UpdateState, found: UpdateState): UpdateState {
            val waiting = before as? UpdateState.Ready ?: return found
            val offer = found as? UpdateState.Available ?: return found
            return if (!offer.prompt && offer.release.version == waiting.release.version) waiting else found
        }

        /** Automatic checks pop up, unless the user already said Later to this very release. */
        internal fun releaseResult(installed: Version, found: Release?, automatic: Boolean, dismissed: Version? = null): UpdateState =
            if (found == null || found.version <= installed) UpdateState.Latest
            else UpdateState.Available(found, prompt = automatic && found.version != dismissed)

        @Volatile private var instance: Updater? = null
        fun get(context: Context): Updater = instance ?: synchronized(this) {
            instance ?: GlypherRuntime.get(context).let { Updater(it.appContext, it.scope, it.settings) }.also { instance = it }
        }

        internal fun parse(json: String): Release? {
            val o = JSONObject(json)
            val version = Version.parse(o.getString("tag_name")) ?: return null
            val assets = o.getJSONArray("assets")
            val apk = (0 until assets.length()).map(assets::getJSONObject).firstOrNull { it.getString("name").endsWith(".apk") } ?: return null
            return Release(
                version, o.optString("body").trim(), apk.getString("browser_download_url"), apk.optLong("size"),
                apk.optString("digest").takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:"),
            )
        }
    }
}

/** What Android's installer has to say. */
class InstallResult : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            // Android wants to ask the user itself.
            PackageInstaller.STATUS_PENDING_USER_ACTION -> intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                ?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            PackageInstaller.STATUS_SUCCESS -> Unit // The app is replaced and restarted before this matters.
            PackageInstaller.STATUS_FAILURE_ABORTED -> Updater.get(context).installFailed("Cancelled.")
            PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                Updater.get(context).installFailed("This copy of Glypher was signed differently, so Android won't replace it. Install the new one from GitHub by hand.")
            PackageInstaller.STATUS_FAILURE_STORAGE -> Updater.get(context).installFailed("Not enough space.")
            else -> Updater.get(context).installFailed("Android couldn't install it (code $status).")
        }
    }
}
