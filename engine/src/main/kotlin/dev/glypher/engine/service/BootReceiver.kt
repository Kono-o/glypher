package dev.glypher.engine.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.glypher.engine.GlypherRuntime
import dev.glypher.engine.safely
import kotlinx.coroutines.launch

/** Restarts the engine after boot or app update if the master switch is on. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        val runtime = GlypherRuntime.get(context)
        runtime.scope.launch {
            try {
                if (runtime.isEnabled()) safely("start engine after boot") { EngineService.start(context) }
            } finally {
                pending.finish()
            }
        }
    }
}
