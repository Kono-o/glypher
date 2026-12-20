package dev.glypher.app

import android.os.Bundle
import android.graphics.Color
import androidx.activity.SystemBarStyle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.glypher.app.ui.GlypherRoot
import dev.glypher.app.ui.theme.GlypherTheme
import dev.glypher.engine.GlypherRuntime

class MainActivity : ComponentActivity() {
    private val runtime by lazy { GlypherRuntime.get(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.BLACK), SystemBarStyle.dark(Color.BLACK))
        setContent {
            GlypherTheme { GlypherRoot(runtime) }
        }
    }

    // While the app is on screen the engine runs for the live preview. Frames still reach the
    // matrix only if Glypher is the active Always-on Glyph Toy.
    override fun onStart() {
        super.onStart()
        runtime.hold(HOLDER)
    }

    override fun onStop() {
        runtime.release(HOLDER)
        super.onStop()
    }

    private companion object {
        const val HOLDER = "ui"
    }
}
