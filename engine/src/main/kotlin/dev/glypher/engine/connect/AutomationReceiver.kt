package dev.glypher.engine.connect

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.glypher.core.model.AppIds
import dev.glypher.engine.GlypherRuntime
import dev.glypher.engine.safely
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Plain broadcasts for Tasker, MacroDroid, adb and friends. Android doesn't say who sends a broadcast,
 * so this only reaches projects the user made in Glypher, and only while they have switched it on.
 *
 *   adb shell am broadcast -a dev.glypher.action.START -n dev.glypher/dev.glypher.engine.connect.AutomationReceiver \
 *     --es app fitapp --es event resting --es reps 12
 */
class AutomationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val runtime = GlypherRuntime.get(context)
        val pending = goAsync()
        runtime.scope.launch {
            try { safely("automation") { handle(runtime, intent) } } finally { pending.finish() }
        }
    }

    private suspend fun handle(runtime: GlypherRuntime, intent: Intent) {
        if (!runtime.settings.settings.first().automation) return log("ignored: switched off in Settings › Connected apps")
        val owner = intent.getStringExtra("app").orEmpty()
        if (owner.isEmpty() || !AppIds.isProject(owner)) return log("\"app\" must be the id of one of your projects")
        val event = intent.getStringExtra("event")
        @Suppress("DEPRECATION") // Tools send numbers as well as text.
        val values = intent.extras?.let { b -> (b.keySet() - setOf("app", "event")).take(64).associateWith { b.get(it)?.toString().orEmpty() } }.orEmpty()
        val desk = runtime.apps.desk
        val reply = when (intent.action) {
            "dev.glypher.action.MOMENT" -> desk.moment(owner, event.orEmpty(), values)
            "dev.glypher.action.START" -> desk.start(owner, event.orEmpty(), values)
            "dev.glypher.action.UPDATE" -> desk.update(owner, values)
            "dev.glypher.action.STOP" -> desk.stop(owner, event)
            else -> return
        }
        log("${intent.action?.substringAfterLast('.')} $owner/$event: ${reply.code}")
    }

    private fun log(what: String) { Log.i("GlypherConnect", "Automation $what") }
}
