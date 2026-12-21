package dev.glypher.sample.workout

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.glypher.connect.Glypher
import dev.glypher.connect.Timer

/**
 * A workout counter that shows itself on the Glyph Matrix. Everything about Glypher is in [Workout];
 * the events, values and glyphs it talks about are in `assets/app.glypher`, made in Glypher itself.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(darkColorScheme()) { Screen(this, remember { Workout(Glypher.connect(this)) }) } }
    }
}

/** The app's side of the conversation: it says what happens, and Glypher decides what shows. */
class Workout(private val glypher: Glypher) {
    fun begin() { glypher.start("training", mapOf("reps" to 0, "set" to 1)) }

    fun rep(reps: Int) { glypher.update("reps", reps) }

    /** Plays "set done", then the ring empties. When it is empty Glypher plays "rest over" by itself. */
    fun setDone(set: Int, restSeconds: Long) {
        glypher.start("resting", mapOf("rest" to Timer.seconds(restSeconds)))
        glypher.moment("set_done", mapOf("set" to set))
    }

    fun nextSet() { glypher.stop("resting").update("reps", 0) }

    fun record(reps: Int) { glypher.moment("record", mapOf("reps" to reps)) }

    fun end() { glypher.stopAll() }
}

@Composable
private fun Screen(activity: Activity, workout: Workout) {
    val glypher = remember { Glypher.connect(activity) }
    var access by remember { mutableStateOf<Glypher.Access?>(null) }
    var set by rememberSaveable { mutableIntStateOf(0) }
    var reps by rememberSaveable { mutableIntStateOf(0) }
    var best by rememberSaveable { mutableIntStateOf(5) }

    DisposableEffect(glypher) {
        val listener = Glypher.AccessListener { access = it }
        glypher.access(listener)
        glypher.addAccessListener(listener)
        onDispose { glypher.removeAccessListener(listener) }
    }

    Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Reps", style = MaterialTheme.typography.displaySmall, color = Color.White)
        Text(if (set == 0) "Ready when you are" else "Set $set, $reps reps", style = MaterialTheme.typography.headlineSmall, color = Color.White)
        if (set == 0) Wide("Start workout") { set = 1; reps = 0; workout.begin() }
        else {
            Wide("One more rep") { reps++; workout.rep(reps); if (reps == best + 1) { best = reps; workout.record(reps) } }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton({ workout.setDone(set, restSeconds = 30) }, Modifier.weight(1f)) { Text("Set done, rest 30 s") }
                OutlinedButton({ set++; reps = 0; workout.nextSet() }, Modifier.weight(1f)) { Text("Next set") }
            }
            OutlinedButton({ set = 0; workout.end() }, Modifier.fillMaxWidth()) { Text("End workout") }
        }
        Spacer(Modifier.weight(1f))

        // One small, honest corner of the settings: say where things stand, and offer the next step.
        Text("Glyph Matrix", style = MaterialTheme.typography.titleMedium, color = Color.White)
        when (access) {
            Glypher.Access.ALLOWED -> {
                Text("Your workout shows on the back of the phone.", color = Color.LightGray)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton({ glypher.editGlyph(activity, "resting") }, Modifier.weight(1f)) { Text("Change rest glyph") }
                    OutlinedButton({ glypher.openSettings(activity) }, Modifier.weight(1f)) { Text("All glyphs") }
                }
            }
            Glypher.Access.ASK, Glypher.Access.DENIED -> Wide("Show my workout on it") { glypher.askAccess(activity) }
            Glypher.Access.NO_PACK -> Text("Glypher can't read this app's pack.", color = Color.LightGray)
            Glypher.Access.NOT_INSTALLED -> Text("Install Glypher to see your workout on the back of a Phone (4a) Pro.", color = Color.LightGray)
            null -> Unit
        }
    }
}

@Composable
private fun Wide(label: String, onClick: () -> Unit) = Button(onClick, Modifier.fillMaxWidth()) { Text(label) }
