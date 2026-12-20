package dev.glypher.app.ui.flow

import dev.glypher.core.model.DisplayMode
import dev.glypher.core.model.Profile
import dev.glypher.core.model.Rule
import dev.glypher.core.model.Transition

/** One picture in a story: an event and where it sits (columns go right, rows go down). */
internal data class Stop(val key: String, val col: Int, val row: Int)

/** A handful of events that usually lead into each other, drawn as one small diagram. */
internal data class Story(val title: String, val stops: List<Stop>, val links: List<Pair<String, String>>) {
    val rows: Int get() = stops.maxOf { it.row } + 1
}

internal object Stories {
    const val COLUMNS = 3
    private const val CLOCK = Profile.IDLE_KEY

    private fun id(short: String) = if (short == CLOCK) CLOCK else "builtin.rule.$short"
    private fun story(title: String, vararg stops: Triple<String, Int, Int>, links: String) = Story(
        title, stops.map { (k, c, r) -> Stop(id(k), c, r) },
        links.split(' ').map { l -> l.split('>').let { (a, b) -> id(a) to id(b) } },
    )

    val ALL: List<Story> = listOf(
        story("A phone call", Triple("call", 0, 0), Triple("call.active", 1, 0), Triple("call.ended", 2, 0), Triple("missed", 0, 1), Triple(CLOCK, 2, 1),
            links = "call>call.active call.active>call.ended call>missed missed>$CLOCK call.ended>$CLOCK"),
        story("Charging up", Triple("battery.low", 0, 0), Triple("charger.in", 1, 0), Triple("charging", 2, 0), Triple("battery.full", 2, 1), Triple("charger.out", 1, 1), Triple(CLOCK, 0, 1),
            links = "battery.low>charger.in charger.in>charging charging>battery.full battery.full>charger.out charger.out>$CLOCK"),
        story("Listening", Triple("headphones.in", 0, 0), Triple("music", 1, 0), Triple("headphones.out", 2, 0), Triple(CLOCK, 2, 1), links = "headphones.in>music music>headphones.out headphones.out>$CLOCK"),
        story("Bluetooth", Triple("bt.scanning", 0, 0), Triple("bt.pairing", 1, 0), Triple("bt.paired", 2, 0), Triple("bt.failed", 1, 1), Triple("bt.connected", 2, 1), Triple("bt.disconnected", 2, 2), Triple(CLOCK, 1, 2),
            links = "bt.scanning>bt.pairing bt.pairing>bt.paired bt.pairing>bt.failed bt.paired>bt.connected bt.connected>bt.disconnected bt.disconnected>$CLOCK"),
        story("Wi-Fi", Triple("wifi.connecting", 0, 0), Triple("wifi.connected", 1, 0), Triple("wifi.disconnected", 2, 0), Triple("wifi.failed", 0, 1), Triple(CLOCK, 2, 1),
            links = "wifi.connecting>wifi.connected wifi.connecting>wifi.failed wifi.connected>wifi.disconnected wifi.disconnected>$CLOCK"),
        story("Waiting for something", Triple("timer", 0, 0), Triple("alarm", 1, 0), Triple("alarm.stopped", 2, 0), Triple(CLOCK, 2, 1), Triple("progress", 0, 1), Triple("download.done", 1, 1), links = "timer>alarm alarm>alarm.stopped alarm.stopped>$CLOCK progress>download.done"),
        story("Quiet time", Triple("dnd", 0, 0), Triple(CLOCK, 1, 0), Triple("dnd.off", 2, 0), Triple("silent", 0, 1), Triple("vibrate", 1, 1), Triple("silent.off", 2, 1), links = "dnd>$CLOCK $CLOCK>dnd.off"),
        story("Flying", Triple("airplane", 0, 0), Triple(CLOCK, 1, 0), Triple("airplane.off", 2, 0), links = "airplane>$CLOCK $CLOCK>airplane.off"),
        story("Taking pictures", Triple("qr", 0, 0), Triple("camera", 1, 0), Triple("photo", 2, 0), Triple("image", 0, 1), Triple(CLOCK, 1, 1), links = "qr>camera camera>photo camera>$CLOCK image>$CLOCK"),
        story("Filming", Triple("video.started", 0, 0), Triple("video", 1, 0), Triple("video.saved", 2, 0), Triple(CLOCK, 2, 1), links = "video.started>video video>video.saved video.saved>$CLOCK"),
        story("Recording", Triple("screenrec", 0, 0), Triple("screenrec.ended", 1, 0), Triple("mic", 0, 1), Triple(CLOCK, 1, 1), links = "screenrec>screenrec.ended screenrec.ended>$CLOCK mic>$CLOCK"),
        story("Flashlight", Triple("torch.on", 0, 0), Triple(CLOCK, 1, 0), Triple("torch.off", 2, 0), links = "torch.on>$CLOCK $CLOCK>torch.off"),
        story("Light and dark", Triple("dark.on", 0, 0), Triple(CLOCK, 1, 0), Triple("dark.off", 2, 0), links = "dark.on>$CLOCK $CLOCK>dark.off"),
        story("Saving battery", Triple("saver.on", 0, 0), Triple(CLOCK, 1, 0), Triple("saver.off", 2, 0), links = "saver.on>$CLOCK $CLOCK>saver.off"),
        story("Locking up", Triple("locked", 0, 0), Triple(CLOCK, 1, 0), Triple("unlocked", 2, 0), links = "locked>$CLOCK $CLOCK>unlocked"),
        story("On the road", Triple("nav", 0, 0), Triple(CLOCK, 1, 0), links = "nav>$CLOCK"),
    )

    /** Events no story mentions, including the user's own rules. */
    fun rest(profile: Profile): List<Rule> {
        val told = ALL.flatMap { it.stops }.mapTo(HashSet()) { it.key }
        return profile.rules.filter { it.id !in told }
    }

    /** Hand-overs the user set up between events that aren't next to each other in any story. */
    fun extraLinks(profile: Profile): List<Pair<String, String>> {
        val told = ALL.flatMapTo(HashSet()) { it.links }
        return profile.routes.flatMap { (to, from) -> from.keys.map { it to to } }.filter { it !in told }
    }

    /** The effect that really plays from one event to another, the same way the presenter decides. */
    fun effect(profile: Profile, from: String, to: String, default: Transition): Transition {
        fun rule(key: String) = profile.rules.firstOrNull { it.id == key }?.action
        fun Transition?.set() = this?.takeIf { it != Transition.AUTO }
        return profile.route(from, to).set() ?: rule(from)?.exitTransition.set() ?: rule(to)?.transition.set() ?: default
    }

    fun handsOver(profile: Profile, key: String) = key == Profile.IDLE_KEY || profile.rules.firstOrNull { it.id == key }?.action?.mode == DisplayMode.TAKEOVER
}
