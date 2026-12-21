package dev.glypher.connect;

/** A live effect on one layer. Those marked as particles are given off by the lit LEDs. */
public enum Effect {
    /** Brightness over time. */
    PULSE, BLINK, STROBE, TWINKLE, SHIMMER, RADIATE,
    /** Movement. */
    SHAKE, WOBBLE, BOB, WAVE, SWING, SPIN, ZOOM, SCROLL_X, SCROLL_Y, GLITCH,
    /** Repeats of earlier moments, like a light trail. */
    ECHO,
    /** Reveal and hide. */
    TYPE_ON, SPOTLIGHT, EVAPORATE,
    /** Particles given off by the lit LEDs. */
    SPARKS, EMBERS, CRUMBLE, DRIP, FIREWORK, SNOWFALL, ORBITERS, DUST,
    /** Light and shape travelling through the picture. */
    SHOCKWAVE, RAIN_LIT, STROKE, HEARTBEAT,
    /** Shape and tone; these don't move by themselves. */
    GLOW, OUTLINE, PIXELATE, THIN, HALFTONE, HARD_EDGE, INVERT, MIRROR, KALEIDOSCOPE, VIGNETTE, SCANLINES, DITHER
}
