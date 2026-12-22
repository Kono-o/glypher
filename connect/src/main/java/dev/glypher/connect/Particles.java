package dev.glypher.connect;

/** Moving light that draws itself. Each takes numbers through {@link Layer#set}; the usual ones are {@code periodMs} and {@code count}. */
public enum Particles {
    /** Whole disc (or just the ring, ring=1) fades in and out. params: periodMs, min, max, ring. */
    BREATHE,
    /** Random twinkling LEDs. params: density (0..1), fadeMs. */
    SPARKLE,
    /** Rings expanding from the centre. params: periodMs, width, rings (staggered copies). */
    RIPPLE,
    /** A comet running around the outer ring. params: periodMs, tail. */
    ORBIT,
    /** Mirrored bars bouncing around the middle row. params: bars, gap, speed, amp (0..1). */
    EQUALIZER,
    /** Arms sweeping round the centre with a fading trail. params: periodMs, arms, radius, inner, trail (radians). */
    SPIN,
    /** Ring split into lit/dim segments that rotate. params: periodMs, segments, duty (0..1), dim. */
    CHASE,
    /** Bubbles rising from the bottom. params: count, speed (rows per second). */
    RISE,
    /** A bright line sweeping up and down with a trail. params: periodMs. */
    SCAN,
    /** Two quick beats then a rest, like a pulse. params: periodMs, max, ring. */
    HEARTBEAT,
    /** Spokes shooting out from the centre. params: periodMs, spokes. */
    BURST,
    /** Particles spiralling into the centre. params (all particle effects): periodMs, count. */
    GRAVITY,
    /** Particles thrown up from the bottom edge and falling back. */
    FOUNTAIN,
    /** Two strands winding round each other. */
    HELIX,
    /** Diagonal streaks falling across the matrix. */
    METEORS,
    /** Slow ribbons of light. */
    AURORA,
    /** A ring of particles breathing in and out of shape. */
    PULSAR,
    /** Stars streaking out of the centre, accelerating. */
    WARP,
    /** Drops running down the columns. */
    RAIN,
    /**
     * Rockets that climb and burst. params: style (0 peony, 1 ring, 2 willow, 3 crackle, 4 palm,
     * 5 all in turn), rockets, spread, gravity.
     */
    FIREWORKS,
    /** Jagged bolts that strike, flicker and fade. params: periodMs, count (bolts per strike). */
    LIGHTNING,
    /** A voice-like waveform running right to left. params: speed, amp, gap. */
    WAVEFORM,
    /** Arms of light winding out of the centre. params: periodMs, arms. */
    SPIRAL,
    /** Slow interference blobs. params: periodMs. */
    PLASMA,
    /** A snake wandering over the matrix. params: periodMs (per lap), tail. */
    SNAKE,
    /** Scraps tumbling down, swaying. params: periodMs, count. */
    CONFETTI,
    /** Electrons on tilted orbits. params: periodMs, count. */
    ATOM,
    /** Fire licking up from the bottom edge. params: periodMs (per row climbed), amp (height, 0..1). */
    FLAME,
    /** Flakes drifting down. params: periodMs, count, wind, pile (rows of settled snow). */
    SNOW,
    /** Glowing specks rising and dying. params: periodMs, count, wind. */
    EMBERS,
    /** Points of light wandering and blinking. params: periodMs, count. */
    FIREFLIES,
    /** A hand-held sparkler spitting in every direction. params: periodMs, count, spread. */
    SPARKLER,
    /** One blast after another from the centre. params: periodMs, count, gravity. */
    EXPLOSION,
    /** Lava thrown out of a cone. params: periodMs, count, spread. */
    VOLCANO,
    /** Stars turning round a bright core. params: periodMs, count, arms. */
    GALAXY,
    /** A funnel of debris. params: periodMs, count. */
    TORNADO,
    /** Glowing columns of falling code. params: periodMs, count, tail. */
    CODE,
    /** Balls bouncing on the rim. params: periodMs, count. */
    BALLS,
    /** A sweeping beam that lights up targets. params: periodMs, count. */
    RADAR,
    /** Slow blobs that merge and part. params: periodMs, count. */
    LAVA,
    /** A flock turning together. params: periodMs, count. */
    SWARM,
    /** Petals opening and closing. params: periodMs, count (petals). */
    BLOOM,
    /** A square tunnel rushing past. params: periodMs, count (sides). */
    TUNNEL,
    /** Puffs rising, widening and thinning. params: periodMs, count, wind. Since 1.1.0. */
    SMOKE,
    /** Layers of stars drifting sideways, twinkling. params: periodMs, count. Since 1.1.0. */
    STARFIELD,
    /** Now and then a star shooting across. params: periodMs, count. Since 1.1.0. */
    SHOOTING_STARS,
    /** Motes wandering in a draught. params: periodMs, count. Since 1.1.0. */
    DUST,
    /** Drops landing, each spreading a ring. params: periodMs, count. Since 1.1.0. */
    PUDDLE,
    /** Molecules bouncing round a box. params: periodMs, count, speed. Since 1.1.0. */
    GAS,
    /** Water pouring from the top, splashing at the bottom. params: periodMs, count, width. Since 1.1.0. */
    WATERFALL,
    /** Sparks raining from a point. params: periodMs, count. Since 1.1.0. */
    WELDING,
    /** Charge drawn in to the middle until it flashes. params: periodMs, count. Since 1.1.0. */
    CHARGE,
    /** Packets of charge climbing up wires. params: periodMs, lanes. Since 1.1.0. */
    CURRENT,
    /** Particles circling a drain. params: periodMs, count. Since 1.1.0. */
    WHIRLPOOL,
    /** Petals drifting down, turning. params: periodMs, count, wind. Since 1.1.0. */
    PETALS,
    /** Comets on tilted ellipses. params: periodMs, count. Since 1.1.0. */
    COMETS,
    /** Soft rings breathing out from the middle. params: periodMs, rings. Since 1.1.0. */
    PULSE_RINGS
}
