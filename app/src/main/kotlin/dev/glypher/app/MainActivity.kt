package dev.glypher.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import dev.glypher.app.ui.GlypherRoot
import dev.glypher.app.ui.theme.GlypherTheme
import dev.glypher.engine.GlypherRuntime
import dev.glypher.engine.service.EngineService
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val runtime = GlypherRuntime.get(this)
        // Starting a foreground service is allowed while our activity is visible.
        lifecycleScope.launch { if (runtime.isEnabled()) EngineService.start(this@MainActivity) }
        setContent {
            GlypherTheme { GlypherRoot(runtime) }
        }
    }
}
