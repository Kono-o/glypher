package dev.glypher.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import androidx.core.content.ContextCompat
import dev.glypher.core.matrix.Frame
import dev.glypher.core.model.IconIds
import dev.glypher.core.model.Scene
import dev.glypher.core.render.IconGlyphs
import dev.glypher.core.render.IconRaster
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/**
 * Every installed app's icon as a glyph. Rastered on the device from the icon the app ships (its
 * themed silhouette when it has one), and remembered until the app is updated.
 */
class AppIcons(context: Context, private val scope: CoroutineScope) {
    private val context = context.applicationContext
    private val pm = this.context.packageManager
    private val cache = File(this.context.filesDir, "app-icons.txt")

    private class Mark(val stamp: Long, val frame: Frame?)

    private val lock = Mutex()
    private val marks = java.util.concurrent.ConcurrentHashMap<String, Mark>()
    private val scenesById = HashMap<String, Scene>()
    /** Senders already looked for, so one that can't be seen isn't searched for on every notification. */
    private val asked = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    private val _scenes = MutableStateFlow(listOf(IconGlyphs.theirs))
    /** The placeholder for "their app", then one glyph per app, by name. */
    val scenes: StateFlow<List<Scene>> = _scenes.asStateFlow()

    fun start() {
        val changes = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(context, object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { refresh() }
        }, changes, ContextCompat.RECEIVER_NOT_EXPORTED)
        refresh()
    }

    /** Looks for new, updated and removed apps. */
    fun refresh() = work {
        val launchable = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).map { it.activityInfo.packageName }
        // Apps without a launcher icon join when they first send something; keep those already known.
        look((launchable + marks.keys).toSet())
    }

    /** [packageName] sent something: make sure its icon is there. */
    fun need(packageName: String) {
        if (packageName in marks.keys || !asked.add(packageName)) return
        work { look(marks.keys + packageName) }
    }

    private fun work(block: () -> Unit) {
        scope.launch(Dispatchers.IO) {
            lock.withLock {
                safely("app icons") {
                    if (marks.isEmpty()) load()
                    block()
                }
            }
        }
    }

    private fun look(packages: Set<String>) {
        var changed = false
        val scenes = ArrayList<Scene>()
        for (name in packages) {
            if (name == context.packageName) continue
            val info = try { pm.getPackageInfo(name, 0) } catch (e: PackageManager.NameNotFoundException) { null }
            val app = info?.applicationInfo
            if (app == null) {
                changed = marks.remove(name) != null || changed
                scenesById.remove(name)
                continue
            }
            var mark = marks[name]
            if (mark == null || mark.stamp != info.lastUpdateTime) {
                mark = Mark(info.lastUpdateTime, runCatching { raster(app) }.onFailure { android.util.Log.w("Glypher", "No glyph for $name's icon", it) }.getOrNull())
                marks[name] = mark
                scenesById.remove(name)
                changed = true
            }
            val frame = mark.frame ?: continue
            val label = app.loadLabel(pm).toString()
            val scene = scenesById[name]?.takeIf { it.name == label } ?: IconGlyphs.app(name, label, frame).also { scenesById[name] = it }
            scenes += scene
        }
        _scenes.value = listOf(IconGlyphs.theirs) + scenes.sortedBy { it.name.lowercase() }
        if (changed) save()
    }

    private fun raster(app: ApplicationInfo): Frame? {
        val icon = app.loadUnbadgedIcon(pm)
        if (icon !is AdaptiveIconDrawable) return IconRaster.frame(IconRaster.fromFlat(draw(icon, overscan = 0)))
        // The themed icon is the app's own one-colour mark: exactly what the matrix wants.
        icon.monochrome?.let { mono -> IconRaster.frame(IconRaster.fromAlpha(draw(mono, ADAPTIVE_OVERSCAN)))?.let { return it } }
        val front = icon.foreground?.let { draw(it, ADAPTIVE_OVERSCAN) } ?: return IconRaster.frame(IconRaster.fromFlat(draw(icon, overscan = 0)))
        val back = icon.background?.let { draw(it, ADAPTIVE_OVERSCAN) } ?: IntArray(front.size)
        return IconRaster.frame(IconRaster.fromLayers(front, back))
    }

    /**
     * [drawable] as ARGB pixels. An adaptive icon's layers are half as big again as what a launcher
     * shows, so [overscan] hangs that much over each edge.
     */
    private fun draw(drawable: Drawable, overscan: Int): IntArray {
        val bitmap = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
        drawable.setBounds(-overscan, -overscan, SIDE + overscan, SIDE + overscan)
        drawable.draw(Canvas(bitmap))
        return IntArray(SIDE * SIDE).also { bitmap.getPixels(it, 0, SIDE, 0, 0, SIDE, SIDE); bitmap.recycle() }
    }

    private fun load() {
        val lines = runCatching { cache.readLines() }.getOrNull()?.takeIf { it.firstOrNull() == VERSION } ?: return
        lines.drop(1).forEach { line ->
            val parts = line.split('\t')
            if (parts.size == 3) marks[parts[0]] = Mark(parts[1].toLongOrNull() ?: return@forEach, parts[2].takeIf { it.isNotEmpty() }?.let(Frame::fromBase64OrBlank))
        }
    }

    private fun save() {
        val temp = File(cache.path + ".new")
        temp.writeText((listOf(VERSION) + marks.map { (name, m) -> "$name\t${m.stamp}\t${m.frame?.toBase64().orEmpty()}" }).joinToString("\n"))
        temp.renameTo(cache)
    }

    private companion object {
        /** Raised whenever rastering changes, so every icon is done again. */
        const val VERSION = "icons 1"
        const val SIDE = 192
        const val ADAPTIVE_OVERSCAN = SIDE / 4
    }
}
