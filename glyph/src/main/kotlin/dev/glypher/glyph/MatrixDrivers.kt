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
     * Opens Nothing's "Manage Glyph Toys" screen (system build 20250829+), where the user can make
     * Glypher the Always-on Glyph Toy. Returns false if the screen is not available.
     */
    fun openToysManager(context: Context): Boolean {
        val intent = Intent().setComponent(
            ComponentName("com.nothing.thirdparty", "com.nothing.thirdparty.matrix.toys.manager.ToysManagerActivity"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(intent) }.isSuccess
    }
}
