package dev.glypher.sample.demos

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.glypher.connect.Glypher
import dev.glypher.connect.Timer
import org.json.JSONObject

/** A button for everything the pack of this pretend app can say. */
class MainActivity : ComponentActivity() {
    private class Event(val id: String, val name: String, val lasts: Boolean)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pack = JSONObject(assets.open("app.glypher").use { it.readBytes().decodeToString() })
        val events = pack.getJSONArray("events").let { a -> List(a.length()) { a.getJSONObject(it) } }.map { Event(it.getString("id"), it.getString("name"), it.optString("kind") == "state") }
        // What a real app would know: here, the samples from the pack.
        val values = pack.getJSONArray("values").let { a -> List(a.length()) { a.getJSONObject(it) } }
        fun now() = values.associate { it.getString("id") to if (it.optString("kind") == "timer") Timer.seconds(it.getLong("sample")) else it.getString("sample") }
        val glypher = Glypher.connect(this)
        setContent {
            var access by remember { mutableStateOf<Glypher.Access?>(null) }
            val on = remember { mutableStateSetOf<String>() }
            DisposableEffect(Unit) {
                val listener = Glypher.AccessListener { access = it }
                glypher.access(listener)
                glypher.addAccessListener(listener)
                onDispose { glypher.removeAccessListener(listener) }
            }
            MaterialTheme(darkColorScheme()) {
                Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(pack.getString("name"), style = MaterialTheme.typography.displaySmall, color = Color.White)
                    Text(pack.getString("about") + ". A pretend app for trying Glypher Connect.", color = Color.LightGray)
                    events.forEach { e ->
                        if (e.lasts) OutlinedButton({
                            if (on.remove(e.id)) glypher.stop(e.id) else { on += e.id; glypher.start(e.id, now()) }
                        }, Modifier.fillMaxWidth()) { Text(if (e.id in on) "Stop: ${e.name}" else "Start: ${e.name}") }
                        else Button({ glypher.moment(e.id, now()) }, Modifier.fillMaxWidth()) { Text(e.name) }
                    }
                    Text("Glypher: ${access?.name?.lowercase()?.replace('_', ' ') ?: "…"}", color = Color.LightGray)
                    if (access == Glypher.Access.ALLOWED) OutlinedButton({ glypher.openSettings(this@MainActivity) }, Modifier.fillMaxWidth()) { Text("Its page in Glypher") }
                    else Button({ glypher.askAccess(this@MainActivity) }, Modifier.fillMaxWidth()) { Text("Ask to use the matrix") }
                }
            }
        }
    }
}
