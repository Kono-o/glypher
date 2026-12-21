package dev.glypher.engine.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.glypher.engine.GlypherRuntime

/** Runs right after Glypher was updated, so the picture on the matrix doesn't stay frozen. */
class UpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) GlypherRuntime.get(context).resumeAfterUpdate()
    }
}
