package dev.glypher.glyph

import android.os.Message
import com.nothing.ketchum.GlyphToy

/** Events the system sends to a bound Glyph Toy service. */
enum class ToyEvent {
    /** About once a minute while the toy is the selected Always-on Glyph Toy. */
    AOD,
    /** Glyph Button long press. Not available on Phone (4a) Pro (no Glyph Touch); kept for completeness. */
    CHANGE,
    ACTION_DOWN,
    ACTION_UP,
}

object ToyEvents {
    /** Decodes a toy [Message], or null if it is not a Glyph Toy message. */
    fun parse(msg: Message): ToyEvent? {
        if (msg.what != GlyphToy.MSG_GLYPH_TOY) return null
        return when (msg.data?.getString(GlyphToy.MSG_GLYPH_TOY_DATA)) {
            GlyphToy.EVENT_AOD -> ToyEvent.AOD
            GlyphToy.EVENT_CHANGE -> ToyEvent.CHANGE
            GlyphToy.EVENT_ACTION_DOWN -> ToyEvent.ACTION_DOWN
            GlyphToy.EVENT_ACTION_UP -> ToyEvent.ACTION_UP
            else -> null
        }
    }
}
