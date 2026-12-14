package dev.glypher.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glypher.app.ui.Card
import dev.glypher.app.ui.SectionLabel
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.data.GlypherSettings
import dev.glypher.engine.GlypherRuntime
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(runtime: GlypherRuntime, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val s by runtime.settings.settings.collectAsStateWithLifecycle(GlypherSettings())
    val link by runtime.driver.state.collectAsStateWithLifecycle()
    val director by runtime.director.state.collectAsStateWithLifecycle()
    fun update(f: (GlypherSettings) -> GlypherSettings) = scope.launch { runtime.settings.update(f) }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Text("SETTINGS", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 24.dp))

        SectionLabel("Output")
        Card {
            Text("Brightness ${(s.brightness * 100).toInt()}%", style = MaterialTheme.typography.titleMedium)
            Slider(value = s.brightness, onValueChange = { v -> update { it.copy(brightness = v) } }, valueRange = 0.05f..1f)
            Text("Max frame rate ${s.maxFps} fps", style = MaterialTheme.typography.titleMedium)
            Slider(value = s.maxFps.toFloat(), onValueChange = { v -> update { it.copy(maxFps = v.toInt()) } }, valueRange = 1f..60f)
            Text("Re-assert every ${s.reassertMs / 1000.0}s", style = MaterialTheme.typography.titleMedium)
            Text("Re-sends the picture after Nothing's own glyphs (notifications, calls) may have covered it.", style = MaterialTheme.typography.bodySmall, color = GlypherColors.Muted)
            Slider(value = s.reassertMs.toFloat(), onValueChange = { v -> update { it.copy(reassertMs = (v / 500).toInt() * 500) } }, valueRange = 0f..10_000f)
        }

        SectionLabel("Diagnostics")
        Card {
            Line("Link", "${link.status} ${link.detail}")
            Line("Frames sent", link.framesSent.toString())
            Line("Last error", link.lastError ?: "none")
            Line("Engine", if (director.running) "running" else "stopped")
            Line("Output", if (director.outputAllowed) "to the matrix" else "app preview only (Glypher is not the active toy)")
            Line("Next wake", director.nextWakeInMs?.let { "${it} ms" } ?: "on next change")
        }

        SectionLabel("About")
        Card {
            Text("Glypher 0.1 (M0 foundations) · Nothing Phone (4a) Pro only", style = MaterialTheme.typography.titleMedium)
            Text(
                "Uses Nothing's Glyph Matrix SDK under Nothing's SDK licence (not redistributed with the source). " +
                    "Nothing's own glyphs (notifications, calls, camera countdown, flashlight) have higher priority than apps " +
                    "and cannot be overridden; switch them off in Settings › Glyph Interface if you want Glypher to handle those moments. " +
                    "“Nothing” and “Glyph” are trademarks of Nothing Technology Limited. Glypher is not affiliated with Nothing.",
                style = MaterialTheme.typography.bodySmall,
                color = GlypherColors.Muted,
            )
        }
        Row(Modifier.padding(vertical = 24.dp)) {}
    }
}

@Composable
private fun Line(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelMedium, color = GlypherColors.Muted, modifier = Modifier.weight(0.4f))
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(0.6f))
    }
}
