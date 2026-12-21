package dev.glypher.core.render

import dev.glypher.core.model.AppIds
import dev.glypher.core.model.AppTimer
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * Inputs for rendering one frame besides the scene itself.
 *
 * @param values live variables, e.g. "battery.level" -> "64", "call.name" -> "Sam".
 * @param wallClockMs epoch time, used for clocks and `{time:...}` templates.
 */
data class RenderContext(
    val values: Map<String, String> = emptyMap(),
    val wallClockMs: Long = 0,
    val zone: ZoneId = ZoneId.systemDefault(),
    /** 24-hour clocks; off turns every `H` in a time pattern into its 12-hour `h`. */
    val hour24: Boolean = true,
    /** Values the phone only looks up when a glyph on screen asks for them, such as network speed. */
    val lookup: (String) -> String? = { null },
) {
    val dateTime: ZonedDateTime get() = Instant.ofEpochMilli(wallClockMs).atZone(zone)
}

/**
 * Resolves `{name}` and `{time:pattern}` tokens. Unknown names resolve to an empty string so a
 * missing value never shows raw braces on the matrix. `{{` and `}}` are literal braces.
 */
object Templates {
    // Every brace is escaped: Android's ICU regex engine rejects a bare '}' that the desktop JVM accepts.
    private val TOKEN = Regex("""\{\{|\}\}|\{([a-zA-Z0-9_.]+)(?::([^\}]*))?\}""")

    fun resolve(template: String, ctx: RenderContext): String = TOKEN.replace(template) { m ->
        when (m.value) {
            "{{" -> "{"
            "}}" -> "}"
            else -> {
                val name = m.groupValues[1]
                val arg = m.groups[2]?.value
                when {
                    name == "time" -> formatTime(ctx, arg ?: "HH:mm")
                    name == "until" -> untilTime(ctx, arg.orEmpty())
                    else -> value(name, ctx) ?: arg.orEmpty() // {name:fallback}
                }
            }
        }
    }

    private fun value(name: String, ctx: RenderContext): String? = if (name.startsWith(AppIds.LIVE)) timer(name, ctx) else ctx.values[name] ?: calendar(name, ctx) ?: ctx.lookup(name)

    /** A connected app's timer, or one part of it: `{app_live.owner.rest}`, `{app_live.owner.rest.percent}`. */
    private fun timer(name: String, ctx: RenderContext): String? =
        ctx.values[name]?.let { AppTimer.read(it, null, ctx.wallClockMs) }
            ?: ctx.values[name.substringBeforeLast('.')]?.let { AppTimer.read(it, name.substringAfterLast('.'), ctx.wallClockMs) }

    /** Values that follow from the date and time alone. */
    private fun calendar(name: String, ctx: RenderContext): String? {
        if (!name.startsWith("day.") && !name.startsWith("year.") && !name.startsWith("moon.") && name != "greeting" && name != "week") return null
        val now = ctx.dateTime
        return when (name) {
            "day.percent" -> (now.toLocalTime().toSecondOfDay() * 100 / 86_400).toString()
            "day.left" -> (24 - now.hour - 1).toString()
            "day.number" -> now.dayOfYear.toString()
            "year.percent" -> (now.dayOfYear * 100 / now.toLocalDate().lengthOfYear()).toString()
            "year.left" -> (now.toLocalDate().lengthOfYear() - now.dayOfYear).toString()
            "week" -> now.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR).toString()
            "moon.percent" -> (moonPhase(ctx.wallClockMs) * 100).toInt().toString()
            "moon.name" -> MOONS[(moonPhase(ctx.wallClockMs) * 8 + 0.5).toInt() % 8]
            "greeting" -> when (now.hour) { in 5..11 -> "Morning"; in 12..16 -> "Afternoon"; in 17..21 -> "Evening"; else -> "Night" }
            else -> null
        }
    }

    /** `{until:17:30}` counts down to a time of day, `{until:2027-01-01}` counts the days to a date. */
    private fun untilTime(ctx: RenderContext, target: String): String = try {
        val now = ctx.dateTime
        if ('-' in target) java.time.temporal.ChronoUnit.DAYS.between(now.toLocalDate(), java.time.LocalDate.parse(target)).toString()
        else {
            val left = Math.floorMod(java.time.LocalTime.parse(target).toSecondOfDay() - now.toLocalTime().toSecondOfDay(), 86_400)
            if (left >= 3600) "%d:%02d".format(left / 3600, left / 60 % 60) else "%d:%02d".format(left / 60, left % 60)
        }
    } catch (e: java.time.DateTimeException) {
        ""
    }

    private val MOONS = listOf("New moon", "Waxing crescent", "First quarter", "Waxing gibbous", "Full moon", "Waning gibbous", "Last quarter", "Waning crescent")

    /** 0 = new moon, 0.5 = full, from the mean length of a lunar month. */
    fun moonPhase(wallClockMs: Long): Double = Math.floorMod(wallClockMs - NEW_MOON_MS, MONTH_MS) / MONTH_MS.toDouble()

    private const val NEW_MOON_MS = 947_182_440_000L // 6 January 2000, 18:14 UTC
    private const val MONTH_MS = 2_551_442_877L

    /** True if the output can change by itself from one second to the next. */
    fun isLive(template: String): Boolean = LIVE.any { template.contains(it) }

    private val LIVE = listOf("{" + AppIds.LIVE, "{time", "{until", "{day.", "{net.", "{ram.", "{battery.watts", "{battery.time", "{uptime", "{volume", "{screen.", "{alarm.in")

    private fun formatTime(ctx: RenderContext, pattern: String): String =
        try {
            ctx.dateTime.format(DateTimeFormatter.ofPattern(if (ctx.hour24) pattern else pattern.replace('H', 'h')))
        } catch (e: IllegalArgumentException) {
            ""
        }
}
