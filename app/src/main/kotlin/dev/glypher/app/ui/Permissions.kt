package dev.glypher.app.ui

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.glypher.engine.context.Foreground
import dev.glypher.engine.service.GlypherNotificationListener

/** Snapshot of everything the Setup checklist needs. Re-read on every resume. */
data class PermissionState(
    val notificationAccess: Boolean,
    val phoneState: Boolean,
    val nearbyDevices: Boolean,
    val usageAccess: Boolean,
)

object Permissions {
    fun read(context: Context) = PermissionState(
        notificationAccess = notificationAccessGranted(context),
        phoneState = granted(context, Manifest.permission.READ_PHONE_STATE),
        nearbyDevices = NEARBY.all { granted(context, it) },
        usageAccess = Foreground.allowed(context),
    )

    /** Bluetooth scanning and connection events (Android's "Nearby devices"). */
    val NEARBY = arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)

    fun granted(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun notificationAccessGranted(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    /**
     * After a denied request: if Android will no longer show the dialog ("don't ask again" or two
     * denials), the only way forward is the app's settings page.
     */
    fun isPermanentlyDenied(context: Context, permission: String): Boolean {
        val activity = context.findActivity() ?: return false
        return !granted(context, permission) && !ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
    }

    /** Opens the system page for granting notification access to Glypher's listener. */
    fun openNotificationAccess(context: Context) {
        val component = ComponentName(context, GlypherNotificationListener::class.java)
        val direct = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component.flattenToString())
        if (!tryStart(context, direct)) tryStart(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    fun openUsageAccess(context: Context) {
        if (!tryStart(context, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.fromParts("package", context.packageName, null)))) tryStart(context, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
    }

    /**
     * App info page. Needed for permanently denied permissions and for Android's "Restricted
     * setting" block on sideloaded apps (App info › ⋮ › Allow restricted settings).
     */
    fun openAppDetails(context: Context) {
        tryStart(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
    }

    private fun tryStart(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent)
        true
    } catch (e: Exception) {
        false
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
