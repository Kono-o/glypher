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
            .flatMapIndexed { i, sheet -> (if (shelves[i] == "Apps") brands() else emptyList()) + read(sheet, shelves[i]) }
    }

    /** The package of the app a bundled brand mark is for, so it can give way to the installed icon. */
    fun brandApp(sceneId: String): String? = brandApps[sceneId]

    private val brandApps by lazy { BrandIcons.all.associate { "builtin.portrait.apps.${slug(it.name)}" to it.app } }

    private fun brands(): List<Scene> = BrandIcons.all.map { brand ->
        val mark = IconRaster.frame(SvgShape.fill(brand.path)) ?: error("${brand.name} rasters to nothing")
        IconGlyphs.scene("builtin.portrait.apps.${slug(brand.name)}", brand.name, mark, SceneCategory.PORTRAIT, "Apps", listOf("apps"))
    }

    private fun slug(name: String) = name.lowercase().replace(Regex("[^a-z0-9]+"), "-")

    /** The shelf a portrait stands on, or null for any other glyph. */
    fun shelfOf(scene: Scene): String? = if (scene.category == SceneCategory.PORTRAIT) shelves.firstOrNull { it.lowercase() in scene.tags } else null

    private fun read(sheet: String, shelf: String): List<Scene> = sheet.trim().split(Regex("(?m)^= ")).filter { it.isNotBlank() }.map { block ->
        val lines = block.trim().lines()
        val name = lines[0].trim()
        val rows = lines.drop(1).map { it.trim().split(Regex("\\s+")) }
        val drawings = rows[0].indices.map { f -> centred(name, rows.map { it.getOrNull(f) ?: error("$name is missing a piece of frame $f") }) }
        val steps = PortraitMoves.of(name) ?: error("$name doesn't move")
        val pictures = steps.map { s -> picture(PortraitMoves.apply(drawings.getOrNull(s.drawing) ?: error("$name has no drawing ${s.drawing}"), s.moves)) to s.ms }
        // Each change eases in: a short in-between where the last pose fades under the new one.
        val frames = pictures.flatMapIndexed { i, (f, ms) ->
            val before = pictures[(i - 1 + pictures.size) % pictures.size].first
            if (before == f || ms < 120) listOf(fd(f, ms)) else listOf(fd(blend(before, f), 60), fd(f, ms - 60))
        }
        look("portrait.${shelf.lowercase()}.${slug(name)}", name, SceneCategory.PORTRAIT, shelf, anim("Picture", frames), len = settled(steps.sumOf { it.ms }), tags = shelf.lowercase())
    }

    /** Long enough to be seen when it plays once: at least a second and a half, in whole rounds. */
    private fun settled(round: Int): Long = (round * ((1_500 + round - 1) / round)).toLong()

    /** Edges at full light, the inside of big solid areas a little lower, so shapes have depth. */
    private fun picture(cells: BooleanArray) = Frame.of(
        IntArray(MatrixSpec.CELLS) { i ->
            val x = i % 13
            val y = i / 13
            fun on(dx: Int, dy: Int) = (x + dx) in 0..12 && (y + dy) in 0..12 && cells[(y + dy) * 13 + x + dx]
            when {
                !cells[i] -> 0
                on(-1, 0) && on(1, 0) && on(0, -1) && on(0, 1) && on(-1, -1) && on(1, 1) && on(-1, 1) && on(1, -1) -> 170
                else -> 255
            }
        },
    )

    private fun blend(from: Frame, to: Frame) = Frame.of(IntArray(MatrixSpec.CELLS) { maxOf(to[it] * 3 / 4, from[it] / 3) })

    private fun centred(name: String, rows: List<String>): BooleanArray {
        val wide = rows.maxOf { it.length }
        require(wide <= 13 && rows.size <= 13) { "$name is too big" }
        val left = (13 - wide) / 2
        val top = (13 - rows.size) / 2
        return BooleanArray(MatrixSpec.CELLS) { i -> rows.getOrNull(i / 13 - top)?.getOrNull(i % 13 - left) == '#' }
    }
}
