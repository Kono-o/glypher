package dev.glypher.core.rules

import dev.glypher.core.model.FromWho

/**
 * Is this message or call one of "Sam or Alex, in WhatsApp or Discord, mentioning 'urgent'"?
 *
 * Names are compared without case, emoji or punctuation, but as a whole: "Sam" is not "Sam Lee". Only
 * when an app doesn't say who wrote is the name looked for inside the title.
 */
object WhoMatcher {
    fun matches(who: FromWho, app: String?, person: String? = null, chat: String? = null, title: String? = null, text: String? = null): Boolean {
        val anyApp = who.apps.isEmpty() || app in who.apps
        val fromThem = if (who.names.isEmpty()) anyApp else who.names.any { name ->
            // A name tied to some apps counts only there; any other name, in the rule's apps.
            (who.only[name]?.let { app in it } ?: anyApp) && isFrom(name, person, chat, title)
        }
        return fromThem && (who.words.isEmpty() || who.words.any { mentions(it, text) || mentions(it, title) })
    }

    private fun isFrom(name: String, person: String?, chat: String?, title: String?): Boolean =
        same(name, person) || same(name, chat) ||
            // "#general" in "#general (Some server)".
            (name.trim().startsWith("#") && (mentions(name, chat) || mentions(name, title))) ||
            (person == null && mentions(name, title))

    private fun same(a: String, b: String?): Boolean {
        if (b == null) return false
        val x = plain(a)
        // A name made only of emoji has nothing left to compare.
        return if (x.isEmpty()) a.isNotBlank() && a.trim() == b.trim() else x == plain(b)
    }

    private fun mentions(phrase: String, inside: String?): Boolean {
        if (inside == null || phrase.isBlank()) return false
        val x = plain(phrase)
        return if (x.isEmpty()) phrase.trim() in inside else " $x " in " ${plain(inside)} "
    }

    /** Lower case, letters and digits only, single spaces. Marks stay: they are part of the letter in many scripts. */
    private fun plain(s: String): String {
        val out = StringBuilder()
        s.codePoints().forEach { c ->
            val mark = Character.getType(c).let { it == Character.NON_SPACING_MARK.toInt() || it == Character.COMBINING_SPACING_MARK.toInt() } && c !in 0xFE00..0xFE0F
            when {
                Character.isLetterOrDigit(c) || mark -> out.appendCodePoint(Character.toLowerCase(c))
                c == '\''.code || c == 0x2019 || c == 0xFE0F || c == 0x200D || c == 0x200E || c == 0x200F -> Unit
                out.isNotEmpty() && out.last() != ' ' -> out.append(' ')
            }
        }
        return out.trim().toString()
    }
}
