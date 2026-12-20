package dev.glypher.core.matrix

/**
 * Bitmap fonts sized for a 13 x 13 matrix. Each glyph is a list of rows using '#' for on and
 * '.' for off; glyphs may have different widths. Fonts without small letters show capitals;
 * unknown characters render as [fallback].
 *
 * [height] is the height of capitals and digits. Text is placed by the top of its capitals;
 * accents may rise [above] rows over that and tails hang below.
 */
class PixelFont(
    val id: String,
    val height: Int,
    val letterSpacing: Int,
    private val glyphs: Map<Char, List<String>>,
    private val fallback: List<String>,
    val label: String = id,
    private val above: Int = 0,
) {
    fun glyph(c: Char): List<String> = glyphs[c] ?: glyphs[c.uppercaseChar()] ?: fallback

    fun width(c: Char): Int = glyph(c).first().length

    /** Total width in pixels of [text], including spacing between glyphs but not after the last. */
    fun measure(text: String, spacing: Int = letterSpacing): Int =
        if (text.isEmpty()) 0 else text.sumOf { width(it) } + spacing * (text.length - 1)

    /**
     * Draws [text] with its top-left corner at (x, y). Pixels may fall outside the grid; they are
     * clipped. Returns the x coordinate just after the last glyph.
     */
    fun draw(target: MutableFrame, text: String, x: Int, y: Int, value: Int = 255, spacing: Int = letterSpacing): Int {
        var cursor = x
        text.forEachIndexed { i, c ->
            val rows = glyph(c)
            rows.forEachIndexed { dy, row ->
                row.forEachIndexed { dx, px -> if (px == '#') target.plotMax(cursor + dx, y - above + dy, value) }
            }
            cursor += rows.first().length + if (i < text.length - 1) spacing else 0
        }
        return cursor
    }

    /** The same letters reshaped: how the taller, wider, heavier and slanted fonts are made. */
    private fun reshaped(id: String, label: String, height: Int, shape: (List<String>) -> List<String>) =
        PixelFont(id, height, letterSpacing, glyphs.mapValues { shape(it.value) }, shape(fallback), label)

    companion object {
        /** 3 x 5 font (narrow punctuation is 1 px wide). Fits two lines of 2 digits: a stacked clock. */
        val TINY_3X5: PixelFont = PixelFont(
            id = "3x5",
            label = "Small",
            height = 5,
            letterSpacing = 1,
            fallback = listOf("###", "#.#", "#.#", "#.#", "###"),
            glyphs = mapOf(
                '0' to listOf("###", "#.#", "#.#", "#.#", "###"),
                '1' to listOf(".#.", "##.", ".#.", ".#.", "###"),
                '2' to listOf("###", "..#", "###", "#..", "###"),
                '3' to listOf("###", "..#", ".##", "..#", "###"),
                '4' to listOf("#.#", "#.#", "###", "..#", "..#"),
                '5' to listOf("###", "#..", "###", "..#", "###"),
                '6' to listOf("###", "#..", "###", "#.#", "###"),
                '7' to listOf("###", "..#", "..#", ".#.", ".#."),
                '8' to listOf("###", "#.#", "###", "#.#", "###"),
                '9' to listOf("###", "#.#", "###", "..#", "###"),
                'A' to listOf(".#.", "#.#", "###", "#.#", "#.#"),
                'B' to listOf("##.", "#.#", "##.", "#.#", "##."),
                'C' to listOf(".##", "#..", "#..", "#..", ".##"),
                'D' to listOf("##.", "#.#", "#.#", "#.#", "##."),
                'E' to listOf("###", "#..", "##.", "#..", "###"),
                'F' to listOf("###", "#..", "##.", "#..", "#.."),
                'G' to listOf(".##", "#..", "#.#", "#.#", ".##"),
                'H' to listOf("#.#", "#.#", "###", "#.#", "#.#"),
                'I' to listOf("###", ".#.", ".#.", ".#.", "###"),
                'J' to listOf("..#", "..#", "..#", "#.#", ".#."),
                'K' to listOf("#.#", "#.#", "##.", "#.#", "#.#"),
                'L' to listOf("#..", "#..", "#..", "#..", "###"),
                'M' to listOf("#.#", "###", "###", "#.#", "#.#"),
                'N' to listOf("##.", "#.#", "#.#", "#.#", "#.#"),
                'O' to listOf(".#.", "#.#", "#.#", "#.#", ".#."),
                'P' to listOf("##.", "#.#", "##.", "#..", "#.."),
                'Q' to listOf(".#.", "#.#", "#.#", "##.", ".##"),
                'R' to listOf("##.", "#.#", "##.", "#.#", "#.#"),
                'S' to listOf(".##", "#..", ".#.", "..#", "##."),
                'T' to listOf("###", ".#.", ".#.", ".#.", ".#."),
                'U' to listOf("#.#", "#.#", "#.#", "#.#", "###"),
                'V' to listOf("#.#", "#.#", "#.#", "#.#", ".#."),
                'W' to listOf("#.#", "#.#", "###", "###", "#.#"),
                'X' to listOf("#.#", "#.#", ".#.", "#.#", "#.#"),
                'Y' to listOf("#.#", "#.#", ".#.", ".#.", ".#."),
                'Z' to listOf("###", "..#", ".#.", "#..", "###"),
                ' ' to listOf("..", "..", "..", "..", ".."),
                ':' to listOf(".", "#", ".", "#", "."),
                '.' to listOf(".", ".", ".", ".", "#"),
                ',' to listOf("..", "..", "..", ".#", "#."),
                '!' to listOf("#", "#", "#", ".", "#"),
                '\'' to listOf("#", "#", ".", ".", "."),
                '?' to listOf("###", "..#", ".##", "...", ".#."),
                '-' to listOf("...", "...", "###", "...", "..."),
                '+' to listOf("...", ".#.", "###", ".#.", "..."),
                '/' to listOf("..#", "..#", ".#.", "#..", "#.."),
                '%' to listOf("#.#", "..#", ".#.", "#..", "#.#"),
                '#' to listOf("#.#", "###", "#.#", "###", "#.#"),
                '<' to listOf("..#", ".#.", "#..", ".#.", "..#"),
                '>' to listOf("#..", ".#.", "..#", ".#.", "#.."),
                '(' to listOf(".#", "#.", "#.", "#.", ".#"),
                ')' to listOf("#.", ".#", ".#", ".#", "#."),
                '=' to listOf("...", "###", "...", "###", "..."),
                '*' to listOf("#.#", ".#.", "#.#", "...", "..."),
                '@' to listOf("###", "#.#", "###", "#..", "###"),
                '&' to listOf(".#.", "#.#", ".#.", "#.#", ".##"),
            ),
        )

        /**
         * 5 x 7 dot-matrix font (I and some punctuation are narrower). Two digits fit across the
         * matrix (5 + 1 + 5 = 11 columns), which makes it the "big number" font. The UI uses the
         * same glyphs for its dot-matrix headings, so the app and the hardware share one look.
         */
        val DOT_5X7: PixelFont = PixelFont(
            id = "5x7",
            label = "Dot matrix",
            height = 7,
            letterSpacing = 1,
            fallback = listOf("#####", "#...#", "#...#", "#...#", "#...#", "#...#", "#####"),
            glyphs = mapOf(
                '0' to listOf(".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."),
                '1' to listOf("..#..", ".##..", "..#..", "..#..", "..#..", "..#..", ".###."),
                '2' to listOf(".###.", "#...#", "....#", "...#.", "..#..", ".#...", "#####"),
                '3' to listOf("#####", "...#.", "..#..", "...#.", "....#", "#...#", ".###."),
                '4' to listOf("...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#."),
                '5' to listOf("#####", "#....", "####.", "....#", "....#", "#...#", ".###."),
                '6' to listOf("..##.", ".#...", "#....", "####.", "#...#", "#...#", ".###."),
                '7' to listOf("#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#..."),
                '8' to listOf(".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."),
                '9' to listOf(".###.", "#...#", "#...#", ".####", "....#", "...#.", ".##.."),
                'A' to listOf(".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"),
                'B' to listOf("####.", "#...#", "#...#", "####.", "#...#", "#...#", "####."),
                'C' to listOf(".###.", "#...#", "#....", "#....", "#....", "#...#", ".###."),
                'D' to listOf("####.", "#...#", "#...#", "#...#", "#...#", "#...#", "####."),
                'E' to listOf("#####", "#....", "#....", "####.", "#....", "#....", "#####"),
                'F' to listOf("#####", "#....", "#....", "####.", "#....", "#....", "#...."),
                'G' to listOf(".###.", "#...#", "#....", "#.###", "#...#", "#...#", ".####"),
                'H' to listOf("#...#", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"),
                'I' to listOf("###", ".#.", ".#.", ".#.", ".#.", ".#.", "###"),
                'J' to listOf("..###", "...#.", "...#.", "...#.", "...#.", "#..#.", ".##.."),
                'K' to listOf("#...#", "#..#.", "#.#..", "##...", "#.#..", "#..#.", "#...#"),
                'L' to listOf("#....", "#....", "#....", "#....", "#....", "#....", "#####"),
                'M' to listOf("#...#", "##.##", "#.#.#", "#.#.#", "#...#", "#...#", "#...#"),
                'N' to listOf("#...#", "#...#", "##..#", "#.#.#", "#..##", "#...#", "#...#"),
                'O' to listOf(".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."),
                'P' to listOf("####.", "#...#", "#...#", "####.", "#....", "#....", "#...."),
                'Q' to listOf(".###.", "#...#", "#...#", "#...#", "#.#.#", "#..#.", ".##.#"),
                'R' to listOf("####.", "#...#", "#...#", "####.", "#.#..", "#..#.", "#...#"),
                'S' to listOf(".####", "#....", "#....", ".###.", "....#", "....#", "####."),
                'T' to listOf("#####", "..#..", "..#..", "..#..", "..#..", "..#..", "..#.."),
                'U' to listOf("#...#", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."),
                'V' to listOf("#...#", "#...#", "#...#", "#...#", "#...#", ".#.#.", "..#.."),
                'W' to listOf("#...#", "#...#", "#...#", "#.#.#", "#.#.#", "#.#.#", ".#.#."),
                'X' to listOf("#...#", "#...#", ".#.#.", "..#..", ".#.#.", "#...#", "#...#"),
                'Y' to listOf("#...#", "#...#", ".#.#.", "..#..", "..#..", "..#..", "..#.."),
                'Z' to listOf("#####", "....#", "...#.", "..#..", ".#...", "#....", "#####"),
                ' ' to listOf("...", "...", "...", "...", "...", "...", "..."),
                ':' to listOf(".", ".", "#", ".", "#", ".", "."),
                '.' to listOf(".", ".", ".", ".", ".", ".", "#"),
                ',' to listOf("..", "..", "..", "..", "..", ".#", "#."),
                '!' to listOf("#", "#", "#", "#", "#", ".", "#"),
                '\'' to listOf("#", "#", ".", ".", ".", ".", "."),
                '?' to listOf(".###.", "#...#", "....#", "...#.", "..#..", ".....", "..#.."),
                '-' to listOf(".....", ".....", ".....", "#####", ".....", ".....", "....."),
                '+' to listOf(".....", "..#..", "..#..", "#####", "..#..", "..#..", "....."),
                '/' to listOf("....#", "...#.", "...#.", "..#..", ".#...", ".#...", "#...."),
                '%' to listOf("##..#", "##..#", "...#.", "..#..", ".#...", "#..##", "#..##"),
                '(' to listOf(".#", "#.", "#.", "#.", "#.", "#.", ".#"),
                ')' to listOf("#.", ".#", ".#", ".#", ".#", ".#", "#."),
                '&' to listOf(".##..", "#..#.", "#.#..", ".#...", "#.#.#", "#..#.", ".##.#"),
                '#' to listOf(".#.#.", "#####", ".#.#.", ".#.#.", ".#.#.", "#####", ".#.#."),
                '=' to listOf(".....", ".....", "#####", ".....", "#####", ".....", "....."),
                '*' to listOf(".....", "#.#.#", ".###.", "#####", ".###.", "#.#.#", "....."),
                '@' to listOf(".###.", "#...#", "#.###", "#.#.#", "#.###", "#....", ".####"),
                '·' to listOf(".", ".", ".", "#", ".", ".", "."),
            ),
        )

        /** Bold 4 x 5 digits in the spirit of 7-segment displays: the big stacked clock. */
        val BOLD_4X5: PixelFont = PixelFont(
            id = "4x5",
            label = "Bold digits",
            height = 5,
            letterSpacing = 1,
            fallback = listOf("####", "#..#", "#..#", "#..#", "####"),
            glyphs = mapOf(
                '0' to listOf("####", "#..#", "#..#", "#..#", "####"),
                '1' to listOf("..#.", ".##.", "..#.", "..#.", ".###"),
                '2' to listOf("####", "...#", "####", "#...", "####"),
                '3' to listOf("####", "...#", ".###", "...#", "####"),
                '4' to listOf("#..#", "#..#", "####", "...#", "...#"),
                '5' to listOf("####", "#...", "####", "...#", "####"),
                '6' to listOf("####", "#...", "####", "#..#", "####"),
                '7' to listOf("####", "...#", "...#", "...#", "...#"),
                '8' to listOf("####", "#..#", "####", "#..#", "####"),
                '9' to listOf("####", "#..#", "####", "...#", "####"),
                ' ' to listOf("....", "....", "....", "....", "...."),
                ':' to listOf(".", "#", ".", "#", "."),
            ),
        )

        /** The soft-cornered digits of Nothing's own matrix clock: corners left dark, so strokes look bent, not welded. */
        val ROUND_4X5: PixelFont = PixelFont(
            id = "round",
            label = "Rounded digits",
            height = 5,
            letterSpacing = 1,
            fallback = listOf(".##.", "#..#", "#..#", "#..#", ".##."),
            glyphs = mapOf(
                '0' to listOf(".##.", "#..#", "#..#", "#..#", ".##."),
                '1' to listOf("..#.", ".##.", "..#.", "..#.", "..#."),
                '2' to listOf("###.", "...#", ".##.", "#...", "####"),
                '3' to listOf("###.", "...#", "###.", "...#", "###."),
                '4' to listOf("#..#", "#..#", ".###", "...#", "...#"),
                '5' to listOf("####", "#...", ".##.", "...#", "###."),
                '6' to listOf(".##.", "#...", "###.", "#..#", ".##."),
                '7' to listOf("###.", "...#", "...#", "...#", "...#"),
                '8' to listOf(".##.", "#..#", ".##.", "#..#", ".##."),
                '9' to listOf(".##.", "#..#", ".###", "...#", ".##."),
                ' ' to listOf("....", "....", "....", "....", "...."),
                ':' to listOf(".", "#", ".", "#", "."),
            ),
        )

        private fun List<String>.rows(vararg pick: Int) = pick.map { this[it] }
        private fun List<String>.columns(f: (String) -> String) = map(f)

        /** Tall and narrow: the small font with its straight stretches doubled. */
        val TALL: PixelFont by lazy { TINY_3X5.reshaped("tall", "Tall", 9) { it.rows(0, 1, 1, 1, 2, 3, 3, 3, 4) } }
        /** Low and broad. */
        val WIDE: PixelFont by lazy { TINY_3X5.reshaped("wide", "Wide", 5) { g -> g.columns { r -> if (r.length < 3) r else "" + r[0] + r[1] + r[1] + r[1] + r[2] } } }
        /** Strokes two LEDs thick. */
        val HEAVY: PixelFont by lazy { DOT_5X7.reshaped("heavy", "Heavy", 7) { g -> g.columns { r -> String(CharArray(r.length + 1) { i -> if (r.getOrNull(i) == '#' || r.getOrNull(i - 1) == '#') '#' else '.' }) } } }
        val ITALIC: PixelFont by lazy { DOT_5X7.reshaped("italic", "Italic", 7) { g -> g.mapIndexed { y, r -> val lean = (6 - y) / 3; ".".repeat(lean) + r + ".".repeat(2 - lean) } } }
        /** Twice the small font: one or two characters fill the matrix. */
        val GIANT: PixelFont by lazy { TINY_3X5.reshaped("giant", "Giant", 10) { g -> g.flatMap { r -> r.map { "$it$it" }.joinToString("").let { w -> listOf(w, w) } } } }

        val SERIF: PixelFont by lazy { parse("serif", "Serif", FontData.SERIF) }
        val SERIF_BOLD: PixelFont by lazy { parse("serif-bold", "Serif bold", FontData.SERIF_BOLD) }
        val SANS: PixelFont by lazy { parse("sans", "Sans", FontData.SANS) }
        val SANS_BOLD: PixelFont by lazy { parse("sans-bold", "Sans bold", FontData.SANS_BOLD) }
        val MONO: PixelFont by lazy { parse("mono", "Typewriter", FontData.MONO) }

        private fun parse(id: String, label: String, data: String): PixelFont {
            val glyphs = data.lineSequence().filter { it.length > 2 }.associate { it[0] to it.substring(2).split('/') }
            val rows = glyphs.getValue('A').size
            return PixelFont(id, 7, 1, glyphs + (' ' to List(rows) { "..." }), glyphs.getValue('?'), label, above = 2)
        }

        val ALL: List<PixelFont> by lazy { listOf(TINY_3X5, DOT_5X7, ROUND_4X5, BOLD_4X5, SERIF, SERIF_BOLD, SANS, SANS_BOLD, MONO, HEAVY, ITALIC, WIDE, TALL, GIANT) }

        fun byId(id: String): PixelFont = ALL.firstOrNull { it.id == id } ?: TINY_3X5
    }
}
