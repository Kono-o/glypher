package dev.glypher.core.render

import dev.glypher.core.matrix.Frame

/** Ready-made pixel icons the Studio can stamp into a drawing. */
object StampIcons {
    val all: List<Pair<String, Frame>> by lazy {
        listOf(
            "Check" to Art.CHECK,
            "Cross" to Art.CROSS,
            "Bluetooth" to Art.BLUETOOTH,
            "Wi-Fi" to Art.WIFI,
            "Bell" to Art.BELL,
            "Mic" to Art.MIC,
            "Plug" to Art.PLUG,
            "Phone" to Art.HANDSET.let { with(Art) { it.shifted(3, 0) } },
            "Lock" to Art.LOCK,
            "Battery" to Art.battery(5),
            "Moon" to Art.MOON,
            "Plane" to Art.PLANE,
            "Arrow" to Art.ARROW,
            "Headphones" to Art.HEADPHONES,
            "Download" to Art.DOWNLOAD,
            "!" to Art.EXCLAIM,
        )
    }
}
