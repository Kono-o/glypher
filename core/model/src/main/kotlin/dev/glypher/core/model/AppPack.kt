package dev.glypher.core.model

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.abs

/**
 * A `.glypher` pack: everything one app brings to Glypher. The events it can report, the values it
 * keeps up to date, and its glyphs. Ids inside a pack are short and local ("rest", "reps"); Glypher
 * puts the owner in front when it takes the pack in, see [AppIds].
 *
 * The format is a promise to other apps: only ever add optional fields, and raise [VERSION] when an
 * older Glypher would get a pack wrong rather than just show less of it.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class AppPack(
    @EncodeDefault val format: String = FORMAT,
    @EncodeDefault val version: Int = VERSION,
    @EncodeDefault val device: String = GlyphFile.DEVICE_4A_PRO,
    val name: String = "",
    val about: String = "",
    val author: String = "",
    /** Where people can read more: a web page, a privacy policy, an address to write to. */
    val website: String = "",
    val privacy: String = "",
    val contact: String = "",
    val events: List<AppEvent> = emptyList(),
    val values: List<AppValue> = emptyList(),
    val glyphs: List<Scene> = emptyList(),
) {
    fun event(id: String): AppEvent? = events.firstOrNull { it.id == id }
    fun value(id: String): AppValue? = values.firstOrNull { it.id == id }

    /** The glyphs as they live in the library: full ids, and `{reps}` pointing at the owner's value. */
    fun scenes(owner: String): List<Scene> = glyphs.map { g -> out(owner, g) }

    private fun out(owner: String, glyph: Scene): Scene = glyph.copy(id = AppIds.scene(owner, glyph.id)).mapTemplates { t ->
        values.fold(t) { acc, v -> acc.replace(token(v.id), "{" + AppIds.value(owner, v) + "$1}") }
    }

    /** The other way round, for a glyph edited in the library. */
    fun local(owner: String, scene: Scene): Scene = scene.copy(id = AppIds.glyphOf(scene.id) ?: scene.id).mapTemplates { t ->
        values.fold(t) { acc, v -> acc.replace("{" + AppIds.value(owner, v), "{" + v.id) }
    }

    /** One ordinary rule for each event, so order, transitions, Flow and the simulator all just work. */
    fun rules(owner: String): List<Rule> = events.map { rule(owner, it) }

    fun rule(owner: String, e: AppEvent): Rule {
        fun full(ref: String) = if (ref.startsWith(BUILT_IN)) ref else AppIds.scene(owner, ref)
        val state = e.kind == AppEvent.Kind.STATE
        return Rule(
            AppIds.rule(owner, e.id), e.name.ifBlank { e.id }, if (state) WhileApp(owner, e.id) else OnApp(owner, e.id),
            RuleAction(
                full(e.glyph), if (e.onTop) DisplayMode.OVERLAY else DisplayMode.TAKEOVER,
                if (state) DurationPolicy.WhileActive else DurationPolicy.Loops(e.loops.coerceIn(1, 20)),
                transition = e.transition, enterSceneId = e.intro?.let(::full), exitSceneId = e.outro?.takeIf { state }?.let(::full),
                exitTransition = e.leave, introHandover = e.introHandover, outroHandover = e.outroHandover,
            ),
        )
    }

    /** What is wrong with the pack, in words for its developer. Empty = fine. */
    fun problems(): List<String> = buildList {
        fun ids(what: String, all: List<String>, max: Int) {
            if (all.size > max) add("$max ${what}s at most, this has ${all.size}")
            all.filterNot(ID::matches).forEach { add("$what id \"$it\" must be lower-case letters, digits and _, starting with a letter, 32 at most") }
            all.groupBy { it }.filter { it.value.size > 1 }.keys.forEach { add("two ${what}s are called \"$it\"") }
        }
        ids("event", events.map { it.id }, MAX_EVENTS)
        ids("value", values.map { it.id }, MAX_VALUES)
        ids("glyph", glyphs.map { it.id }, MAX_GLYPHS)
        val known = glyphs.map { it.id }.toSet()
        for (e in events) {
            for (ref in listOfNotNull(e.glyph, e.intro, e.outro)) if (ref !in known && !ref.startsWith(BUILT_IN)) add("event \"${e.id}\" shows \"$ref\", but there is no such glyph")
            if (e.kind == AppEvent.Kind.STATE) {
                e.endsWith?.let { if (value(it)?.kind != AppValue.Kind.TIMER) add("event \"${e.id}\" ends with \"$it\", which is not a timer value") }
                e.then?.let { if (event(it)?.kind != AppEvent.Kind.MOMENT) add("event \"${e.id}\" is followed by \"$it\", which is not a moment") }
            } else if (e.endsWith != null || e.then != null || e.outro != null) add("event \"${e.id}\" is a moment; only states have endsWith, then and outro")
        }
        for (v in values) {
            if (v.kind == AppValue.Kind.NUMBER && v.max <= v.min) add("value \"${v.id}\": max must be more than min")
            if (v.step <= 0.0) add("value \"${v.id}\": step must be more than 0")
            if (v.choices.size > 32) add("value \"${v.id}\": 32 choices at most")
        }
        for (g in glyphs) {
            if (g.layers.size > MAX_LAYERS) add("glyph \"${g.id}\" has more than $MAX_LAYERS layers")
            if (g.layers.sumOf { (it.source as? FramesSource)?.frames?.size ?: 0 } > MAX_FRAMES) add("glyph \"${g.id}\" has more than $MAX_FRAMES frames")
        }
    }

    companion object {
        const val FORMAT = "glypher-pack"
        const val VERSION = 1
        const val EXTENSION = "glypher"
        const val BUILT_IN = "builtin."
        const val MAX_EVENTS = 32
        const val MAX_VALUES = 32
        const val MAX_GLYPHS = 64
        const val MAX_LAYERS = 24
        const val MAX_FRAMES = 300
        /** Of the JSON text. */
        const val MAX_CHARS = 2_000_000
        val ID = Regex("[a-z][a-z0-9_]{0,31}")

        /** Every brace escaped: Android's regex engine rejects a bare one. */
        private fun token(id: String) = Regex("\\{" + id + "((?:\\.[a-z]+)?(?::[^\\}]*)?)\\}")

        /** Turns a name into an id that isn't in [taken]: "Set done!" → "set_done". */
        fun idFor(name: String, taken: Collection<String>): String {
            val base = name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').dropWhile { !it.isLetter() }.take(28).trimEnd('_').ifEmpty { "item" }
            return generateSequence(1) { it + 1 }.map { if (it == 1) base else "${base}_$it" }.first { it !in taken }
        }

        /** Throws [GlyphFormatException] when [text] isn't a pack this version can read. */
        fun decode(text: String): AppPack {
            if (text.length > MAX_CHARS) throw GlyphFormatException("The pack is too big: ${text.length / 1000} kB of text, ${MAX_CHARS / 1000} at most")
            val pack = try {
                GlyphJson.json.decodeFromString(serializer(), text)
            } catch (e: IllegalArgumentException) {
                throw GlyphFormatException("Not a valid .glypher pack: ${e.message}", e)
            }
            if (pack.format != FORMAT) throw GlyphFormatException("Not a .glypher pack: format is \"${pack.format}\"")
            if (pack.version > VERSION) throw GlyphFormatException("The pack needs a newer Glypher (pack version ${pack.version}, this one reads up to $VERSION)")
            if (pack.device != GlyphFile.DEVICE_4A_PRO) throw GlyphFormatException("The pack is for device \"${pack.device}\"")
            return pack
        }

        fun encode(pack: AppPack): String = GlyphJson.json.encodeToString(serializer(), pack)
    }
}

/** Something an app can report. */
@Serializable
data class AppEvent(
    val id: String,
    val name: String = "",
    val about: String = "",
    val kind: Kind = Kind.MOMENT,
    /** A glyph of the pack, or a built-in one ("builtin.success.thumb"). */
    val glyph: String,
    val intro: String? = null,
    /** States only. */
    val outro: String? = null,
    val transition: Transition = Transition.AUTO,
    val leave: Transition = Transition.AUTO,
    val introHandover: Transition = Transition.AUTO,
    val outroHandover: Transition = Transition.AUTO,
    /** Draw over what is showing instead of taking over. */
    val onTop: Boolean = false,
    /** How many times a moment plays. */
    val loops: Int = 1,
    /** A state nobody stops ends by itself after this long, so a crashed app can't leave it on. */
    val maxMinutes: Int = 240,
    /** A timer value: the state ends when it runs out, without the app having to be awake. */
    val endsWith: String? = null,
    /** A moment to play when [endsWith] ran out. */
    val then: String? = null,
) {
    @Serializable
    enum class Kind {
        /** Happens and is over. */
        @SerialName("moment") MOMENT,
        /** Goes on until it is stopped. */
        @SerialName("state") STATE,
    }
}

/** Something an app keeps up to date, shown by glyphs as `{id}`. */
@Serializable
data class AppValue(
    val id: String,
    val name: String = "",
    val kind: Kind = Kind.TEXT,
    /** Shown while designing. For a timer: its length in seconds. */
    val sample: String = "",
    /** The range a gauge covers, for numbers. */
    val min: Double = 0.0,
    val max: Double = 100.0,
    /** What it is, in a sentence: "Goals scored by the home side". */
    val about: String = "",
    /** What a number counts, shown after it: "reps", "kg", "%". */
    val unit: String = "",
    /** The smallest change of a number: 1 for counts, 0.5 for half steps. */
    val step: Double = 1.0,
    /** For text: the few things it can say, if it is one of a set ("Home", "Away"). */
    val choices: List<String> = emptyList(),
) {
    /** "0 to 10 goals", for people reading about it. */
    fun range(): String? = if (kind != Kind.NUMBER) null else "${num(min)} to ${num(max)}${unit.ifBlank { null }?.let { " $it" } ?: ""}"

    /** A number without a trailing ".0". */
    fun num(v: Double): String = if (v == Math.floor(v) && abs(v) < 1e15) v.toLong().toString() else v.toString()

    @Serializable
    enum class Kind { @SerialName("text") TEXT, @SerialName("number") NUMBER, @SerialName("timer") TIMER }

    /** What the matrix would show in a preview at [now]. Timers go round and round. */
    fun sampleAt(now: Long): String = if (kind != Kind.TIMER) sample else {
        val total = (sample.toLongOrNull() ?: 90).coerceIn(1, 86_400) * 1000
        AppTimer.until(now - now.mod(total), now - now.mod(total) + total)
    }
}

/**
 * Timers are sent once, as the moments they start and end; Glypher does the counting. Glyphs read
 * `{rest}` (1:30), `{rest.percent}` (0..100, gone by), `{rest.left}` (100..0), `{rest.seconds}`, `{rest.minutes}`.
 */
object AppTimer {
    fun until(start: Long, end: Long) = "until:$start:$end"
    fun since(start: Long) = "since:$start"
    fun paused(left: Long, total: Long) = "paused:$left:$total"

    fun isValid(raw: String): Boolean {
        val n = numbers(raw) ?: return false
        return when (raw.substringBefore(':')) { "until" -> n.size == 2 && n[1] > n[0]; "since" -> n.size == 1; "paused" -> n.size == 2 && n[0] in 0..n[1] && n[1] > 0; else -> false }
    }

    /** When it runs out, or null for one that doesn't. */
    fun endOf(raw: String?): Long? = raw?.takeIf { it.startsWith("until:") }?.let(::numbers)?.getOrNull(1)

    fun read(raw: String, part: String?, now: Long): String? {
        val n = numbers(raw) ?: return null
        val up = raw.startsWith("since:")
        val (ms, total) = when {
            up -> (now - n[0]).coerceAtLeast(0) to 0L
            raw.startsWith("paused:") -> n[0] to n[1]
            else -> (n[1] - now).coerceIn(0, (n[1] - n[0]).coerceAtLeast(0)) to n[1] - n[0]
        }
        // Counting down, a second is shown until it is over: 90 s starts at 1:30 and ends on 0:00.
        val s = if (up) ms / 1000 else (ms + 999) / 1000
        return when (part) {
            null -> if (s >= 3600) "%d:%02d".format(java.util.Locale.ROOT, s / 3600, s / 60 % 60) else "%d:%02d".format(java.util.Locale.ROOT, s / 60, s % 60)
            "seconds" -> "$s"
            "minutes" -> "${s / 60}"
            "percent" -> if (total <= 0) "0" else "${100 - s * 100_000 / total}".let { it.toLong().coerceIn(0, 100).toString() }
            "left" -> if (total <= 0) "0" else (s * 100_000 / total).coerceIn(0, 100).toString()
            else -> null
        }
    }

    private fun numbers(raw: String): List<Long>? = raw.split(':').drop(1).map { it.toLongOrNull() ?: return null }.takeIf { it.isNotEmpty() }
}

/**
 * How a pack's things are named inside Glypher. The owner is an app's package name, or for a pack
 * being made on the phone (a project) a short word: package names always have a dot, projects never.
 */
object AppIds {
    private const val SCENE = "app."
    private const val RULE = "app.rule."
    /** Values that change by themselves; `Templates.isLive` looks for this. */
    const val LIVE = "app_live."

    fun scene(owner: String, glyph: String) = "$SCENE$owner.$glyph"
    fun rule(owner: String, event: String) = "$RULE$owner.$event"
    fun value(owner: String, v: AppValue) = (if (v.kind == AppValue.Kind.TIMER) LIVE else SCENE) + owner + "." + v.id
    fun state(owner: String, event: String) = "$owner/$event"

    fun isApp(sceneId: String) = sceneId.startsWith(SCENE)
    fun ownerOf(sceneId: String): String? = sceneId.takeIf(::isApp)?.removePrefix(SCENE)?.substringBeforeLast('.', "")?.takeIf { it.isNotEmpty() }
    fun glyphOf(sceneId: String): String? = sceneId.takeIf(::isApp)?.substringAfterLast('.')
    fun isRule(ruleId: String) = ruleId.startsWith(RULE)
    fun ownerOfRule(ruleId: String): String? = ruleId.takeIf(::isRule)?.removePrefix(RULE)?.substringBeforeLast('.', "")?.takeIf { it.isNotEmpty() }
    fun isProject(owner: String) = '.' !in owner

    /** Shipped with Glypher or by an app: can be remixed, never changed. */
    fun isReadOnly(sceneId: String) = sceneId.startsWith(AppPack.BUILT_IN) || IconIds.isIcon(sceneId) || ownerOf(sceneId)?.let { !isProject(it) } == true
}

/**
 * Puts an app's events among the rules, or takes them out ([new] = null). What the user changed stays;
 * what they never touched follows the app from [old] to [new]. Moments go right under calls and
 * alarms; states go under notifications, so a message still shows over a workout.
 */
fun Profile.withApp(owner: String, old: AppPack?, new: AppPack?): Profile {
    val before = old?.rules(owner).orEmpty().associateBy { it.id }
    val wanted = new?.rules(owner).orEmpty().associateBy { it.id }
    val gone = rules.filter { AppIds.ownerOfRule(it.id) == owner && it.id !in wanted }.map { it.id }.toSet()
    val next = rules.filterNot { it.id in gone }.map { r ->
        val w = wanted[r.id] ?: return@map r
        // The kind of an event is the app's to decide, whatever else was changed.
        if (r == before[r.id] || r.trigger != w.trigger) w else r.copy(name = w.name)
    }.toMutableList()
    val have = next.map { it.id }.toSet()
    val urgent = setOf(ContextKey.CALL_RINGING, ContextKey.CALL_ACTIVE, ContextKey.ALARM_RINGING)
    val fresh = wanted.values.filter { it.id !in have }
    val top = next.indexOfLast { (it.trigger as? WhileContext)?.context in urgent } + 1
    next.addAll(top, fresh.filter { it.trigger is OnApp })
    val below = maxOf(next.indexOfLast { it.trigger == OnEvent(EventKey.NOTIFICATION) }, next.indexOfLast { it.trigger is OnApp }, next.indexOfLast { (it.trigger as? WhileContext)?.context in urgent }) + 1
    next.addAll(below, fresh.filter { it.trigger is WhileApp })
    // The app's own order counts too, for as long as its events still lie together the way it put them.
    for (lasts in listOf(false, true)) {
        val was = before.values.filter { it.trigger is WhileApp == lasts && it.id in wanted }.map { it.id }
        val ids = rules.map { it.id }.filterNot { it in gone }
        if (was.isEmpty() || ids.dropWhile { it != was.first() }.take(was.size) != was) continue
        val anchor = next.take(next.indexOfFirst { it.id == was.first() }).count { AppIds.ownerOfRule(it.id) != owner || it.trigger is WhileApp != lasts }
        val mine = next.filter { AppIds.ownerOfRule(it.id) == owner && it.trigger is WhileApp == lasts }.associateBy { it.id }
        next.removeAll { it.id in mine }
        next.addAll(anchor, wanted.keys.mapNotNull(mine::get))
    }
    return copy(rules = next, routes = (routes - gone).mapValues { it.value - gone }.filterValues { it.isNotEmpty() })
}

/** Runs [f] over everything in the scene that can hold `{values}`. */
fun Scene.mapTemplates(f: (String) -> String): Scene = copy(
    layers = layers.map { l ->
        when (val s = l.source) {
            is TextSource -> l.copy(source = s.copy(template = f(s.template)))
            is WidgetSource -> l.copy(source = s.copy(params = s.params.mapValues { f(it.value) }))
            else -> l
        }
    },
)
