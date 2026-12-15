package dev.glypher.core.matrix

/**
 * Bitmap fonts sized for a 13 x 13 matrix. Each glyph is a list of rows using '#' for on and
 * '.' for off; glyphs may have different widths. Lower-case input maps to upper case; unknown
 * characters render as [fallback].
 */
class PixelFont(
    val id: String,
    val height: Int,
    val letterSpacing: Int,
    private val glyphs: Map<Char, List<String>>,
    private val fallback: List<String>,
) {
    fun glyph(c: Char): List<String> = glyphs[c] ?: glyphs[c.uppercaseChar()] ?: fallback

    fun width(c: Char): Int = glyph(c).first().length

    /** Total width in pixels of [text], including spacing between glyphs but not after the last. */
    fun measure(text: String): Int =
        if (text.isEmpty()) 0 else text.sumOf { width(it) } + letterSpacing * (text.length - 1)

    /**
     * Draws [text] with its top-left corner at (x, y). Pixels may fall outside the grid; they are
     * clipped. Returns the x coordinate just after the last glyph.
     */
    fun draw(target: MutableFrame, text: String, x: Int, y: Int, value: Int = 255): Int {
        var cursor = x
        text.forEachIndexed { i, c ->
            val rows = glyph(c)
            rows.forEachIndexed { dy, row ->
                row.forEachIndexed { dx, px -> if (px == '#') target.plotMax(cursor + dx, y + dy, value) }
            }
            cursor += rows.first().length + if (i < text.length - 1) letterSpacing else 0
        }
        return cursor
    }

    companion object {
        /** 3 x 5 font (narrow punctuation is 1 px wide). Fits two lines of 2 digits: a stacked clock. */
        val TINY_3X5: PixelFont = PixelFont(
            id = "3x5",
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

        val ALL: List<PixelFont> = listOf(TINY_3X5, DOT_5X7, BOLD_4X5)

        fun byId(id: String): PixelFont = ALL.firstOrNull { it.id == id } ?: TINY_3X5
    }
}
