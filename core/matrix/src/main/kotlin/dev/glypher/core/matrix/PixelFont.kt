package dev.glypher.core.matrix

/**
 * Bitmap fonts sized for a 13 x 13 matrix. Each glyph is a list of rows using '#' for on and
 * '.' for off; glyphs may have different widths. Fonts without small letters show capitals;
 * unknown characters render as [fallback].
 *
 * [height] is the height of capitals and digits. Text is placed by the top of its capitals;
 * accents may rise [above] rows over that and tails hang below. Besides '#', the digits '1' to '9'
 * are dimmer LEDs (tenths of full): how smooth fonts, shadows and glows are stored.
 */
class PixelFont(
    val id: String,
    val height: Int,
    val letterSpacing: Int,
    private val glyphs: Map<Char, List<String>>,
    private val fallback: List<String>,
    val label: String = id,
    private val above: Int = 0,
    val kind: FontKind = FontKind.PIXEL,
) {
    /** True for fonts that only have digits (and a few signs): letters fall back to a box. */
    val digitsOnly: Boolean get() = 'A' !in glyphs && 'a' !in glyphs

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
                row.forEachIndexed { dx, px ->
                    if (px == '#') target.plotMax(cursor + dx, y - above + dy, value)
                    else if (px in '1'..'9') target.plotMax(cursor + dx, y - above + dy, value * (px - '0') / 10)
                }
            }
            cursor += rows.first().length + if (i < text.length - 1) spacing else 0
        }
        return cursor
    }

    /** The same letters reshaped: how the taller, wider, heavier and slanted fonts are made. */
    private fun reshaped(id: String, label: String, height: Int, kind: FontKind = this.kind, above: Int = this.above, shape: (List<String>) -> List<String>) =
        PixelFont(id, height, letterSpacing, glyphs.mapValues { shape(it.value) }, shape(fallback), label, above, kind)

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
            kind = FontKind.DIGITS,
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
            kind = FontKind.DIGITS,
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

        val SERIF: PixelFont by lazy { parse("serif", "Serif", FontKind.SERIF, FontData.SERIF) }
        val SERIF_BOLD: PixelFont by lazy { parse("serif-bold", "Serif bold", FontKind.SERIF, FontData.SERIF_BOLD) }
        val SANS: PixelFont by lazy { parse("sans", "Sans", FontKind.SANS, FontData.SANS) }
        val SANS_BOLD: PixelFont by lazy { parse("sans-bold", "Sans bold", FontKind.SANS, FontData.SANS_BOLD) }
        val MONO: PixelFont by lazy { parse("mono", "Typewriter", FontKind.MONO, FontData.MONO) }

        /** Fonts stored as text: one glyph per line, the character, a space, then its rows separated by `/`. */
        internal fun parse(id: String, label: String, kind: FontKind, data: String, height: Int = 7, above: Int = 2): PixelFont {
            val glyphs = data.lineSequence().filter { it.length > 2 }.associate { it[0] to it.substring(2).split('/') }
            val rows = glyphs.getValue('A').size
            val space = List(rows) { ".".repeat(maxOf(2, height / 3)) }
            return PixelFont(id, height, 1, glyphs + (' ' to space), glyphs['?'] ?: glyphs.getValue('A'), label, above, kind)
        }

        /** Chunky 5 x 5 capitals, like an arcade score: two lines fit. */
        val ARCADE: PixelFont = PixelFont(
            id = "arcade",
            label = "Arcade",
            height = 5,
            letterSpacing = 1,
            fallback = listOf("#####", "#...#", "#...#", "#...#", "#####"),
            glyphs = mapOf(
                'A' to listOf(".###.", "#...#", "#####", "#...#", "#...#"), 'B' to listOf("####.", "#...#", "####.", "#...#", "####."),
                'C' to listOf(".####", "#....", "#....", "#....", ".####"), 'D' to listOf("####.", "#...#", "#...#", "#...#", "####."),
                'E' to listOf("#####", "#....", "####.", "#....", "#####"), 'F' to listOf("#####", "#....", "####.", "#....", "#...."),
                'G' to listOf(".####", "#....", "#..##", "#...#", ".###."), 'H' to listOf("#...#", "#...#", "#####", "#...#", "#...#"),
                'I' to listOf("###", ".#.", ".#.", ".#.", "###"), 'J' to listOf("..###", "...#.", "...#.", "#..#.", ".##.."),
                'K' to listOf("#...#", "#..#.", "###..", "#..#.", "#...#"), 'L' to listOf("#....", "#....", "#....", "#....", "#####"),
                'M' to listOf("#...#", "##.##", "#.#.#", "#...#", "#...#"), 'N' to listOf("#...#", "##..#", "#.#.#", "#..##", "#...#"),
                'O' to listOf(".###.", "#...#", "#...#", "#...#", ".###."), 'P' to listOf("####.", "#...#", "####.", "#....", "#...."),
                'Q' to listOf(".###.", "#...#", "#.#.#", "#..#.", ".##.#"), 'R' to listOf("####.", "#...#", "####.", "#..#.", "#...#"),
                'S' to listOf(".####", "#....", ".###.", "....#", "####."), 'T' to listOf("#####", "..#..", "..#..", "..#..", "..#.."),
                'U' to listOf("#...#", "#...#", "#...#", "#...#", ".###."), 'V' to listOf("#...#", "#...#", ".#.#.", ".#.#.", "..#.."),
                'W' to listOf("#...#", "#...#", "#.#.#", "##.##", "#...#"), 'X' to listOf("#...#", ".#.#.", "..#..", ".#.#.", "#...#"),
                'Y' to listOf("#...#", ".#.#.", "..#..", "..#..", "..#.."), 'Z' to listOf("#####", "...#.", "..#..", ".#...", "#####"),
                '0' to listOf(".###.", "#..##", "#.#.#", "##..#", ".###."), '1' to listOf("..#..", ".##..", "..#..", "..#..", ".###."),
                '2' to listOf("####.", "....#", ".###.", "#....", "#####"), '3' to listOf("####.", "....#", "..##.", "....#", "####."),
                '4' to listOf("#..#.", "#..#.", "#####", "...#.", "...#."), '5' to listOf("#####", "#....", "####.", "....#", "####."),
                '6' to listOf(".###.", "#....", "####.", "#...#", ".###."), '7' to listOf("#####", "....#", "...#.", "..#..", "..#.."),
                '8' to listOf(".###.", "#...#", ".###.", "#...#", ".###."), '9' to listOf(".###.", "#...#", ".####", "....#", ".###."),
                ' ' to listOf("..", "..", "..", "..", ".."), ':' to listOf(".", "#", ".", "#", "."), '.' to listOf(".", ".", ".", ".", "#"),
                '!' to listOf("#", "#", "#", ".", "#"), '\'' to listOf("#", "#", ".", ".", "."), '-' to listOf("...", "...", "###", "...", "..."),
                '?' to listOf("####.", "....#", "..##.", ".....", "..#.."), '+' to listOf(".....", "..#..", ".###.", "..#..", "....."),
                '/' to listOf("....#", "...#.", "..#..", ".#...", "#...."), '%' to listOf("##..#", "##.#.", "..#..", ".#.##", "#..##"),
            ),
        )

        /** Which of the seven segments each character lights: a top, b c right, d bottom, e f left, g middle. */
        private val SEGMENTS: Map<Char, String> = mapOf(
            '0' to "abcdef", '1' to "bc", '2' to "abdeg", '3' to "abcdg", '4' to "bcfg", '5' to "acdfg", '6' to "acdefg",
            '7' to "abc", '8' to "abcdefg", '9' to "abcdfg", 'A' to "abcefg", 'B' to "cdefg", 'C' to "adef", 'D' to "bcdeg",
            'E' to "adefg", 'F' to "aefg", 'G' to "acdef", 'H' to "bcefg", 'I' to "ef", 'J' to "bcde", 'L' to "def", 'N' to "ceg",
            'O' to "cdeg", 'P' to "abefg", 'Q' to "abcfg", 'R' to "eg", 'S' to "acdfg", 'T' to "defg", 'U' to "bcdef", 'Y' to "bcdfg",
            '-' to "g", '_' to "d", ' ' to "",
        )

        /** A seven-segment display [w] wide with [arm] rows per upright; unlit segments at [ghost] tenths (0: dark). */
        private fun segmented(id: String, label: String, w: Int, arm: Int, ghost: Int = 0): PixelFont {
            val off = if (ghost > 0) '0' + ghost else '.'
            fun glyph(lit: String): List<String> {
                fun bar(s: Char) = "." + (if (s in lit) "#" else "$off").repeat(w - 2) + "."
                fun sides(l: Char, r: Char) = (if (l in lit) "#" else "$off") + ".".repeat(w - 2) + (if (r in lit) "#" else "$off")
                return listOf(bar('a')) + List(arm) { sides('f', 'b') } + bar('g') + List(arm) { sides('e', 'c') } + bar('d')
            }
            val glyphs = SEGMENTS.mapValues { glyph(it.value) }.toMutableMap()
            glyphs[':'] = List(arm * 2 + 3) { y -> if (y == arm || y == arm + 2) "#" else "." }
            glyphs['.'] = List(arm * 2 + 3) { y -> if (y == arm * 2 + 2) "#" else "." }
            return PixelFont(id, arm * 2 + 3, 1, glyphs, glyph("adg"), label, kind = FontKind.DIGITS)
        }

        val LCD: PixelFont by lazy { segmented("lcd", "LCD", 4, 2) }
        val LCD_BIG: PixelFont by lazy { segmented("lcd-big", "LCD big", 5, 3) }
        /** The unlit segments show faintly, like a real display. */
        val LCD_GHOST: PixelFont by lazy { segmented("lcd-ghost", "LCD ghost", 5, 3, ghost = 2) }

        private fun List<String>.at(x: Int, y: Int) = getOrNull(y)?.getOrNull(x) == '#'
        private fun List<String>.padded(n: Int): List<String> {
            val w = first().length + 2 * n
            return List(n) { ".".repeat(w) } + map { ".".repeat(n) + it + ".".repeat(n) } + List(n) { ".".repeat(w) }
        }
        private fun List<String>.near(x: Int, y: Int) = (-1..1).any { dx -> (-1..1).any { dy -> at(x + dx, y + dy) } }

        /** Letters with a dim copy dropped one down and right. */
        private fun List<String>.shadowed(): List<String> = List(size + 1) { y ->
            String(CharArray(first().length + 1) { x -> if (at(x, y)) '#' else if (at(x - 1, y - 1)) '3' else '.' })
        }
        /** Letters with a faint halo. */
        private fun List<String>.glowing(): List<String> = padded(1).let { p ->
            p.mapIndexed { y, r -> String(CharArray(r.length) { x -> if (p.at(x, y)) '#' else if (p.near(x, y)) '2' else '.' }) }
        }

        val ARCADE_BOLD: PixelFont by lazy { ARCADE.reshaped("arcade-bold", "Arcade bold", 5) { g -> g.map { r -> String(CharArray(r.length + 1) { i -> if (r.getOrNull(i) == '#' || r.getOrNull(i - 1) == '#') '#' else '.' }) } } }
        val SHADOW: PixelFont by lazy { DOT_5X7.reshaped("shadow", "Shadow", 7, FontKind.DISPLAY) { it.shadowed() } }
        val GLOW: PixelFont by lazy { DOT_5X7.reshaped("glow", "Glow", 7, FontKind.DISPLAY, above = 1) { it.glowing() } }
        val SERIF_SHADOW: PixelFont by lazy { SERIF_BOLD.reshaped("serif-shadow", "Serif shadow", 7, FontKind.DISPLAY) { it.shadowed() } }

        /** The hand-drawn 5 x 8, and leaning. */
        val PIXEL_5X8: PixelFont get() = HandFonts.PIXEL_5X8
        val PIXEL_5X8_ITALIC: PixelFont by lazy { HandFonts.PIXEL_5X8.reshaped("5x8-italic", "Pixel 5x8 italic", 7) { g -> g.mapIndexed { y, r -> val lean = (7 - y).coerceAtLeast(0) / 3; ".".repeat(lean) + r + ".".repeat(2 - lean) } } }

        val ALL: List<PixelFont> by lazy {
            listOf(TINY_3X5, DOT_5X7, PIXEL_5X8, PIXEL_5X8_ITALIC, HandFonts.COMPACT_4X6, ARCADE, ARCADE_BOLD, HEAVY, ITALIC, WIDE, TALL, GIANT) +
                listOf(ROUND_4X5, BOLD_4X5, HandFonts.NARROW_3X7, LCD, LCD_BIG, LCD_GHOST) +
                listOf(SERIF, SERIF_BOLD, SANS, SANS_BOLD, MONO, SHADOW, GLOW, SERIF_SHADOW) +
                TracedFonts.ALL
        }

        fun byId(id: String): PixelFont = ALL.firstOrNull { it.id == id } ?: TINY_3X5
    }
}

/** What a font looks like, for grouping them in Studio. */
enum class FontKind(val label: String) {
    PIXEL("Pixel"), DIGITS("Digits"), SERIF("Serif"), SANS("Sans"), MONO("Mono"), DISPLAY("Display"), SMOOTH("Smooth"),
}
