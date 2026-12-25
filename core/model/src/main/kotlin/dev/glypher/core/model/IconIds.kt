package dev.glypher.core.model

/**
 * Glyphs rastered from installed apps' icons. They are made on the device, never stored in the
 * library and never changed by the user (only remixed).
 */
object IconIds {
    const val PREFIX = "icon."

    /** "Whichever app it is": swapped for that app's own icon when the moment happens. No package is called "app". */
    const val THEIRS = "icon.app"

    fun of(packageName: String) = PREFIX + packageName
    fun isIcon(sceneId: String) = sceneId.startsWith(PREFIX)
    fun packageOf(sceneId: String): String? = sceneId.takeIf { isIcon(it) && it != THEIRS }?.removePrefix(PREFIX)

    /** [id], or [app]'s icon when [id] stands for it and that icon [exists]. */
    fun resolve(id: String, app: String?, exists: (String) -> Boolean): String =
        if (id != THEIRS || app.isNullOrEmpty()) id else of(app).takeIf(exists) ?: id
}
