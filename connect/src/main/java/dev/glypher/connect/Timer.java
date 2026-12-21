package dev.glypher.connect;

/**
 * A value that counts by itself. Send it once: Glypher does the counting, so your app doesn't have to
 * stay awake. Glyphs read it as {@code {rest}} (1:30), {@code {rest.seconds}}, {@code {rest.minutes}},
 * {@code {rest.percent}} (0 to 100, gone by) and {@code {rest.left}} (100 to 0).
 *
 * <p>All times are {@link System#currentTimeMillis()}.
 */
public final class Timer {
    final String text;

    private Timer(String text) { this.text = text; }

    /** Counts down from now. */
    public static Timer seconds(long seconds) {
        long now = System.currentTimeMillis();
        return between(now, now + seconds * 1000);
    }

    /** Counts down from {@code startMs} to {@code endMs}, whenever it is sent. */
    public static Timer between(long startMs, long endMs) {
        if (endMs <= startMs) throw new IllegalArgumentException("A timer must end after it starts");
        return new Timer("until:" + startMs + ":" + endMs);
    }

    /** Counts up, like a stopwatch. */
    public static Timer since(long startMs) { return new Timer("since:" + startMs); }

    /** Stands still with {@code leftMs} of {@code totalMs} to go. */
    public static Timer paused(long leftMs, long totalMs) {
        if (totalMs <= 0 || leftMs < 0 || leftMs > totalMs) throw new IllegalArgumentException("Needs 0 <= left <= total and total > 0");
        return new Timer("paused:" + leftMs + ":" + totalMs);
    }

    @Override public String toString() { return text; }
}
