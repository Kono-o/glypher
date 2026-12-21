package dev.glypher.connect;

/** Draws one picture of a {@link Layer#script}. Each starts out dark. */
public interface Painter {
    /** {@code t}: how far along, from 0 up to, but not quite, 1. */
    void paint(Picture picture, float t);
}
