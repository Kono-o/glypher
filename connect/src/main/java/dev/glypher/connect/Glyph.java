package dev.glypher.connect;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * A glyph made in code: layers on top of each other, on a timeline. The same thing Studio makes, so a
 * user can open it there and change it.
 *
 * <pre>{@code
 * Glyph route = Glyph.create("route").length(2000)
 *     .add(Layer.path(900, points))
 *     .add(Layer.text("{km}").y(8).from(900).enter(Transition.FADE, 300));
 * glypher.setGlyph(route).moment("arrived");
 * }</pre>
 */
public final class Glyph {
    private final String id;
    private final JSONObject json = new JSONObject();
    private final JSONArray layers = new JSONArray();

    /** {@code id}: lower-case letters, digits and _. The same id as in your pack replaces that glyph. */
    public static Glyph create(String id) { return new Glyph(id); }

    private Glyph(String id) {
        if (!id.matches("[a-z][a-z0-9_]{0,31}")) throw new IllegalArgumentException("A glyph id is lower-case letters, digits and _, not \"" + id + "\"");
        this.id = id;
        Layer.put(json, "id", id);
        Layer.put(json, "name", id);
        Layer.put(json, "layers", layers);
    }

    /** What the user sees. */
    public Glyph name(String name) { Layer.put(json, "name", name); return this; }

    /** One round in ms. A moment plays one round (unless its event says more); a state repeats it. */
    public Glyph length(int ms) { Layer.put(json, "cycleMs", ms); return this; }

    /** Puts a layer on top of the ones before it. */
    public Glyph add(Layer layer) { layers.put(layer.json(layers.length() + 1)); return this; }

    public String id() { return id; }

    /** The glyph as it goes into a pack. */
    public String toJson() { return json.toString(); }
}
