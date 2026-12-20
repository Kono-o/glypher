package dev.glypher.core.render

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
                    arg != null -> ctx.values[name] ?: arg // {name:fallback}
                    else -> ctx.values[name].orEmpty()
                }
            }
        }
    }

    /** True if the template output depends on the wall clock (so it changes every minute or second). */
    fun usesTime(template: String): Boolean = template.contains("{time")

    private fun formatTime(ctx: RenderContext, pattern: String): String =
        try {
            ctx.dateTime.format(DateTimeFormatter.ofPattern(if (ctx.hour24) pattern else pattern.replace('H', 'h')))
        } catch (e: IllegalArgumentException) {
            ""
        }
}
