package dev.glypher.app.ui.hub

import android.widget.Toast
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.glypher.app.ui.Card
import dev.glypher.app.ui.Navigator
import dev.glypher.app.ui.Page
import dev.glypher.app.ui.Pill
import dev.glypher.app.ui.SectionHeader
import dev.glypher.app.ui.theme.DotStyle
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.engine.GlypherRuntime

/** Re-read whenever the user comes back from Nothing's settings. */
@Composable
internal fun rememberLights(): Map<NothingLight, NothingLight.State> {
    val context = LocalContext.current
    var states by remember { mutableStateOf(NothingLight.entries.associateWith { it.state(context) }) }
    LifecycleResumeEffect(Unit) {
        states = NothingLight.entries.associateWith { it.state(context) }
        onPauseOrDispose {}
    }
    return states
}

/** Which of Nothing's own lights play over Glypher, and how to switch each off. */
@Composable
fun LightsScreen(runtime: GlypherRuntime, nav: Navigator) {
    val context = LocalContext.current
    val states = rememberLights()
    // Seen once is enough: the badge goes and doesn't come back, whatever they decide.
    LaunchedEffect(Unit) { runtime.settings.update { it.copy(lightsSeen = true) } }

    Page("Nothing's lights", nav::back) {
        item("about") {
            Muted("Your phone plays some light shows of its own, and they go over every app, also over Glypher. Only you can switch them off. Leave any you like: this is a choice, not a problem.")
        }
        for (light in NothingLight.entries.sortedBy { listOf(NothingLight.State.ON, NothingLight.State.UNKNOWN, NothingLight.State.OFF).indexOf(states[it]) }) item(light.name) {
            val state = states.getValue(light)
            Card(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(light.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, color = GlypherColors.White)
                    Text(
                        when (state) { NothingLight.State.ON -> "ON"; NothingLight.State.OFF -> "OFF"; NothingLight.State.UNKNOWN -> "CHECK" },
                        style = DotStyle, color = if (state == NothingLight.State.ON) GlypherColors.Red else GlypherColors.Muted,
                    )
                }
                Text("Covers: ${light.covers.replaceFirstChar { it.lowercase() }}", style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted)
                if (state != NothingLight.State.OFF) {
                    Text(light.steps, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.White)
                    Spacer(Modifier.height(14.dp))
                    Pill("Open", primary = state == NothingLight.State.ON) {
                        if (!light.open(context)) Toast.makeText(context, "Open the Glyph app or Settings › Sound yourself", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
        item("used") {
            SectionHeader("Only when you use them")
            Muted("The Glyph torch, the camera's countdown, the Glyph Timer and the recorder's light also go over Glypher, for as long as you use them. Glypher comes back by itself afterwards.")
        }
        item("fine") {
            SectionHeader("No need to switch off")
            Muted("The volume indicator, NFC lights and Essential notifications rank below Glypher, so your glyph stays on top.")
        }
    }
}

@Composable
internal fun Muted(text: String) =
    Text(text, Modifier.padding(horizontal = 24.dp).padding(bottom = 14.dp), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted)
