package dev.glypher.core.render

import dev.glypher.core.matrix.Frame

/** Ready-made pixel icons the Studio can stamp into a drawing or add as a layer. */
object StampIcons {
    data class Icon(val shelf: String, val name: String, val frame: Frame)

    val icons: List<Icon> by lazy { Icons.shelves.map { (shelf, name, frame) -> Icon(shelf, name, frame) } }
    val shelves: List<String> by lazy { icons.map { it.shelf }.distinct() }
    val all: List<Pair<String, Frame>> by lazy { icons.map { it.name to it.frame } }
}
