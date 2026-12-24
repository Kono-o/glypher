package dev.glypher.core.render

import dev.glypher.core.matrix.MatrixSpec
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * How each picture in [PortraitArt] moves. A line is `Name @ms step step…`; a step is one of the
 * picture's drawings (a, b, c…) followed by what is done to it, and optionally how long it stays (`:ms`).
 *
 * `^ v < >` move it by one LED (or `^2`), `|` mirrors, `s` squashes, `t` stretches, `n` and `e` turn it
 * three-quarters and edge-on like a coin, `k`/`j` lean right/left, `r`/`l` turn it 15° right/left (`r2` = 30°),
 * `w`/`z` send a sideways/upward wave through it at phase 0–3, `[ ] { }` move only what is inside the
 * outline (eyes look around), `g1`…`g5` let a glint pass, `*1`…`*3` put sparks around it, `p` shrinks,
 * `u1`…`u4` show only the bottom fifths, `i` inverts, `o` keeps the outline, `d` thins it to dots, `h` lifts the top half.
 */
internal object PortraitMoves {
    class Step(val drawing: Int, val moves: String, val ms: Int)

    fun of(name: String): List<Step>? = table[name]

    private val table: Map<String, List<Step>> by lazy {
        SCRIPT.trim().lines().associate { line ->
            val name = line.substringBefore(" @")
            val words = line.substringAfter(" @").split(' ').filter { it.isNotEmpty() }
            val usual = words[0].toInt()
            name to words.drop(1).map { w -> Step(w[0] - 'a', w.drop(1).substringBefore(':'), w.substringAfter(':', "$usual").toInt()) }
        }
    }

    /** [cells] is the picture on the 13×13 grid, row by row. */
    fun apply(cells: BooleanArray, moves: String): BooleanArray {
        var c = cells
        Regex("""(\D)(\d*)""").findAll(moves).forEach { m -> c = move(c, m.groupValues[1][0], m.groupValues[2].toIntOrNull() ?: 1) }
        return c
    }

    private fun grid(f: (x: Int, y: Int) -> Boolean) = BooleanArray(169) { f(it % 13, it / 13) }
    private operator fun BooleanArray.get(x: Int, y: Int) = x in 0..12 && y in 0..12 && this[y * 13 + x]
    private fun wave(phase: Int, at: Int) = sin(phase * PI / 2 + at * 0.75).roundToInt()

    private fun move(c: BooleanArray, how: Char, n: Int): BooleanArray {
        val rows = (0..12).filter { y -> (0..12).any { c[it, y] } }
        val top = rows.firstOrNull() ?: return c
        val bottom = rows.last()
        val middle = (top + bottom + 1) / 2
        return when (how) {
            '^' -> grid { x, y -> c[x, y + n] }
            'v' -> grid { x, y -> c[x, y - n] }
            '<' -> grid { x, y -> c[x + n, y] }
            '>' -> grid { x, y -> c[x - n, y] }
            '|' -> grid { x, y -> c[12 - x, y] }
            's' -> grid { x, y -> if (y > middle) c[x, y] else c[x, y - n] }
            't' -> grid { x, y -> if (y >= middle) c[x, y] else if (y + n >= middle) c[x, middle] else c[x, y + n] }
            'n' -> grid { x, y -> c[6 + ((x - 6) * 1.5).roundToInt(), y] }
            'e' -> grid { x, y -> abs(x - 6) <= 1 && (c[6 + (x - 6) * 3, y] || c[6 + (x - 6) * 4, y]) }
            'k', 'j' -> grid { x, y ->
                val by = ((bottom - y).toDouble() / (bottom - top).coerceAtLeast(1) * n).roundToInt()
                c[if (how == 'k') x - by else x + by, y]
            }
            'r', 'l' -> {
                val a = n * PI / 12 * if (how == 'r') -1 else 1
                grid { x, y -> c[(6 + (x - 6) * cos(a) - (y - 6) * sin(a)).roundToInt(), (6 + (x - 6) * sin(a) + (y - 6) * cos(a)).roundToInt()] }
            }
            'w' -> grid { x, y -> c[x + wave(n, y), y] }
            'z' -> grid { x, y -> c[x, y + wave(n, x)] }
            '[', ']', '{', '}' -> {
                val dx = when (how) { '[' -> 1; ']' -> -1; else -> 0 }
                val dy = when (how) { '{' -> 1; '}' -> -1; else -> 0 }
                fun inside(x: Int, y: Int) = hypot(x - 6.0, y - 6.0) < 4.3
                grid { x, y -> if (inside(x, y)) inside(x + dx, y + dy) && c[x + dx, y + dy] else c[x, y] }
            }
            'g' -> grid { x, y -> c[x, y] && x + y - (n * 4) !in 0..1 }
            '*' -> grid { x, y -> c[x, y] || (x to y) in SPARKS[(n - 1) % 3] && (-1..1).none { i -> (-1..1).any { j -> c[x + i, y + j] } } }
            'p' -> BooleanArray(169).also { out ->
                // Every lit LED moves inwards, so that thin outlines keep their corners.
                c.forEachIndexed { i, on -> if (on) out[(6 + ((i / 13 - 6) * 0.75).roundToInt()) * 13 + 6 + ((i % 13 - 6) * 0.75).roundToInt()] = true }
            }
            'u' -> grid { x, y -> y > bottom - (bottom - top + 1) * n / 5.0 && c[x, y] }
            'i' -> grid { x, y -> MatrixSpec.isLit(x, y) && !c[x, y] }
            'o' -> grid { x, y -> c[x, y] && !(c[x - 1, y] && c[x + 1, y] && c[x, y - 1] && c[x, y + 1]) }
            'd' -> grid { x, y -> c[x, y] && (x + y) % 2 == 0 }
            'h' -> grid { x, y -> if (y >= middle) c[x, y] else c[x, y + n] && y + n < middle }
            else -> error("No such move: $how")
        }
    }

    private val SPARKS = listOf(
        setOf(2 to 2, 11 to 4, 1 to 8, 9 to 11, 6 to 0, 10 to 1),
        setOf(10 to 2, 1 to 5, 12 to 7, 3 to 11, 4 to 0, 0 to 4),
        setOf(6 to 1, 0 to 7, 11 to 9, 2 to 3, 11 to 3, 6 to 12, 12 to 5),
    )

    private const val SCRIPT = """
Cat @145 a:450 b c d:300 e f e d c b
Cat face @200 a:800 b:130 a:250 ak:260 a aj:260
Dog @105 a:330 b c d e f e d c b a b c b
Puppy @220 a:600 b:140 a ak b aj
Rabbit @160 a:500 b:200 a b as a^ a^:90 as
Bird @110 a b^ a^ b a< b^ a b>
Duck @220 a b a^ b> a> b^
Fish @150 a b c d e f
Whale @115 a:440 b c d e f:180 a
Shark @170 a az1 b> bz2 a az3
Octopus @190 a b as b^ a^ bs
Jellyfish @220 a as b^ b a^ bs
Turtle @260 a b a> b> as b
Snail @320 a b a> b> as b
Snake @170 a aw1 a> aw3 a< as
Frog @150 a:500 b:130 a as:200 a^:90 a^:130 as b
Panda @220 a:700 b:140 a ak a aj
Bear @220 a:600 b:200 as b ak aj
Fox @200 a:700 b:160 a ak a^ aj
Monkey @200 a b a^ b ak aj
Owl @220 a:800 b:160 a[:400 a:160 a]:400 as
Penguin @170 a ak b bk aj bj
Elephant @260 a b as b ak b^
Butterfly @110 a b an b^ a^ b
Bee @90 a b a^ b^ a> b> a b<
Bat @110 a b^ a^ b a b^
Spider @190 a b a^ b^ av bv
Crab @135 a:320 b a c a d e f e d
Dino @180 a b a^ bk a b as
Unicorn @180 a ak a*1 a*2 a*3 aj
Pufferfish @125 a:400 b c d:350 c b
Angelfish @170 a b c b a d
Stingray @180 a b c^ d^ c b
Seahorse @200 a b c d c b
Lobster @130 a b a c a d e d
Squid @150 a b c^ d^ e d
Starfish @190 a b c d c b
Seal @170 a:360 b c d:200 c b
Koala @160 a:450 b c:240 b a d:110
Pig @160 a:460 b c b a d:100
Mouse @150 a:450 b c b a d:120
Chicken @140 a:330 b c d c b
Happy @180 a:900 b:130 a a[:350 a a]:350
Laughing @110 a b a{ b a} b{ a b}
Wink @180 a:700 a[:200 a b:350 b]:200 a{
In love @170 a b a{ b{ a} b
Sad @260 a:800 b a}:500 b} a[ a]
Angry @90 a b a[ b] a{ b a] b[
Surprised @180 a:500 b a{ b{ b:400 a}
Sleepy @380 a b av bv a^ b^
Cool @190 a:800 b ag1:90 ag2:90 ag3:90 ag4:90 b}
Cheeky @170 a b a[ b[ a] b]
Nerd @190 a:700 b a[:300 b a]:300 a{
Dead @260 a b a{ b} a[ a]
Robot @110 a:450 b c d c b a e:100
Alien @220 a:600 b:140 a ak b^ aj
Ninja @190 a:700 b:130 a[:300 a:130 a]:300 a{
Pirate @220 a:600 b:200 ah a ak aj
Ghost @160 a:280 b c^ d^:260 e^ f
Pumpkin @120 a b a{ b ag2 b
Moustache @200 a b a^ b ak aj
Running @85 a b c d e f
Walking @125 a b c d a^ b^
Dancing @190 a b c d a| b| c| d|
Waving @150 a b c b a^ b
Jumping @130 c:260 d:200 e:90 a:200 e^:90 d:140
Yoga @320 a:500 b b^ b^*1 b^*2 b^*3 b
Lifting @110 c:420 d b:260 a a>:70 a:70 a<:70 a:260 b d
Skating @170 a a> b b^:120 b^2:120 bs
Surfing @220 a az1 b b> a^ az3
Cycling @110 a b a^ b ak bk
Kicking @130 a:200 b:220 c:90 d e f:320 f^:160
Superhero @130 a b a^ b^ a> b> av
Family @170 az0 az1 az2 az3 b a
Baby @200 a:700 b:130 a ak b^ aj
Boss @220 a:600 b av bv a ak
Doctor @190 a:500 b a^ b^ ag2:90 ag3:90 ag4:90
Graduate @170 a:400 b ah bh2 ah b
Thumbs up @150 a b a^ b^ a^*1 b*2 a*3
Peace @190 a:500 ak a aj a*1 a*2
Rock on @140 a b ak bk aj bj
Muscle @170 a:300 b b^ b*1 b*2 b*3 a
WhatsApp @95 a:680 b c b a:220 d e d
Instagram @90 a:720 b c d:110 c b a:210 e
Discord @140 a:520 b:320 a c:320 a d:100 e:70 d:90
Telegram @95 a:600 a< b^> c^> d^> e^> a^> a^
Messenger @150 a b a^ bs a{ b}
Signal @170 a b ar1 br1 a^ b
Snapchat @190 a az1 a^ ak aj as
X @110 a b an ae a|n a:400 ag2 ag4
Reddit @190 a:500 ak ah a aj as
Facebook @130 a:600 b an ae an a ag3
YouTube @140 a:400 b a] a b] as
TikTok @110 a b a< b> a^ b^ ak bj
Spotify @140 a a{ b b} a] b[
Gmail @190 a b ah2 bh as a^
Slack @130 a b ar6 br6 ap bp ar1
LinkedIn @150 a:500 b an ae an a^
Twitch @130 a b a{ b{ a^ bs
GitHub @190 a:600 b ak a aj a*1
Photos @120 a:500 b ai:70 a ag2 ag3 ag4
Bank @220 a b ag1 ag2 ag3 ag4
Work @200 a:500 b as b^ a^ ak
Parcel @180 a:400 b as a^ a^ as ak
Food @200 a b a^ b^ ah b
Taxi @110 a b a^ b a> b>
Lambda @130 a:600 b ak aj ag2 ag3
Pi @130 a:600 b ak aj ag2 ag3
Omega @150 a:600 b a^ as ag2 ag3
Sigma @130 a:600 b an ae a|n an
Infinity @110 a b c d a^ c^
Yin yang @110 a ar1 ar2 ar3 ar4 ar5 b br1 br2 br3 br4 br5
Anchor @220 a ak b bk aj bj
Peace sign @110 a:500 an ae an ar1 b
Recycle @130 a b ar6 br6 ar12 br12 ar18 br18
Music note @180 a b a^ bk aj b^
Treble @190 a b ak aj a^ a*1
Hashtag @130 a:500 b ar1 ar2 ag2 ag3
Lucky 777 @110 az0 az1 az2 az3 b:260 a:260 b:260 a:260
100 @130 a b as b^ a*1 a*2 a*3
Spades @140 a:500 an ae a|n b as
Clubs @140 a:500 an ae a|n b as
Heart beat @100 a b a bp:260 b a*1 a*2
Broken heart @260 a:500 b ak bs b a
Arrow heart @180 a b a^ bs a*1 a*2
Star twinkle @130 a b ar1 b a*1 a*2 a*3
Exclamation @110 a b a^ b^ ak aj
Crosshair @130 a ar2 b br1 ap b
Radioactive @140 a ar1 ar2 ar3 b br1
Square @130 a ar1 ar2 b br2 bp b
Triangle @140 a ar2 b bp b ag2
Circle @130 a b bp b a ad
Rhombus @130 a b bp b an ae an
Hexagon @140 a ar1 ap bp b ap
Plus @130 a ar1 ar2 b ar3 a
Cross @130 a ar1 ar2 b ar3 a
Checker @150 a b ai bi ap bp
Cube @170 a an b bn a^ b
Spiral @110 a b ar6 br6 ar12 br12 ar18 br18
Moire @130 a b ak bk aj bj
Wave @110 a b c d a^ c^
Rocket launch @95 a b c^ d^ e^ f^
Balloon @260 a ak b^ b aj a^
Birthday @150 a b a^ b a*1 b*2 a*3
Cheers @180 a:300 b b*1 b*2 a< a
Beer @200 a b ak b^ aj as
Burger @180 a:400 b ah2 ah as b
Ice cream @220 a b as b ak aj
Sushi @130 a:500 an ae an b a]
Banana @130 a:300 ar1 ar2 ar1 b al1 al2 al1
Cherry @220 a ak b bk aj bj
Gift box @130 a:400 ak aj a b:200 b^ b*1 b*2
Game @150 a b a< b> a^ b^
Headphones @180 a b a^ bs ak aj
Book @200 a:500 b az1 bn a an
Laptop @170 a b a[ b] a} b
Money @110 a an ae b a|n a ag2
Diamond @110 a:300 ag1 ag2 ag3 ag4 ag5 b a*1 a*2
Crown @150 a:400 ag2 ag3 b b^ a*1 a*2
Crystal ball @170 a b a] b[ a*1 b*2 a{
Bomb @90 a b a*1 b*2 ak bj a b ai:70
Sword @120 a:400 ag1 ag2 ag3 b b*1 al1 al2
Wizard hat @190 a b ak aj a*1 b*2 a*3
Guitar @140 a b ak b^ aj bs
Football @90 a ar1 ar2 b br1 br2
Basketball @100 a:140 a^ b^ b as:80 b^
Plane @150 a ak b^ a^ aj b
Sailing @240 a ak b bk aj bj
Ferris wheel @160 a ar1 ar2 b br1 br2
Cactus @240 a:500 b ak a aj as
Mushroom @220 a:500 b as a^ ak aj
Lightning @70 a:130 ai b:200 ad b a:200 au3 au1
Saturn @190 a ak b bk aj bj
Campfire @110 a b aw1 bw2 a*1 b*2 aw3
Rain cloud @115 a b c d e f
Dreaming @340 a b c d
Smitten @220 a b c d
Singing @190 a b c d
Thinking @300 a b c d
Shocked @200 a b c d
Crying @170 a b c d
Dizzy @200 a b c d
Fuming @180 a b c d
Sweating @260 a b c d
Smooch @240 a b c d
Giggle @150 a b c d
Bored @380 a b c d
Starstruck @190 a b c d
Yawning @300 a b c d
Sniffles @250 a b c d
Shy @280 a b c d
Listening @210 a b c d
On the phone @190 a b c d
Sunbathing @240 a b c d
Coffee break @260 a b c d
Typing @130 a b c d
Bright idea @260 a b c d
Party time @150 a b c d
Gaming @140 a b c d
Chats @220 a:600 b:140 a c c:120 d:300
Mail @230 a:500 b c a d:300
Calendar @260 a:600 b:140 a c d
Camera @210 a:600 b c:400 d:90 a
Maps @230 a b c b d
Weather @240 a b c d
Shopping @220 a b c d:400 a:500
Alarm @90 a b c a b c a d:700
"""
}
