package dev.glypher.engine.connect

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.AtomicFile
import android.util.Log
import dev.glypher.core.model.AppIds
import dev.glypher.core.model.AppEvent
import dev.glypher.core.model.AppPack
import dev.glypher.core.model.AppTimer
import dev.glypher.core.model.AppValue
import dev.glypher.core.model.ConnectedApp
import dev.glypher.core.model.EventKey
import dev.glypher.core.model.GlyphFormatException
import dev.glypher.core.model.GlyphJson
import dev.glypher.core.model.Scene
import dev.glypher.core.model.withApp
import dev.glypher.core.rules.AppDesk
import dev.glypher.core.rules.AppReply
import dev.glypher.core.rules.ContextEvent
import dev.glypher.data.LibraryRepository
import dev.glypher.data.PackRepository
import dev.glypher.data.SettingsRepository
import dev.glypher.engine.ContextHub
import dev.glypher.engine.safely
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/**
 * Everything about apps that plug into Glypher: finding them, reading their packs, asking the user,
 * and passing on what they report. A pack becomes ordinary glyphs (`PackRepository` → library) and
 * ordinary rules (`Profile.withApp`), so nothing past this class treats an app specially.
 */
class AppLink(
    private val context: Context,
    private val scope: CoroutineScope,
    val packs: PackRepository,
    private val library: LibraryRepository,
    private val settings: SettingsRepository,
    private val hub: ContextHub,
) {
    private val stateFile = AtomicFile(File(context.filesDir, "connect-state"))
    private val wake = Channel<Unit>(Channel.CONFLATED)
    /** Rules follow packs one change at a time, in order. */
    private val profiles = Mutex()

    /** What each app's rules were last made from. In a file, because an app can update while we are not running. */
    private val ruled = PackRepository(File(context.filesDir, "packs-ruled"))
    /** Apps whose pack couldn't be read, with the version it was; not tried again until they are updated. */
    private val unreadable = java.util.concurrent.ConcurrentHashMap<String, Long>()

    val desk = AppDesk(
        pack = { owner -> packs[owner]?.takeIf { it.isOn }?.whole },
        now = System::currentTimeMillis,
        onChange = { states, values -> hub.setApps(states, values); wake.trySend(Unit) },
        onMoment = { owner, moment -> hub.emitNow { ContextEvent(EventKey.CUSTOM, it, owner, attributes = mapOf(ContextEvent.MOMENT to moment)) } },
    )

    init {
        safely("restore app states") {
            // States don't outlive a restart of the phone: the app that started them isn't running either.
            val (boot, text) = stateFile.takeIf { it.baseFile.exists() }?.readFully()?.decodeToString()?.split('\n', limit = 2)?.takeIf { it.size == 2 } ?: listOf("", "")
            if (boot == bootCount()) desk.load(text)
        }
        scope.launch {
            var written: String? = null
            while (true) {
                val next = desk.sweep()
                val now = desk.save()
                if (now != written) safely("keep app states") { write("${bootCount()}\n$now"); written = now }
                val wait = next?.let { (it - System.currentTimeMillis()).coerceAtLeast(1) }
                if (wait == null) wake.receive() else withTimeoutOrNull(wait) { wake.receive() }
                // A burst of values is one write.
                kotlinx.coroutines.delay(200)
            }
        }
        // Rules follow the packs, whoever changed them.
        scope.launch {
            packs.apps.collect { all -> safely("app rules") { profiles.withLock { syncRules(all) } } }
        }
        context.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_PACKAGE_REMOVED && intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return
                scope.launch { safely("look for apps") { scan() } }
            }
        }, IntentFilter().apply { addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REPLACED); addAction(Intent.ACTION_PACKAGE_REMOVED); addDataScheme("package") })
    }

    // ---- finding apps ------------------------------------------------------------------------------

    /** Notices new apps with a pack, updated packs, and apps that are gone. */
    fun scan() {
        val found = context.packageManager.queryBroadcastReceivers(Intent(ACTION_PLUG), 0).map { it.activityInfo.packageName }.distinct()
        found.forEach { safely("read pack of an app") { refresh(it) } }
        packs.apps.value.values.filter { !it.isProject && it.owner !in found && !isInstalled(it.owner) }.forEach { forget(it.owner) }
    }

    /** Reads the pack of [app] if it is new or the app was updated. Returns what we know about it. */
    @Synchronized
    fun refresh(app: String): ConnectedApp? {
        val known = packs[app]
        val stamp = try { context.packageManager.getPackageInfo(app, 0).lastUpdateTime } catch (e: PackageManager.NameNotFoundException) { return known }
        if (known != null && known.stamp == stamp || unreadable[app] == stamp) return known
        val pack = readPack(app) ?: return known.also { unreadable[app] = stamp }
        val next = known?.copy(pack = pack, stamp = stamp) ?: ConnectedApp(app, pack, stamp = stamp)
        packs.put(next)
        return next
    }

    private fun readPack(app: String): AppPack? = try {
        val text = context.packageManager.getResourcesForApplication(app).assets.open(ASSET).use { input ->
            val bytes = input.readNBytes(AppPack.MAX_CHARS + 1)
            if (bytes.size > AppPack.MAX_CHARS) throw GlyphFormatException("The pack is over ${AppPack.MAX_CHARS / 1000} kB")
            bytes.decodeToString()
        }
        val pack = AppPack.decode(text)
        val problems = pack.problems()
        if (problems.isEmpty()) pack else null.also { problems.forEach { Log.w(TAG, "Pack of $app: $it") } }
    } catch (e: java.io.FileNotFoundException) {
        Log.w(TAG, "$app has no assets/$ASSET"); null
    } catch (e: GlyphFormatException) {
        Log.w(TAG, "Pack of $app: ${e.message}"); null
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }

    private fun isInstalled(app: String) = try { context.packageManager.getPackageInfo(app, 0); true } catch (e: PackageManager.NameNotFoundException) { false }

    // ---- the user's decisions ------------------------------------------------------------------------

    fun setAccess(owner: String, access: ConnectedApp.Access) {
        packs.edit(owner) { it.copy(access = access) }
        if (access != ConnectedApp.Access.ALLOWED) desk.forget(owner)
        // Tells the app to look again. It carries nothing, so it doesn't matter who hears it.
        if (!AppIds.isProject(owner)) context.sendBroadcast(Intent(ACTION_PLUG).setPackage(owner))
    }

    fun forget(owner: String) {
        packs.remove(owner)
        desk.forget(owner)
    }

    /** Puts an event back to the way its app made it. */
    suspend fun reset(owner: String, event: String) = profiles.withLock {
        val pack = packs[owner]?.whole ?: return@withLock
        val rule = pack.rule(owner, pack.event(event) ?: return@withLock)
        library.editProfiles { p -> p.copy(rules = p.rules.map { if (it.id == rule.id) rule else it }) }
    }

    /** Plays an event as if its app had reported it, with samples for values that were never sent. */
    fun tryOut(owner: String, event: String) {
        val pack = packs[owner]?.whole ?: return
        val now = System.currentTimeMillis()
        val have = desk.valuesOf(owner)
        val samples = pack.values.filter { v -> have[v.id].isNullOrEmpty() || v.kind == AppValue.Kind.TIMER && (AppTimer.endOf(have[v.id]) ?: Long.MAX_VALUE) <= now }.associate { v ->
            v.id to if (v.kind == AppValue.Kind.TIMER) AppTimer.until(now, now + (v.sample.toLongOrNull() ?: 90).coerceIn(1, 86_400) * 1000) else v.sample
        }
        when (pack.event(event)?.kind) {
            AppEvent.Kind.MOMENT -> desk.moment(owner, event, samples)
            AppEvent.Kind.STATE -> if (desk.isOn(owner, event)) desk.stop(owner, event) else desk.start(owner, event, samples)
            null -> Unit
        }
    }

    /** Everything that shows [original] shows [copy] instead: the user made an app's glyph their own. */
    suspend fun swapGlyph(original: String, copy: String) = profiles.withLock {
        library.editProfiles { p -> p.copy(rules = p.rules.map { r -> if (original in r.action.sceneIds) r.copy(action = r.action.mapScenes { if (it == original) copy else it } ?: r.action) else r }) }
    }

    suspend fun chooseGlyph(owner: String, event: String, scene: String) = profiles.withLock {
        val id = AppIds.rule(owner, event)
        library.editProfiles { p -> p.copy(rules = p.rules.map { if (it.id == id) it.copy(action = it.action.copy(sceneId = scene, shuffle = null)) else it }) }
    }

    // ---- projects ------------------------------------------------------------------------------------

    fun newProject(name: String): ConnectedApp {
        val owner = AppPack.idFor(name, packs.apps.value.keys)
        return ConnectedApp(owner, AppPack(name = name.trim().ifEmpty { "My app" }), ConnectedApp.Access.ALLOWED).also(packs::put)
    }

    /** Opens a pack file as a project. Throws [GlyphFormatException] with a reason worth showing. */
    fun import(text: String): ConnectedApp {
        val pack = AppPack.decode(text)
        pack.problems().firstOrNull()?.let { throw GlyphFormatException("Something is wrong in the pack: $it") }
        return ConnectedApp(AppPack.idFor(pack.name.ifBlank { "pack" }, packs.apps.value.keys), pack, ConnectedApp.Access.ALLOWED).also(packs::put)
    }

    fun editPack(owner: String, f: (AppPack) -> AppPack) { packs.edit(owner) { it.copy(pack = f(it.pack)) } }

    /**
     * The pack as its developer should ship it: what was changed on the events' own pages (glyphs,
     * transitions, intros) written back into it, with the user's glyphs that it uses copied in.
     */
    suspend fun export(owner: String): String {
        val app = packs[owner] ?: throw GlyphFormatException("It's gone")
        var pack = app.pack
        val rules = library.profile(settings.activeProfile())?.rules.orEmpty().associateBy { it.id }
        suspend fun ref(id: String): String {
            if (id.startsWith(AppPack.BUILT_IN)) return id
            if (AppIds.ownerOf(id) == owner) return AppIds.glyphOf(id)!!
            val scene = library.scene(id) ?: return "builtin.success.heart"
            val local = AppPack.idFor(scene.name, pack.glyphs.map { it.id })
            pack = pack.copy(glyphs = pack.glyphs + pack.local(owner, scene).copy(id = local))
            return local
        }
        val events = app.pack.events.map { e ->
            val a = rules[AppIds.rule(owner, e.id)]?.action ?: return@map e
            e.copy(
                glyph = ref(a.sceneId), intro = a.enterSceneId?.let { ref(it) }, outro = a.exitSceneId?.let { ref(it) },
                transition = a.transition, leave = a.exitTransition, introHandover = a.introHandover, outroHandover = a.outroHandover,
                onTop = a.mode == dev.glypher.core.model.DisplayMode.OVERLAY, loops = (a.duration as? dev.glypher.core.model.DurationPolicy.Loops)?.count ?: e.loops,
            )
        }
        pack = pack.copy(events = events)
        pack.problems().firstOrNull()?.let { throw GlyphFormatException(it) }
        return AppPack.encode(pack)
    }

    // ---- calls from apps -------------------------------------------------------------------------------

    /** Null when [app] may go ahead, otherwise what to tell it. */
    fun refusal(app: String): AppReply? = when (refresh(app)?.access) {
        null -> AppReply.NO_PACK
        ConnectedApp.Access.ALLOWED -> null
        ConnectedApp.Access.ASK -> AppReply.ASK
        ConnectedApp.Access.DENIED -> AppReply.DENIED
    }

    /** A glyph made by the app while it runs, new or in place of one in its pack. */
    fun make(app: String, json: String): AppReply {
        if (json.length > MAX_MADE) return AppReply.BAD_GLYPH
        val scene: Scene = try { GlyphJson.decodeScene(json) } catch (e: IllegalArgumentException) { Log.w(TAG, "Glyph from $app: ${e.message}"); return AppReply.BAD_GLYPH }
        val known = packs[app] ?: return AppReply.NO_PACK
        val next = known.copy(made = known.made.filterNot { it.id == scene.id } + scene)
        val problems = next.whole.problems()
        if (problems.isNotEmpty() || next.made.size > MAX_MADE_COUNT) { problems.forEach { Log.w(TAG, "Glyph from $app: $it") }; return AppReply.BAD_GLYPH }
        packs.put(next)
        return AppReply.OK
    }

    // ---- internals --------------------------------------------------------------------------------------

    private suspend fun syncRules(all: Map<String, ConnectedApp>) {
        for (owner in all.keys + ruled.apps.value.keys) {
            // An app nobody has said yes or no to doesn't get a place among the events yet.
            val now = all[owner]?.takeIf { it.access != ConnectedApp.Access.ASK }
            val was = ruled[owner]
            if (now?.whole?.events == was?.pack?.events) continue
            library.editProfiles { it.withApp(owner, was?.pack, now?.whole) }
            // Glyphs don't matter to rules; keep only what does.
            if (now == null) ruled.remove(owner) else ruled.put(ConnectedApp(owner, now.whole.copy(glyphs = emptyList())))
        }
    }

    private fun bootCount() = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0).toString()

    private fun write(text: String) {
        val out = stateFile.startWrite()
        try { out.write(text.toByteArray()); stateFile.finishWrite(out) } catch (e: java.io.IOException) { stateFile.failWrite(out); throw e }
    }

    companion object {
        /** Declared by the library in every app that uses it; also sent back to say "access changed". */
        const val ACTION_PLUG = "dev.glypher.connect.PLUG"
        const val ASSET = "app.glypher"
        private const val TAG = "GlypherConnect"
        private const val MAX_MADE = 200_000
        private const val MAX_MADE_COUNT = 16
    }
}
