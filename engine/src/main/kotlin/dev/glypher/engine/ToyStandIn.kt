package dev.glypher.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Keeps the matrix going between an update of Glypher and the system binding the toy again.
 *
 * An update kills the process without unbinding the toy, so the last picture stays lit, and Nothing OS
 * only binds the toy again when the phone is next locked and unlocked. We remember whether the toy
 * was bound; if it was when the update came, [begin] lets the director draw as if it still were.
 *
 * Nothing tells us which toy is selected meanwhile, so this ends by itself: [GRACE_MS] after the next
 * unlock (the system had its chance, so another toy is selected), or after [LIMIT_MS].
 */
internal class ToyStandIn(private val context: Context, private val scope: CoroutineScope, private val onExpired: () -> Unit) {
    private val prefs = context.getSharedPreferences("toy", Context.MODE_PRIVATE)
    private var limit: Job? = null
    private var grace: Job? = null

    val active: Boolean @Synchronized get() = limit != null

    fun remember(bound: Boolean) = prefs.edit().putBoolean(BOUND, bound).apply { if (bound) putBoolean(EVER, true) }.apply()

    /** The system has bound the toy at least once: it has been picked as the Glyph Toy. */
    val everBound: Boolean get() = prefs.getBoolean(EVER, false)

    val wasBound: Boolean get() = prefs.getBoolean(BOUND, false)

    private val unlocked = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) = afterUnlock()
    }

    @Synchronized
    fun begin() {
        if (limit != null) return
        context.registerReceiver(unlocked, IntentFilter(Intent.ACTION_USER_PRESENT))
        limit = scope.launch { delay(LIMIT_MS); expire() }
    }

    @Synchronized
    private fun afterUnlock() {
        if (limit != null && grace == null) grace = scope.launch { delay(GRACE_MS); expire() }
    }

    private fun expire() {
        if (!active) return
        remember(false)
        onExpired()
    }

    @Synchronized
    fun end() {
        if (limit == null) return
        context.unregisterReceiver(unlocked)
        limit?.cancel(); grace?.cancel()
        limit = null; grace = null
    }

    private companion object {
        const val BOUND = "bound"
        const val EVER = "ever"
        const val GRACE_MS = 20_000L
        const val LIMIT_MS = 60 * 60_000L
    }
}
