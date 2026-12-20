package dev.glypher.core.rules

import dev.glypher.core.model.Shuffle

/**
 * Decides whose turn it is among several looks. It is a shuffled deck: every look is dealt once
 * before the deck is shuffled again, and the first card of a new deck is never the last card of the
 * old one, so the same look can't come up twice in a row. The answer depends only on its inputs, so
 * restarting the app doesn't change today's look.
 */
object LookPicker {
    fun pick(key: String, sceneIds: List<String>, slot: Long): String? {
        val ids = sceneIds.distinct()
        val n = ids.size
        if (n <= 2) return ids.getOrNull(if (n == 2) Math.floorMod(slot, 2L).toInt() else 0)
        val deck = Math.floorDiv(slot, n.toLong())
        return deal(key, ids, deck)[Math.floorMod(slot, n.toLong()).toInt()]
    }

    private fun deal(key: String, ids: List<String>, deck: Long): List<String> {
        val cards = shuffled(key, ids, deck)
        // With three or more cards, swapping the first two never moves the last, so one look back is enough.
        if (cards.first() == shuffled(key, ids, deck - 1).last()) cards.add(1, cards.removeAt(0))
        return cards
    }

    private fun shuffled(key: String, ids: List<String>, deck: Long): MutableList<String> =
        ids.sorted().toMutableList().apply { shuffle(java.util.Random(key.hashCode() * 31L + deck * 1_000_003L)) }

    /** Which turn a timed shuffle is on, from local time in minutes since 1970. Weeks start on Monday. */
    fun slotAt(localMinute: Long, everyMinutes: Int): Long = Math.floorDiv(localMinute + offset(everyMinutes), everyMinutes.coerceAtLeast(1).toLong())

    /** Minutes until the next turn. */
    fun minutesLeft(localMinute: Long, everyMinutes: Int): Long =
        everyMinutes - Math.floorMod(localMinute + offset(everyMinutes), everyMinutes.coerceAtLeast(1).toLong())

    private fun offset(every: Int) = if (every == Shuffle.WEEKLY) 3 * 1_440L else 0L
}
