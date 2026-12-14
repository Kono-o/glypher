package dev.glypher.app.ui.home

import android.Manifest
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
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
import dev.glypher.engine.service.EngineService
import dev.glypher.glyph.LinkStatus
import dev.glypher.glyph.MatrixDrivers
import kotlinx.coroutines.launch

private val SIMULATED = listOf(
    ContextKey.CALL_RINGING to "Call",
    ContextKey.CHARGING to "Charging",
    ContextKey.CAMERA_IN_USE to "Camera",
    ContextKey.MEDIA_PLAYING to "Music",
    ContextKey.LIVE_PROGRESS to "Progress",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(runtime: GlypherRuntime, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by runtime.settings.settings.collectAsStateWithLifecycle(GlypherSettings())
    val director by runtime.director.state.collectAsStateWithLifecycle()
    val link by runtime.driver.state.collectAsStateWithLifecycle()
    val overrides by runtime.hub.simulatorOverrides.collectAsStateWithLifecycle()
    val scenes by runtime.library.scenes.collectAsStateWithLifecycle(emptyList())
    val profiles by runtime.library.profiles.collectAsStateWithLifecycle(emptyList())
    val phonePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) { EngineService.stop(context); EngineService.start(context) } // restart so CallSource registers
    }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("GLYPHER", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            Switch(
                checked = settings.enabled,
                onCheckedChange = { on ->
                    scope.launch { runtime.settings.update { it.copy(enabled = on) } }
                    if (on) EngineService.start(context) else EngineService.stop(context)
                },
            )
        }
        Text(linkText(link.status, link.detail), style = MaterialTheme.typography.labelMedium, color = GlypherColors.Muted)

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
        Card {
            SetupRow("Notification access", "Notifications, music, caller name, deliveries", Permissions.notificationAccessGranted(context)) {
                Permissions.openNotificationAccess(context)
            }
            SetupRow("Calls", "Ringing and in-call scenes", null) { phonePermission.launch(Manifest.permission.READ_PHONE_STATE) }
            SetupRow("Engine notification", "Required on Android 13+ to show the running notice", null) {
                notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            SetupRow("Always-on Glyph Toy", "Pick “Glypher” in Nothing's toy manager", null) { MatrixDrivers.openToysManager(context) }
        }
        Spacer(Modifier.padding(bottom = 24.dp))
    }
}

@Composable
private fun SetupRow(title: String, subtitle: String, done: Boolean?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = GlypherColors.Muted)
        }
        Spacer(Modifier.width(12.dp))
        if (done == true) Text("DONE", style = MaterialTheme.typography.labelMedium, color = GlypherColors.Muted)
        else OutlinedButton(onClick = onClick) { Text("Set up") }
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
