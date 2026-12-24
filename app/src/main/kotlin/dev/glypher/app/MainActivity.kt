package dev.glypher.app

import android.os.Bundle
import android.graphics.Color
import android.view.KeyEvent
import androidx.activity.SystemBarStyle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.glypher.app.ui.GlypherRoot
import dev.glypher.app.ui.theme.GlypherTheme
import dev.glypher.app.update.Updater
import dev.glypher.core.toys.Way
import dev.glypher.engine.GlypherRuntime

class MainActivity : ComponentActivity() {
    private val runtime by lazy { GlypherRuntime.get(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // No saved state: the app is being opened, not brought back.
        if (savedInstanceState == null) Updater.get(this).opened()
        splashScreen.setOnExitAnimationListener(::landOnTheMatrix)
        enableEdgeToEdge(SystemBarStyle.dark(Color.BLACK), SystemBarStyle.dark(Color.BLACK))
        setContent {
            GlypherTheme { GlypherRoot(runtime) }
        }
    }

    // While the app is on screen the engine runs for the live preview. Frames still reach the
    // matrix only if Glypher is the active Always-on Glyph Toy, or while a toy is being played.
    override fun onStart() {
        super.onStart()
        runtime.recheckToy()
        started++
        runtime.hold(holder)
        runtime.toys.resume()
    }

    override fun onStop() {
        if (--started == 0) runtime.toys.pause()
        runtime.release(holder)
        super.onStop()
    }

    /** With a toy open the volume keys are its buttons, so it can be played face down. */
    override fun onKeyDown(code: Int, event: KeyEvent): Boolean {
        val way = when (code) { KeyEvent.KEYCODE_VOLUME_UP -> Way.RIGHT; KeyEvent.KEYCODE_VOLUME_DOWN -> Way.LEFT; else -> null }
        if (way == null || !runtime.toys.playing.value) return super.onKeyDown(code, event)
        if (event.repeatCount == 0) runtime.toys.key(way)
        return true
    }

    override fun onKeyUp(code: Int, event: KeyEvent): Boolean =
        if (runtime.toys.playing.value && (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN)) true else super.onKeyUp(code, event)

    // After an update Android can start a second copy before stopping the first, so each copy holds
    // the engine in its own name: the old one leaving must not switch it off under the new one.
    private val holder = "ui@${System.identityHashCode(this)}"

    private companion object {
        var started = 0
    }

}
