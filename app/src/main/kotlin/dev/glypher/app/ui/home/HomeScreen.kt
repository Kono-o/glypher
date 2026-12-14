package dev.glypher.app.ui.home

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glypher.app.ui.Card
import dev.glypher.app.ui.MatrixView
import dev.glypher.app.ui.Permissions
import dev.glypher.app.ui.SectionLabel
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.model.ContextKey
import dev.glypher.core.model.EventKey
import dev.glypher.core.rules.ContextEvent
import dev.glypher.data.GlypherSettings
import dev.glypher.engine.GlypherRuntime
import dev.glypher.glyph.LinkStatus
import dev.glypher.glyph.MatrixDrivers
import kotlinx.coroutines.launch

private val SIMULATED = listOf(
    ContextKey.CALL_RINGING to "Ringing",
    ContextKey.CALL_ACTIVE to "On call",
    ContextKey.CHARGING to "Charging",
    ContextKey.CAMERA_IN_USE to "Camera",
    ContextKey.MEDIA_PLAYING to "Music",
    ContextKey.LIVE_PROGRESS to "Progress",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(runtime: GlypherRuntime, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val settings by runtime.settings.settings.collectAsStateWithLifecycle(GlypherSettings())
    val director by runtime.director.state.collectAsStateWithLifecycle()
    val link by runtime.driver.state.collectAsStateWithLifecycle()
    val overrides by runtime.hub.simulatorOverrides.collectAsStateWithLifecycle()
    val scenes by runtime.library.scenes.collectAsStateWithLifecycle(emptyList())
    val profiles by runtime.library.profiles.collectAsStateWithLifecycle(emptyList())
    val toyBound by runtime.toyBound.collectAsStateWithLifecycle()

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("GLYPHER", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            Switch(
                checked = settings.enabled,
                onCheckedChange = { on -> scope.launch { runtime.settings.update { it.copy(enabled = on) } } },
            )
        }
        Text(linkText(link.status, link.detail), style = MaterialTheme.typography.labelMedium, color = GlypherColors.Muted)
        if (settings.enabled && director.running && !director.outputAllowed) {
            Text(
                "PREVIEW ONLY · GLYPHER IS NOT THE ACTIVE GLYPH TOY",
                style = MaterialTheme.typography.labelMedium,
                color = GlypherColors.Muted,
            )
        }

        MatrixView(director.frame, Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 24.dp), "Live matrix mirror")

        val decision = director.decision
        val sceneName = { id: String -> scenes.firstOrNull { it.id == id }?.name ?: id }
        val profile = profiles.firstOrNull { it.id == settings.activeProfileId } ?: profiles.firstOrNull()
        Card {
            Text("NOW SHOWING", style = MaterialTheme.typography.labelSmall, color = GlypherColors.Muted)
            val base = decision?.base
            Text(
                when {
                    !settings.enabled -> "Off (master switch)"
                    base == null -> "Nothing (no idle scene)"
                    else -> sceneName(base.sceneId)
                },
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 4.dp),
            )
            val why = when {
                base == null -> ""
                base.ruleId == null -> "Idle scene of profile '${profile?.name ?: "?"}'"
                else -> "Rule: " + (profile?.rules?.firstOrNull { it.id == base.ruleId }?.name ?: base.ruleId)
            }
            if (why.isNotEmpty()) Text(why, color = GlypherColors.Muted)
            decision?.overlays?.forEach { Text("+ overlay: ${sceneName(it.sceneId)}", color = GlypherColors.Muted) }
        }

        SectionLabel("Simulator")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SIMULATED.forEach { (key, label) ->
                FilterChip(
                    selected = overrides[key] == true,
                    onClick = { runtime.hub.simulate(key, if (overrides[key] == true) null else true) },
                    label = { Text(label) },
                )
            }
            FilterChip(
                selected = false,
                onClick = { runtime.hub.emitNow { ContextEvent(EventKey.NOTIFICATION, it, sourcePackage = "simulator") } },
                label = { Text("Ping") },
            )
        }
        Text(
            "Toggles override real phone state so you can test rules anywhere, including the emulator.",
            style = MaterialTheme.typography.bodySmall,
            color = GlypherColors.Muted,
        )

        SectionLabel("Setup")
        SetupCard(runtime, toyBound)
        Spacer(Modifier.padding(bottom = 24.dp))
    }
}

@Composable
private fun SetupCard(runtime: GlypherRuntime, toyBound: Boolean) {
    val context = LocalContext.current
    var perms by remember { mutableStateOf(Permissions.read(context)) }
    // Coming back from any Settings page is a resume: re-read everything then.
    LifecycleResumeEffect(Unit) {
        perms = Permissions.read(context)
        onPauseOrDispose {}
    }
    // Once Android stops showing a permission dialog, the button sends the user to App info instead.
    var phoneBlocked by rememberSaveable { mutableStateOf(false) }
    var listenerTried by rememberSaveable { mutableStateOf(false) }

    val phonePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        perms = Permissions.read(context)
        if (granted) {
            runtime.restartSources() // so CallSource registers its listener
        } else {
            phoneBlocked = Permissions.isPermanentlyDenied(context, Manifest.permission.READ_PHONE_STATE)
        }
    }

    Card {
        SetupRow(
            title = "Notification access",
            subtitle = "Notifications, music, caller name, deliveries",
            done = perms.notificationAccess,
            action = "Grant",
        ) {
            listenerTried = true
            Permissions.openNotificationAccess(context)
        }
        if (!perms.notificationAccess && listenerTried) {
            Hint(
                "Switch greyed out or “Restricted setting”? Android blocks this for apps not installed from a store. " +
                    "Open App info, tap ⋮ (top right), choose “Allow restricted settings”, then come back and tap Grant.",
                action = "App info",
            ) { Permissions.openAppDetails(context) }
        }
        SetupRow(
            title = "Calls",
            subtitle = "Ringing and in-call scenes",
            done = perms.phoneState,
            action = if (phoneBlocked) "Settings" else "Grant",
        ) {
            if (phoneBlocked) Permissions.openAppDetails(context) else phonePermission.launch(Manifest.permission.READ_PHONE_STATE)
        }
        if (!perms.phoneState && phoneBlocked) Hint("Android won't ask again. Allow “Phone” under App info › Permissions.")
        // Nothing OS gives apps no way to read which toy is selected, so this row never claims DONE.
        // It shows ACTIVE only while the system actually has the toy bound (screen off / AOD).
        SetupRow(
            title = "Always-on Glyph Toy",
            subtitle = if (toyBound) "Glypher is the always-on toy" else "Pick “Glypher” in Nothing's toy manager",
            done = toyBound,
            doneLabel = "ACTIVE",
            action = "Open",
        ) {
            if (!MatrixDrivers.openToysManager(context)) {
                Toast.makeText(
                    context,
                    "Couldn't open it. Go to Settings › Glyph Interface › Flip to Glyph › Always-on Glyph Toy.",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }
}

@Composable
private fun SetupRow(
    title: String,
    subtitle: String,
    done: Boolean,
    action: String,
    doneLabel: String = "DONE",
    onClick: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = GlypherColors.Muted)
        }
        Spacer(Modifier.width(12.dp))
        if (done) Text(doneLabel, style = MaterialTheme.typography.labelMedium, color = GlypherColors.Muted)
        else OutlinedButton(onClick = onClick) { Text(action) }
    }
}

@Composable
private fun Hint(text: String, action: String? = null, onClick: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        Text(text, style = MaterialTheme.typography.bodySmall, color = GlypherColors.Muted)
        if (action != null) TextButton(onClick = onClick) { Text(action) }
    }
}

private fun linkText(status: LinkStatus, detail: String): String = when (status) {
    LinkStatus.CONNECTED -> "MATRIX CONNECTED"
    LinkStatus.CONNECTING -> "CONNECTING…"
    LinkStatus.UNSUPPORTED -> "PREVIEW ONLY · $detail"
    LinkStatus.DISCONNECTED -> "RECONNECTING… $detail"
    LinkStatus.ERROR -> "ERROR · $detail"
    LinkStatus.IDLE -> "ENGINE STOPPED"
}.uppercase()
