package dev.glypher.connect;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.List;
import java.util.Locale;

/**
 * One layer of a {@link Glyph}. Start with one of the static methods, then add to it:
 *
 * <pre>{@code
 * Layer.text("{km}").y(8).between(300, 1500).enter(Transition.PUSH_UP, 250)
 * }</pre>
 *
 * <p>The matrix is 13 by 13; x and y run from 0 at the top left. The corners aren't there, it is round.
 */
public final class Layer {
    static final int SIZE = 13;
    private static final int MAX_FRAMES = 300;

    private final JSONObject json = new JSONObject();
    private final JSONObject source;
    private final String type;

    private Layer(String type, String name) {
        this.type = type;
        source = new JSONObject();
        put(source, "type", type);
        put(json, "name", name);
        put(json, "source", source);
    }

    // ---- what it draws -------------------------------------------------------------------------------

    /**
     * A still picture, one string for each row: {@code #} is a lit LED, {@code 1} to {@code 9} dimmer
     * ones, anything else dark. A picture smaller than the matrix is centred.
     */
    public static Layer drawing(String... rows) { return animation(1000, new String[][] {rows}); }

    /** Pictures one after another, each {@code frameMs} long, over and over; see {@link #once}. */
    public static Layer animation(int frameMs, String[]... pictures) {
        Layer l = new Layer("frames", "Drawing");
        JSONArray frames = new JSONArray();
        for (String[] rows : pictures) frames.put(frame(pixels(rows), frameMs));
        put(l.source, "frames", frames);
        return l;
    }

    /**
     * Lights LEDs one after another and leaves them lit, like a route being drawn. Each point is
     * {@code {x, y}}; gaps between them are filled with straight lines.
     */
    public static Layer path(int totalMs, List<int[]> points) {
        if (points.isEmpty()) throw new IllegalArgumentException("A path needs points");
        java.util.LinkedHashSet<Integer> cells = new java.util.LinkedHashSet<>();
        int[] at = points.get(0);
        for (int[] p : points) {
            int steps = Math.max(1, Math.max(Math.abs(p[0] - at[0]), Math.abs(p[1] - at[1])));
            for (int i = 0; i <= steps; i++) {
                int x = Math.round(at[0] + (p[0] - at[0]) * i / (float) steps);
                int y = Math.round(at[1] + (p[1] - at[1]) * i / (float) steps);
                if (x >= 0 && y >= 0 && x < SIZE && y < SIZE) cells.add(y * SIZE + x);
            }
            at = p;
        }
        Layer l = new Layer("frames", "Path");
        JSONArray frames = new JSONArray();
        byte[] px = new byte[SIZE * SIZE];
        int each = Math.max(16, totalMs / Math.max(1, cells.size()));
        for (int c : cells) { px[c] = (byte) 255; frames.put(frame(px, each)); }
        put(l.source, "frames", frames);
        return l.once();
    }

    /**
     * A little program that draws every picture itself: {@code painter} is called once for each, with
     * {@code t} running from 0 to 1. It runs here, in your app, right away; what it drew becomes the layer.
     *
     * <pre>{@code
     * Layer.script(1200, 20, (p, t) -> p.circle(6, 6, 6 * t, 1 - t))
     * }</pre>
     *
     * @param fps pictures a second. A whole glyph holds 300 at most, so 3 seconds at 20 is 60 of them.
     */
    public static Layer script(int lengthMs, int fps, Painter painter) {
        if (lengthMs < 1 || fps < 1 || fps > 60) throw new IllegalArgumentException("A script needs a length, and 1 to 60 pictures a second");
        int count = Math.max(1, Math.round(lengthMs * fps / 1000f));
        if (count > MAX_FRAMES) throw new IllegalArgumentException(count + " pictures are too many, " + MAX_FRAMES + " fit. Make it shorter or lower the fps");
        Layer l = new Layer("frames", "Script");
        JSONArray frames = new JSONArray();
        byte[] last = null;
        int held = 0;
        for (int i = 0; i < count; i++) {
            Picture p = new Picture();
            painter.paint(p, i / (float) count);
            // Rounded from the total, so the parts add up to the whole.
            int ms = (int) ((long) lengthMs * (i + 1) / count - (long) lengthMs * i / count);
            if (last != null && !java.util.Arrays.equals(last, p.cells)) { frames.put(frame(last, held)); held = 0; }
            last = p.cells;
            held += ms;
        }
        frames.put(frame(last, held));
        put(l.source, "frames", frames);
        return l;
    }

    /** Text, with live values in braces: {@code "{reps} reps"}. Scrolls when it doesn't fit. */
    public static Layer text(String template) {
        Layer l = new Layer("text", "Text");
        put(l.source, "template", template);
        put(l.source, "mode", "AUTO");
        return l;
    }

    /** A number or short text whose digits roll over when they change. */
    public static Layer number(String template) { return widget("ROLLING", "Number", template); }

    /** A ring that fills. {@code value} is a template such as {@code "{rest.left}"}, 0 to 100 unless {@link #range} says otherwise. */
    public static Layer ring(String value) { return widget("PROGRESS_RING", "Ring", value); }

    /** The whole matrix filling up; {@code set("wave", true)} makes it liquid. */
    public static Layer fill(String value) { return widget("LEVEL_FILL", "Fill", value); }

    /** A bar with the number above it. */
    public static Layer bar(String value) { return widget("BAR", "Bar", value); }

    /** LEDs lighting one by one. */
    public static Layer dots(String value) { return widget("DOT_FILL", "Dots", value); }

    /** A dial with a needle. */
    public static Layer dial(String value) { return widget("NEEDLE", "Dial", value); }

    /** Light that moves by itself. */
    public static Layer particles(Particles kind) {
        Layer l = new Layer("generator", "Particles");
        put(l.source, "kind", kind.name());
        put(l.source, "params", new JSONObject());
        return l;
    }

    /** Any widget of the format by name; the guide lists them with their settings. */
    public static Layer widget(String kind, String name, String value) {
        Layer l = new Layer("widget", name);
        put(l.source, "kind", kind);
        put(l.source, "params", new JSONObject());
        return value == null ? l : l.set("value", value);
    }

    // ---- settings of particles and widgets -------------------------------------------------------------

    /** One setting by name, e.g. {@code set("count", 20)} or {@code set("thick", 2)}. */
    public Layer set(String setting, Object value) {
        JSONObject params = source.optJSONObject("params");
        if (params == null) throw new IllegalStateException("Only widgets and particles have settings");
        // Particles take numbers, widgets take text.
        if (type.equals("generator")) put(params, setting, value instanceof Boolean ? ((Boolean) value ? 1.0 : 0.0) : ((Number) value).doubleValue());
        else put(params, setting, value instanceof Boolean ? value.toString() : Glypher.text(value));
        return this;
    }

    /** The values that count as empty and full. */
    public Layer range(double empty, double full) { return set("min", empty).set("max", full); }

    // ---- text ------------------------------------------------------------------------------------------

    /** "3x5" (the default), "4x5", "5x7", "round", "serif"... The guide shows them all. */
    public Layer font(String font) { return type.equals("text") ? text("font", font) : set("font", font); }

    /** Top row of the text or number. */
    public Layer y(int row) { return type.equals("text") ? text("y", row) : set("y", row); }

    /** Always scroll, at this many LEDs a second. */
    public Layer scroll(float speed) { text("mode", "MARQUEE"); return text("speed", (double) speed); }

    // ---- time ------------------------------------------------------------------------------------------

    /** Only there from {@code startMs} to {@code endMs} of the glyph's length. */
    public Layer between(int startMs, int endMs) { put(json, "startMs", startMs); put(json, "endMs", endMs); return this; }

    /** There from {@code startMs} on. */
    public Layer from(int startMs) { put(json, "startMs", startMs); return this; }

    /** Plays an animation once and stays on its last picture. */
    public Layer once() {
        if (!type.equals("frames")) throw new IllegalStateException("Only drawings play once");
        put(source, "loop", "ONCE");
        return this;
    }

    public Layer enter(Transition how, int ms) { return hand("enter", how, ms); }

    public Layer exit(Transition how, int ms) { return hand("exit", how, ms); }

    /**
     * A keyframe: {@code atMs} after the layer appears it is moved by {@code dx}, {@code dy} LEDs and
     * {@code opacity} (0 to 1) bright. In between it glides. Call it once for every keyframe, in order.
     *
     * <pre>{@code
     * Layer.drawing("###", "###").key(0, -10, 0, 1).key(400, 0, 0, 1).key(1000, 0, 0, 0)
     * }</pre>
     */
    public Layer key(int atMs, int dx, int dy, float opacity) { return key(atMs, dx, dy, opacity, Ease.SMOOTH); }

    /** The same, choosing how it moves on from here to the next keyframe. */
    public Layer key(int atMs, int dx, int dy, float opacity, Ease ease) {
        JSONArray all = json.optJSONArray("keyframes");
        if (all == null) put(json, "keyframes", all = new JSONArray());
        else if (all.optJSONObject(all.length() - 1).optInt("atMs") >= atMs) throw new IllegalArgumentException("Keyframes go in order of time");
        JSONObject k = new JSONObject();
        put(k, "atMs", atMs);
        put(k, "x", dx);
        put(k, "y", dy);
        put(k, "opacity", round(opacity));
        put(k, "ease", ease.name());
        all.put(k);
        return this;
    }

    // ---- looks -----------------------------------------------------------------------------------------

    /** {@code amount} from 0 to 1; {@code periodMs} is how long one round takes. Several add up. */
    public Layer effect(Effect kind, float amount, int periodMs) {
        JSONArray all = json.optJSONArray("effects");
        if (all == null) put(json, "effects", all = new JSONArray());
        JSONObject e = new JSONObject();
        put(e, "kind", kind.name());
        put(e, "amount", round(amount));
        put(e, "periodMs", periodMs);
        all.put(e);
        return this;
    }

    public Layer opacity(float opacity) { put(json, "opacity", round(opacity)); return this; }

    /** Plays the layer's animation and keyframes backwards. Since 1.1.0. */
    public Layer reverse() { put(json, "reverse", true); return this; }

    public Layer blend(Blend blend) { put(json, "blend", blend.name()); return this; }

    /** Moves it by so many LEDs; negative is left and up. */
    public Layer move(int dx, int dy) {
        JSONObject t = new JSONObject();
        put(t, "offsetX", dx);
        put(t, "offsetY", dy);
        put(json, "transform", t);
        return this;
    }

    /** What Studio calls it. */
    public Layer name(String name) { put(json, "name", name); return this; }

    // ---- internals -------------------------------------------------------------------------------------

    JSONObject json(int index) {
        put(json, "id", "layer" + index);
        return json;
    }

    private Layer hand(String key, Transition how, int ms) {
        JSONObject t = new JSONObject();
        put(t, "kind", how.name());
        put(t, "ms", ms);
        put(json, key, t);
        return this;
    }

    private Layer text(String key, Object value) {
        if (!type.equals("text")) throw new IllegalStateException("Only for text layers");
        put(source, key, value);
        return this;
    }

    private static double round(float v) { return Double.parseDouble(String.format(Locale.ROOT, "%.3f", v)); }

    private static JSONObject frame(byte[] pixels, int ms) {
        JSONObject f = new JSONObject();
        put(f, "pixels", base64(pixels));
        put(f, "durationMs", ms);
        return f;
    }

    static byte[] pixels(String... rows) {
        int wide = 0;
        for (String r : rows) wide = Math.max(wide, r.length());
        if (rows.length > SIZE || wide > SIZE) throw new IllegalArgumentException("A picture is at most 13 by 13, this one is " + wide + " by " + rows.length);
        byte[] px = new byte[SIZE * SIZE];
        int top = (SIZE - rows.length) / 2;
        int left = (SIZE - wide) / 2;
        for (int y = 0; y < rows.length; y++) for (int x = 0; x < rows[y].length(); x++) {
            px[(top + y) * SIZE + left + x] = (byte) light(rows[y].charAt(x));
        }
        return px;
    }

    static int light(char c) { return c == '#' ? 255 : c >= '1' && c <= '9' ? (c - '0') * 25 : 0; }

    /** android.util.Base64 would do, but this way glyphs can be made and tested on any JVM. */
    static String base64(byte[] in) {
        final String abc = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
        StringBuilder out = new StringBuilder((in.length + 2) / 3 * 4);
        for (int i = 0; i < in.length; i += 3) {
            int n = (in[i] & 255) << 16 | (i + 1 < in.length ? in[i + 1] & 255 : 0) << 8 | (i + 2 < in.length ? in[i + 2] & 255 : 0);
            out.append(abc.charAt(n >> 18)).append(abc.charAt(n >> 12 & 63));
            out.append(i + 1 < in.length ? abc.charAt(n >> 6 & 63) : '=').append(i + 2 < in.length ? abc.charAt(n & 63) : '=');
        }
        return out.toString();
    }

    static void put(JSONObject o, String key, Object value) {
        try { o.put(key, value); } catch (JSONException e) { throw new IllegalArgumentException(key + " can't be " + value, e); }
    }
}
