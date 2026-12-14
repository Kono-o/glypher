package dev.glypher.glyph

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build

object MatrixDrivers {
    /**
     * Picks the real driver on a Phone (4a) Pro and the preview driver everywhere else.
     * The SDK class lookup is guarded so builds/devices without the SDK never crash here.
     */
    fun create(context: Context, forcePreview: Boolean = false): MatrixDriver {
        if (forcePreview) return FakeMatrixDriver("Preview mode is on")
        val sdkPresent = runCatching { Class.forName("com.nothing.ketchum.GlyphMatrixManager") }.isSuccess
        if (!sdkPresent) return FakeMatrixDriver("Glyph SDK not bundled in this build")
        val is4aPro = runCatching { com.nothing.ketchum.Common.is25111p() }.getOrDefault(false)
        return if (is4aPro) NothingMatrixDriver(context) else FakeMatrixDriver("Preview only: ${Build.MANUFACTURER} ${Build.MODEL} is not a Phone (4a) Pro")
    }

    /**
     * Opens the screen where the user makes Glypher the Always-on Glyph Toy. Returns false if
     * nothing could be opened, so the UI can tell the user where to go by hand.
     *
     * Order matters. On the 4a Pro (Nothing OS 4, Android 17) the documented ToysManagerActivity
     * starts without error and then finishes at once, so the AOD picker it hosts is tried first.
     * The Glyph app's home screen is the last resort; it has an "Always-on Glyph Toy" card.
     */
    fun openToysManager(context: Context): Boolean {
        val candidates = listOf(
            Intent().setComponent(ComponentName("com.nothing.thirdparty", "com.nothing.thirdparty.matrix.toys.manager.AodToySelectActivity")),
            Intent().setComponent(ComponentName("com.nothing.thirdparty", "com.nothing.thirdparty.matrix.toys.manager.ToysManagerActivity")),
            Intent("com.nothing.glyph.TOYS_MANAGER"),
            Intent().setComponent(ComponentName("com.nothing.glyph", "com.nothing.glyph.MainActivity")),
        )
        return candidates.any { intent ->
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            } catch (e: Exception) {
                false
            }
        }
    }
}
