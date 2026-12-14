package dev.glypher.app.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import dev.glypher.engine.service.GlypherNotificationListener

object Permissions {
    fun notificationAccessGranted(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    /** Opens the system page for granting notification access to Glypher's listener. */
    fun openNotificationAccess(context: Context) {
        val component = ComponentName(context, GlypherNotificationListener::class.java)
        val direct = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component.flattenToString())
        val fallback = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        try {
            context.startActivity(direct)
        } catch (e: Exception) {
            context.startActivity(fallback)
        }
    }
}
