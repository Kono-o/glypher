package dev.glypher.glyph

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper

/**
 * Whether Glypher is the Always-on Glyph Toy, read from the system's own toy list (the provider the
 * Glyph app's toy picker writes to; `is_aod_active` marks the chosen one). Changes are pushed by the
 * provider, so picking or unpicking Glypher shows up at once. Null when the list can't be read (an
 * older Nothing OS); callers then fall back to watching the toy service being bound.
 */
object ToySelection {
    private val URI: Uri = Uri.parse("content://com.nothing.glyphtoyprovider")

    fun isGlypher(context: Context): Boolean? = runCatching {
        context.contentResolver.query(URI, arrayOf("package_name", "is_aod_active"), null, null, null)?.use { c ->
            val pkg = c.getColumnIndex("package_name")
            val active = c.getColumnIndex("is_aod_active")
            if (pkg < 0 || active < 0) return@use null
            var mine = false
            while (c.moveToNext()) if (c.getString(pkg) == context.packageName && c.getInt(active) == 1) mine = true
            mine
        }
    }.getOrNull()

    /** Calls [onChange] whenever the toy list changes. Returns a function that stops watching. */
    fun watch(context: Context, onChange: () -> Unit): () -> Unit {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = onChange()
        }
        val ok = runCatching { context.contentResolver.registerContentObserver(URI, true, observer) }.isSuccess
        return { if (ok) runCatching { context.contentResolver.unregisterContentObserver(observer) } }
    }
}
