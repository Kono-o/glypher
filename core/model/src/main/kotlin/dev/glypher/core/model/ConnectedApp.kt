package dev.glypher.core.model

import kotlinx.serialization.Serializable

/** An app that plugs into Glypher, or a project the user is making (its [owner] has no dot). */
@Serializable
data class ConnectedApp(
    val owner: String,
    val pack: AppPack,
    val access: Access = Access.ASK,
    /** The app's last update time when its pack was read, to notice a new one. */
    val stamp: Long = 0,
    /** Glyphs the app made while running; they win over the pack's own. */
    val made: List<Scene> = emptyList(),
) {
    @Serializable enum class Access { ASK, ALLOWED, DENIED }

    val isProject: Boolean get() = AppIds.isProject(owner)
    val isOn: Boolean get() = access == Access.ALLOWED
    /** The pack with [made] in it. */
    val whole: AppPack get() = if (made.isEmpty()) pack else pack.copy(glyphs = pack.glyphs.filterNot { g -> made.any { it.id == g.id } } + made)
}
