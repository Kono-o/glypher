package dev.glypher.connect;

/**
 * The matrix inside a {@link Layer#script}: 13 by 13, x and y from 0 at the top left, light from 0 to 1.
 * Drawing outside is fine, it just isn't seen. Where things overlap, the brighter one wins.
 */
public final class Picture {
    final byte[] cells = new byte[Layer.SIZE * Layer.SIZE];

    Picture() {}

    /** One LED. */
    public Picture dot(int x, int y, float light) {
        if (x < 0 || y < 0 || x >= Layer.SIZE || y >= Layer.SIZE) return this;
        int v = Math.round(Math.max(0, Math.min(1, light)) * 255);
        int i = y * Layer.SIZE + x;
        if (v > (cells[i] & 255)) cells[i] = (byte) v;
        return this;
    }

    /** One LED somewhere between others: the nearest ones share its light, so slow movement looks smooth. */
    public Picture spark(float x, float y, float light) {
        int left = (int) Math.floor(x);
        int top = (int) Math.floor(y);
        float fx = x - left;
        float fy = y - top;
        return dot(left, top, light * (1 - fx) * (1 - fy)).dot(left + 1, top, light * fx * (1 - fy))
                .dot(left, top + 1, light * (1 - fx) * fy).dot(left + 1, top + 1, light * fx * fy);
    }

    public Picture line(float x1, float y1, float x2, float y2, float light) {
        int steps = Math.max(1, (int) Math.ceil(Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1))));
        for (int i = 0; i <= steps; i++) dot(Math.round(x1 + (x2 - x1) * i / steps), Math.round(y1 + (y2 - y1) * i / steps), light);
        return this;
    }

    /** An outline one LED thick. */
    public Picture circle(float x, float y, float radius, float light) { return round(x, y, radius, light, true); }

    public Picture disc(float x, float y, float radius, float light) { return round(x, y, radius, light, false); }

    /** A filled box. */
    public Picture box(int x, int y, int width, int height, float light) {
        for (int i = Math.max(0, x); i < Math.min(Layer.SIZE, x + width); i++) for (int j = Math.max(0, y); j < Math.min(Layer.SIZE, y + height); j++) dot(i, j, light);
        return this;
    }

    /** A small picture from strings, the way {@link Layer#drawing} takes them, with its top left at x, y. */
    public Picture stamp(int x, int y, String... rows) {
        for (int j = 0; j < rows.length; j++) for (int i = 0; i < rows[j].length(); i++) dot(x + i, y + j, Layer.light(rows[j].charAt(i)) / 255f);
        return this;
    }

    private Picture round(float x, float y, float radius, float light, boolean outline) {
        for (int i = 0; i < Layer.SIZE; i++) for (int j = 0; j < Layer.SIZE; j++) {
            double d = Math.hypot(i - x, j - y);
            if (d <= radius + 0.5 && (!outline || d > radius - 0.5)) dot(i, j, light);
        }
        return this;
    }
}
