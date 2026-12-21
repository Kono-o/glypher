package dev.glypher.connect;

/** How a layer meets the ones below it. */
public enum Blend {
    /** Replace lower layers where this layer is non-zero. */
    NORMAL,
    /** Brighter of the two values (the natural "light" blend; default). */
    MAX,
    /** Sum, clamped to 255. */
    ADD,
    /** Lower minus this layer, clamped to 0. Good for "cut-outs". */
    SUBTRACT,
    /** Multiply (this layer acts as a brightness mask for everything below). */
    MULTIPLY,
    /** Show lower layers only where this layer is lit. */
    MASK
}
