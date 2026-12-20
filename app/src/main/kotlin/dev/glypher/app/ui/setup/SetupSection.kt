package dev.glypher.app.ui.setup

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glypher.app.ui.Group
import dev.glypher.app.ui.NavRow
import dev.glypher.app.ui.Permissions
import dev.glypher.app.ui.Pill
import dev.glypher.app.ui.SectionHeader
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.engine.GlypherRuntime
import dev.glypher.glyph.MatrixDrivers

/** "Setup" group on the home page: the toy, notification access, calls and nearby devices. */
@Composable
fun SetupSection(runtime: GlypherRuntime) {
    val context = LocalContext.current
    val toyBound by runtime.toyBound.collectAsStateWithLifecycle()
    var perms by remember { mutableStateOf(Permissions.read(context)) }
    LifecycleResumeEffect(Unit) {
        perms = Permissions.read(context)
        onPauseOrDispose {}
    }
    var phoneBlocked by rememberSaveable { mutableStateOf(false) }
    var listenerTried by rememberSaveable { mutableStateOf(false) }
    val phonePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        perms = Permissions.read(context)
        if (granted) runtime.restartSources()
        else phoneBlocked = Permissions.isPermanentlyDenied(context, Manifest.permission.READ_PHONE_STATE)
    }

    var nearbyBlocked by rememberSaveable { mutableStateOf(false) }
    val nearbyPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        perms = Permissions.read(context)
        if (result.values.all { it }) runtime.restartSources()
        else nearbyBlocked = Permissions.NEARBY.any { Permissions.isPermanentlyDenied(context, it) }
    }

    val openToys = {
        if (!MatrixDrivers.openToysManager(context)) {
            Toast.makeText(context, "Open the Glyph app › Always-on Glyph Toy and pick Glypher.", Toast.LENGTH_LONG).show()
        }
    }

    SectionHeader("Setup")
    val rows = buildList<@Composable (Shape) -> Unit> {
        add { shape ->
            NavRow(
                shape,
                title = "Always-on Glyph Toy",
                subtitle = if (toyBound) "Glypher is selected" else "Select Glypher to light up the matrix",
                trailing = if (toyBound) "Active" else null,
                onClick = openToys,
            )
        }
        add { shape ->
            NavRow(
                shape,
                title = "Notification access",
                subtitle = "Notifications, music, caller names and progress",
                trailing = if (perms.notificationAccess) "On" else null,
            ) {
                listenerTried = true
                Permissions.openNotificationAccess(context)
            }
        }
        add { shape ->
            NavRow(
                shape,
                title = "Calls",
                subtitle = "Ringing and on-a-call scenes",
                trailing = if (perms.phoneState) "On" else null,
            ) {
                if (phoneBlocked) Permissions.openAppDetails(context) else phonePermission.launch(Manifest.permission.READ_PHONE_STATE)
            }
        }
        add { shape ->
            NavRow(
                shape,
                title = "Nearby devices",
                subtitle = "Bluetooth scanning, pairing and connections",
                trailing = if (perms.nearbyDevices) "On" else null,
            ) {
                if (nearbyBlocked) Permissions.openAppDetails(context) else nearbyPermission.launch(Permissions.NEARBY)
            }
        }
        add { shape ->
            NavRow(
                shape,
                title = "Usage access",
                subtitle = "Optional. Tells a QR scanner from the camera",
                trailing = if (perms.usageAccess) "On" else null,
            ) { Permissions.openUsageAccess(context) }
        }
    }
    Group(rows)

    if (!perms.notificationAccess && listenerTried) {
        Hint(
            "Switch greyed out or “Restricted setting”? Android blocks this for apps installed outside a store. " +
                "Open App info, tap ⋮ in the corner, choose “Allow restricted settings”, then try again.",
            action = "App info",
        ) { Permissions.openAppDetails(context) }
    }
    if (!perms.nearbyDevices && nearbyBlocked) {
        Hint("Android won't ask again. Allow “Nearby devices” under App info › Permissions.", action = "App info") {
            Permissions.openAppDetails(context)
        }
    }
    if (!perms.phoneState && phoneBlocked) {
        Hint("Android won't ask again. Allow “Phone” under App info › Permissions.", action = "App info") {
            Permissions.openAppDetails(context)
        }
    }
}

@Composable
private fun Hint(text: String, action: String, onClick: () -> Unit) {
    Column(Modifier.padding(horizontal = 24.dp, vertical = 12.dp)) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted)
        Pill(action, Modifier.padding(top = 10.dp), onClick = onClick)
    }
}
