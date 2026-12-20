package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.model.Scene
import dev.glypher.core.model.SceneCategory
import dev.glypher.core.render.Art.fd
import dev.glypher.core.render.Kit.anim
import dev.glypher.core.render.Kit.look

/** Pictures for people and apps: [PortraitArt] turned into glyphs, with the shelf as their tag. */
object PortraitPresets {
    val shelves: List<String> = listOf("Animals", "Faces", "People", "Apps", "Symbols", "Objects", "Shapes")

    internal val scenes: List<Scene> by lazy {
        listOf(PortraitArt.ANIMALS, PortraitArt.FACES, PortraitArt.PEOPLE, PortraitArt.APPS, PortraitArt.SYMBOLS, PortraitArt.OBJECTS, PortraitArt.SHAPES)
            .flatMapIndexed { i, sheet -> read(sheet, shelves[i]) }
    }

    /** The shelf a portrait stands on, or null for any other glyph. */
    fun shelfOf(scene: Scene): String? = if (scene.category == SceneCategory.PORTRAIT) shelves.firstOrNull { it.lowercase() in scene.tags } else null

    private fun read(sheet: String, shelf: String): List<Scene> = sheet.trim().split(Regex("(?m)^= ")).filter { it.isNotBlank() }.map { block ->
        val lines = block.trim().lines()
        val name = lines[0].trim()
        val rows = lines.drop(1).map { it.trim().split(Regex("\\s+")) }
        val drawings = rows[0].indices.map { f -> centred(name, rows.map { it.getOrNull(f) ?: error("$name is missing a piece of frame $f") }) }
        val steps = PortraitMoves.of(name) ?: error("$name doesn't move")
        val frames = steps.map { s -> fd(picture(PortraitMoves.apply(drawings.getOrNull(s.drawing) ?: error("$name has no drawing ${s.drawing}"), s.moves)), s.ms) }
        val id = name.lowercase().replace(Regex("[^a-z0-9]+"), "-")
        look("portrait.${shelf.lowercase()}.$id", name, SceneCategory.PORTRAIT, shelf, anim("Picture", frames), len = settled(steps.sumOf { it.ms }), tags = shelf.lowercase())
    }

    /** Long enough to be seen when it plays once: at least a second and a half, in whole rounds. */
    private fun settled(round: Int): Long = (round * ((1_500 + round - 1) / round)).toLong()

    private fun picture(cells: BooleanArray) = Frame.of(IntArray(MatrixSpec.CELLS) { if (cells[it]) 255 else 0 })

    private fun centred(name: String, rows: List<String>): BooleanArray {
        val wide = rows.maxOf { it.length }
        require(wide <= 13 && rows.size <= 13) { "$name is too big" }
        val left = (13 - wide) / 2
        val top = (13 - rows.size) / 2
        return BooleanArray(MatrixSpec.CELLS) { i -> rows.getOrNull(i / 13 - top)?.getOrNull(i % 13 - left) == '#' }
    }
}
