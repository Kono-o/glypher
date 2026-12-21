package dev.glypher.connect;

/** How one picture hands over to the next, and how a layer comes and goes. */
public enum Transition {
    /** Instant switch. */
    CUT,
    /** Cross-fade. */
    FADE,
    /** Old look fades out completely before the new one fades in. */
    DIP,
    /** LEDs flip over one by one in a fixed random order, like a dot-matrix refresh. */
    DISSOLVE,
    /** A line sweeps from top to bottom. */
    WIPE_DOWN,
    /** A line sweeps from bottom to top. */
    WIPE_UP,
    /** A clock hand sweeps round clockwise from 12. */
    SWEEP,
    /** A circle opens from the centre. */
    IRIS,
    /** The old look slides up and away as the new one rises in. */
    PUSH_UP,
    /** Every lit LED flies outwards while the new picture's LEDs fly in. */
    STARDUST,
    /** The new look spirals out of the centre. */
    VORTEX,
    /** Opens from the middle row to the top and bottom. */
    SHUTTER,
    /** A ragged, glowing front burns outwards. */
    PLASMA,
    /** The old look streams off the top as the new one rises in, LED by LED. */
    RECHARGE,
    /** Odd and even rows slide in from opposite sides. */
    SPLIT,
    /** Opens from the middle column to both sides. */
    CURTAIN,
    /** Rows jitter sideways and swap over one at a time. */
    GLITCH,
    /** A lightning bolt strikes, the matrix flashes, and the new look is left glowing. */
    ZAP,
    /** Corner to corner. */
    DIAGONAL,
    /** Four slats open together. */
    BLINDS,
    CHECKER,
    /** A wave runs outwards with echoes behind it. */
    RIPPLE,
    /** Spokes shoot out and fill in. */
    STARBURST,
    PUSH_DOWN, PUSH_LEFT, PUSH_RIGHT,
    /** The old look rushes past; the new one grows out of the centre. */
    ZOOM,
    /** Turns over like a coin. */
    FLIP,
    /** The old look drips away. */
    MELT,
    /** The new look falls in, drop by drop. */
    RAINFALL,
    /** Opens along a jumping waveform. */
    WAVEFORM,
    PIXELATE,
    /** The new look drops in and bounces. */
    BOUNCE,
    FLASH
}
