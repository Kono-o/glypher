package dev.glypher.app.ui.context

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.glypher.app.ui.Group
import dev.glypher.app.ui.NothingSwitch
import dev.glypher.app.ui.Pill
import dev.glypher.app.ui.RowSurface
import dev.glypher.app.ui.RowTexts
import dev.glypher.app.ui.SectionHeader
import dev.glypher.app.ui.ToggleRow
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.model.MediaPlayers
import dev.glypher.engine.GlypherRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Which apps count as music: players such as Spotify and YouTube Music light the glyph up, YouTube,
 * Instagram and other feeds don't. Shows the installed apps on either list, and any the user added.
 */
@Composable
internal fun MusicPlayersPanel(runtime: GlypherRuntime, choices: Map<String, Boolean>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val installed by produceState(emptyList<InstalledApp>()) { value = withContext(Dispatchers.IO) { installedApps(context) } }
    var adding by remember { mutableStateOf<Boolean?>(null) }
    fun choose(change: (Map<String, Boolean>) -> Map<String, Boolean>) = scope.launch { runtime.settings.update { it.copy(mediaApps = change(it.mediaApps)) } }

    val known = (MediaPlayers.ALLOWED + MediaPlayers.BLOCKED + choices.keys).toSet()
    val shown = installed.filter { it.id in known }
    val (allowed, blocked) = shown.partition { MediaPlayers.allows(it.id, choices) }

    Text(
        "Choose which apps count as music. Videos and feeds stay dark by default.",
        Modifier.padding(horizontal = 24.dp, vertical = 6.dp), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted,
    )
    for ((title, apps, on) in listOf(Triple("Lights up", allowed, true), Triple("Stays dark", blocked, false))) {
        SectionHeader(title)
        if (apps.isEmpty()) Text("None installed", Modifier.padding(horizontal = 24.dp, vertical = 4.dp), color = GlypherColors.Faint)
        else Group(apps.map { app ->
            { shape: Shape ->
                RowSurface(shape, onClick = { choose { it + (app.id to !on) } }, minHeight = 68.dp) {
                    Image(app.icon, null, Modifier.size(36.dp))
                    Spacer(Modifier.width(16.dp))
                    RowTexts(app.name, null, Modifier.weight(1f))
                    NothingSwitch(on, { v -> choose { it + (app.id to v) } })
                }
            }
        })
    }
    SectionHeader("Everything else")
    Group(listOf { shape: Shape ->
        ToggleRow(shape, "Other apps", "Apps on neither list", choices[MediaPlayers.OTHERS] ?: true) { v -> choose { it + (MediaPlayers.OTHERS to v) } }
    })
    Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill("+ Allow app", primary = true) { adding = true }
        Pill("+ Block app") { adding = false }
        if (choices.isNotEmpty()) Pill("Reset") { choose { emptyMap() } }
    }
    adding?.let { allow ->
        AppPickerDialog({ adding = null }) { app -> choose { it + (app.id to allow) }; adding = null }
    }
}
