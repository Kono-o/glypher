package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.model.FrameData
import dev.glypher.core.model.IconIds
import dev.glypher.core.model.Scene
import dev.glypher.core.model.SceneCategory
import dev.glypher.core.render.Art.fd
import dev.glypher.core.render.Kit.anim

/** Glyphs made from app icons: a rastered mark that holds still and now and then catches the light. */
object IconGlyphs {
    /** For the installed app [packageName]. */
    fun app(packageName: String, label: String, mark: Frame): Scene =
        scene(IconIds.of(packageName), label, mark, SceneCategory.PORTRAIT, "Rastered from the app's own icon", listOf("apps", "icon", packageName))

    /** Stands in for [IconIds.THEIRS] until the app is known: a tile with a badge. */
    val theirs: Scene by lazy {
        val tile = Art.art(
            "", "", "...#####.###", "..#.....#####", "..#.....#####", "..#......###", "..#.......#", "..#.......#", "..#.......#", "..#.......#", "...#######",
        )
        scene(IconIds.THEIRS, "Their app's icon", tile, SceneCategory.NOTIFICATION, "The icon of whichever app wrote or called", listOf("signal", "apps", "icon"))
    }

    fun animation(mark: Frame): List<FrameData> {
        val glints = (3..21 step 3).map { at ->
            fd(Frame.of(IntArray(MatrixSpec.CELLS) { i -> if (kotlin.math.abs(i % 13 + i / 13 - at) <= 1) mark[i] * 2 / 5 else mark[i] }), 60)
        }
        return listOf(fd(mark, 900)) + glints + fd(mark, 780)
    }

    internal fun scene(id: String, name: String, mark: Frame, category: SceneCategory, about: String, tags: List<String>): Scene {
        val frames = animation(mark)
        return Scene(id, name, listOf(anim("Icon", frames)), cycleMs = frames.sumOf { it.durationMs.toLong() }, tags = tags, category = category, description = about)
    }
}
