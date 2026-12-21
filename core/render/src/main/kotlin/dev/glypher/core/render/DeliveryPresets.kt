package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.model.FrameData
import dev.glypher.core.model.Scene
import dev.glypher.core.model.SceneCategory
import dev.glypher.core.render.Art.fd
import dev.glypher.core.render.Kit.anim
import dev.glypher.core.render.Kit.look
import dev.glypher.core.render.Kit.roll


/**
 * Something on its way to you: the percent on top and a shaded picture under it. In the drawings `#` is
 * full light and `1`…`9` dimmer.
 */
object DeliveryPresets {
    /** The first row under the number and the gap below it. */
    private const val TOP = 7

    /** [rows] are nine wide, from the third column on. */
    private fun shade(top: Int, vararg rows: String, dx: Int = 0): Frame = Frame.of(
        IntArray(MatrixSpec.CELLS) { i ->
            val c = rows.getOrNull(i / 13 - top)?.getOrNull(i % 13 - 2 - dx) ?: '.'
            if (!MatrixSpec.isLit(i)) 0 else if (c == '#') 255 else if (c.isDigit()) (c - '0') * 25 else 0
        },
    )

    private infix fun Frame.on(other: Frame) = Frame.of(IntArray(MatrixSpec.CELLS) { maxOf(this[it], other[it]) })

    private fun driving(vararg body: String): List<FrameData> =
        listOf(".#2...#2.", ".2#...2#.").map { wheels -> fd(shade(TOP, *body, wheels), 140) }

    private fun scene(id: String, name: String, about: String, frames: List<FrameData>) = look(
        "progress.$id", name, SceneCategory.PROGRESS, about,
        anim(name, frames), roll("Percent", "{progress.percent}", 1, "3x5"), tags = "delivery $id",
    )

    private val burger = listOf(".#######.", "###3#3###", "2.32.23.2", "666666666", ".#######.")

    internal val scenes: List<Scene> = listOf(
        scene("van", "On its way", "A delivery van, wheels turning", driving("######...", "#2222##..", "#2222#2##", "#########")),
        scene("scooter", "Scooter", "Food on the back of a scooter", driving("###...##.", "#2#....#.", "###....##", ".#######.")),
        scene("car", "Your ride", "A car, headlight on", driving("..####...", ".#2#2#...", "#########", "########4")),
        scene(
            "bowl", "Hot food", "A bowl with steam curling off it",
            listOf("..3...3..", "...3...3.", "..2...2..", "...2...2.").map { fd(shade(TOP, it, "#########", "#3333333#", ".#33333#.", "..#####.."), 280) },
        ),
        scene(
            "burger", "Burger", "Stacks up from the bun, layer by layer",
            (1..burger.size).map { n -> fd(shade(TOP + burger.size - n, *burger.takeLast(n).toTypedArray()), if (n < burger.size) 320 else 2_800) },
        ),
        scene(
            "bag", "Groceries", "A bag filling up with shopping",
            listOf(".........", "..6......", "..6..#...", "..6..#.3.").mapIndexed { i, items -> fd(shade(TOP, items, "#########", "#2#222#2#", "#22###22#", ".#######."), if (i < 3) 500 else 2_900) },
        ),
        scene(
            "parcel", "Air drop", "A parcel swinging down on a parachute",
            listOf(0, 1, 0, -1).map { dx -> fd(shade(TOP, "..#####..", ".#3#3#3#.", "..2.2.2..", "...###...", "...###...", dx = dx), 340) },
        ),
        scene(
            "plane", "Flight", "A plane with clouds slipping past",
            (0..5).map { k -> fd(shade(TOP, "#........", "##3#3#3#.", "#########", "...###...", "..##.....") on shade(TOP, " ".repeat(10 - 2 * k) + "22") on shade(TOP + 4, " ".repeat((12 - 2 * k) % 11) + "22"), 220) },
        ),
    )
}
