package dev.glypher.connect;

/** How a layer moves from one keyframe to the next. */
public enum Ease {
    /** The same speed all the way. */
    LINEAR,
    /** Sets off and arrives gently. */
    SMOOTH,
    /** Stays put, then jumps. */
    HOLD
}
