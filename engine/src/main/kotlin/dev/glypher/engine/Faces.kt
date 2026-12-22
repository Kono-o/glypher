package dev.glypher.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Icon
import androidx.core.graphics.drawable.toBitmap
import java.io.File
import java.security.MessageDigest

/**
 * Profile pictures of the people the user chose in People & apps: from the contact picker, or the
 * picture an app put on a notification from them. Kept small (96 px) in the app's own files, one per
 * chosen name, and only for names the user chose; deleted with nothing else to show for them.
 */
object Faces {
    private const val SIZE = 96

    private fun dir(context: Context) = File(context.filesDir, "faces").apply { mkdirs() }

    private fun file(context: Context, name: String): File {
        val key = MessageDigest.getInstance("SHA-1").digest(key(name).toByteArray()).joinToString("") { "%02x".format(it) }
        return File(dir(context), "$key.png")
    }

    /** Names are compared without case or surrounding spaces. */
    fun key(name: String) = name.trim().lowercase()

    fun load(context: Context, name: String): Bitmap? = file(context, name).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }

    fun has(context: Context, name: String) = file(context, name).exists()

    fun save(context: Context, name: String, picture: Bitmap) {
        val small = Bitmap.createScaledBitmap(picture, SIZE, SIZE, true)
        file(context, name).outputStream().use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    fun forget(context: Context, name: String) { file(context, name).delete() }

    /** Moves a picture to someone's new name. */
    fun rename(context: Context, old: String, new: String) {
        val from = file(context, old)
        if (from.exists() && !file(context, new).exists()) from.renameTo(file(context, new))
    }

    /** Removes pictures of names no rule uses any more. */
    fun keepOnly(context: Context, names: Collection<String>) {
        val wanted = names.map { file(context, it).name }.toSet()
        dir(context).listFiles()?.filter { it.name !in wanted }?.forEach { it.delete() }
    }

    fun bitmap(context: Context, icon: Icon?): Bitmap? = icon?.let { runCatching { it.loadDrawable(context)?.toBitmap(SIZE, SIZE) }.getOrNull() }
}
