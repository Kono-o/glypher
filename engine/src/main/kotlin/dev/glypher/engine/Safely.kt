package dev.glypher.engine

import android.util.Log

/** Runs [block], logging (never throwing) failures. For best-effort system calls such as unregistering receivers. */
internal inline fun safely(what: String, block: () -> Unit) {
    try {
        block()
    } catch (e: Exception) {
        Log.w("Glypher", "$what failed", e)
    }
}
