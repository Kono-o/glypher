package dev.glypher.engine.service

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dev.glypher.engine.GlypherRuntime
import dev.glypher.engine.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** The switch from Home, in Quick Settings. */
class GlypherTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watching: Job? = null

    override fun onStartListening() {
        val settings = GlypherRuntime.get(this).settings
        watching?.cancel()
        watching = scope.launch { settings.settings.collect { show(it.enabled) } }
    }

    override fun onStopListening() {
        watching?.cancel()
    }

    override fun onClick() {
        val runtime = GlypherRuntime.get(this)
        // The runtime's scope, so the change is saved even if the shade closes at once.
        runtime.scope.launch { runtime.settings.update { it.copy(enabled = !it.enabled) } }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun show(on: Boolean) {
        val tile = qsTile ?: return
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.subtitle = getString(if (on) R.string.tile_on else R.string.tile_off)
        tile.updateTile()
    }
}
