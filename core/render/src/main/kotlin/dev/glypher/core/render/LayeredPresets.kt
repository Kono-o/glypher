package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.model.EffectKind.*
import dev.glypher.core.model.GeneratorKind
import dev.glypher.core.model.GeneratorKind.CONFETTI
import dev.glypher.core.model.GeneratorKind.WAVEFORM
import dev.glypher.core.model.Keyframe
import dev.glypher.core.model.Layer
import dev.glypher.core.model.Scene
import dev.glypher.core.model.SceneCategory
import dev.glypher.core.model.TextMode.MARQUEE
import dev.glypher.core.model.Transition
import dev.glypher.core.model.WidgetKind
import dev.glypher.core.render.Art.cells
import dev.glypher.core.render.Art.shifted
import dev.glypher.core.render.Kit.anim
import dev.glypher.core.render.Kit.at
import dev.glypher.core.render.Kit.enter
import dev.glypher.core.render.Kit.exit
import dev.glypher.core.render.Kit.flashRing
import dev.glypher.core.render.Kit.fx
import dev.glypher.core.render.Kit.gen
import dev.glypher.core.render.Kit.halo
import dev.glypher.core.render.Kit.icon
import dev.glypher.core.render.Kit.look
import dev.glypher.core.render.Kit.path
import dev.glypher.core.render.Kit.roll
import dev.glypher.core.render.Kit.stroke
import dev.glypher.core.render.Kit.text
import dev.glypher.core.render.Kit.waves
import dev.glypher.core.render.Kit.widget

/**
 * Looks made entirely of editable layers with live effects: more clocks, calls, notifications and
 * connection moments. Tags name the moments a look was made for, so pickers can put it first.
 */
object LayeredPresets {

    // ---- clocks -------------------------------------------------------------------------------

    private val T = SceneCategory.CLOCK
    private const val HH = "{time:HH}"
    private const val MM = "{time:mm}"
    private const val SS = "{time:ss}"
    private fun dial(name: String, vararg p: Pair<String, String>, opacity: Float = 1f) = widget(name, WidgetKind.CLOCK_ANALOG, *p, opacity = opacity)

    private val clocks = listOf(
        // Digits that move like the call timer.
        look("clock.live", "Live", T, "Minutes and seconds rolling like a call timer; the ring is the hour of the day",
            widget("Day ring", WidgetKind.PROGRESS_RING, "value" to "{time:H}", "max" to "24", "dim" to "14", opacity = 0.45f),
            roll("Minutes", MM, 1), roll("Seconds", SS, 7), tags = "rolling"),
        look("clock.flip", "Flip clock", T, "Every digit folds over, like an old departure board", roll("Hours", HH, 1, "4x5", "style" to "flip"), roll("Minutes", MM, 7, "4x5", "style" to "flip"),
            icon("Hinge", cells(0 to 6, 12 to 6), opacity = 0.4f), tags = "rolling"),
        look("clock.slots", "Slot machine", T, "The digits spin and land again every half minute", roll("Hours", HH, 1, "4x5", "spin" to "30000"), roll("Minutes", MM, 7, "4x5", "spin" to "30000"), tags = "rolling"),
        look("clock.drop", "Falling digits", T, "New digits drop in from above", roll("Hours", HH, 1, "4x5", "style" to "drop"), roll("Minutes", MM, 7, "4x5", "style" to "drop"),
            gen("Drizzle", GeneratorKind.RAIN, "periodMs" to 3200, "count" to 7, opacity = 0.16f), tags = "rolling"),
        look("clock.dust", "Dust", T, "Digits crumble and re-form", roll("Hours", HH, 1, "4x5", "style" to "dissolve"), roll("Minutes", MM, 7, "4x5", "style" to "dissolve"),
            gen("Dust", GeneratorKind.SPARKLE, "density" to 0.05, "fadeMs" to 1800, opacity = 0.25f), tags = "rolling"),
        look("clock.acts", "Three acts", T, "Hours, minutes, seconds, each taking the whole stage",
            roll("Hours", HH, 3, "5x7").at(0, 2000).enter(Transition.PUSH_UP).exit(Transition.PUSH_UP), roll("Minutes", MM, 3, "5x7").at(2000, 4000).enter(Transition.PUSH_UP).exit(Transition.PUSH_UP),
            roll("Seconds", SS, 3, "5x7").at(4000, 7000).enter(Transition.PUSH_UP).exit(Transition.PUSH_UP), len = 7000, tags = "rolling scrolling"),
        look("clock.countup", "Big seconds", T, "Huge seconds rolling over inside the minute", widget("Minute", WidgetKind.CLOCK_ARCS, "part" to "minute", opacity = 0.5f), roll("Seconds", SS, 3, "5x7"), tags = "rolling"),
        // Analog.
        look("clock.sweep", "Sweeping hand", T, "Analog, with a second hand that never ticks", dial("Dial", "seconds" to "sweep"), tags = "analog"),
        look("clock.railway", "Station clock", T, "All sixty marks and a ticking second hand", dial("Dial", "seconds" to "hand", "ticks" to "60"), tags = "analog"),
        look("clock.quarter", "Quarters", T, "Four marks, two hands, nothing else", dial("Dial", "seconds" to "false", "ticks" to "4"), tags = "analog"),
        look("clock.dots", "Two dots", T, "The hands are just soft dots on the dial", dial("Dial", "hands" to "dots", "ticks" to "4"), tags = "analog"),
        look("clock.sector", "Slices", T, "Hours and minutes as filling slices", dial("Dial", "hands" to "sector", "ticks" to "none", "seconds" to "true"), tags = "analog"),
        look("clock.arcs", "Arcs", T, "Minutes round the rim, hours inside", widget("Clock", WidgetKind.CLOCK_ARCS), tags = "analog"),
        look("clock.orbits", "Planets", T, "The hour and the minute orbiting a small sun", widget("Clock", WidgetKind.CLOCK_ORBIT), tags = "analog"),
        look("clock.lighthouse", "Lighthouse", T, "Plain hands under a slow sweeping beam", gen("Beam", GeneratorKind.SPIN, "periodMs" to 6000, "trail" to 1.8, opacity = 0.2f), dial("Dial", "seconds" to "false"), tags = "analog"),
        // Hybrids.
        look("clock.core", "Digital core", T, "The hour in digits, the minute as a dot going round it", dial("Minute", "hands" to "dots", "part" to "minute"), dial("Marks", "ticks" to "12", "part" to "ticks", opacity = 0.6f),
            halo(box(3, 4, 9, 8)), roll("Hour", HH, 4, "3x5"), tags = "hybrid"),
        look("clock.halo", "Halo", T, "Rolling hour inside a minute arc, with a comet for the seconds", widget("Minutes", WidgetKind.CLOCK_ARCS, "part" to "minute", opacity = 0.7f), gen("Comet", GeneratorKind.ORBIT, "periodMs" to 60_000, "tail" to 3),
            roll("Hour", HH, 4, "4x5"), tags = "hybrid"),
        look("clock.swap", "Analog / digital", T, "Six seconds of hands, four of digits", dial("Dial", "seconds" to "true").at(0, 6000).enter(Transition.IRIS).exit(Transition.DISSOLVE),
            widget("Digits", WidgetKind.CLOCK_STACKED).at(6000, 10_000).enter(Transition.DISSOLVE).exit(Transition.IRIS), len = 10_000, tags = "hybrid"),
        look("clock.hourdigits", "Hour hand + minutes", T, "One hand for the hour, digits for the minutes", dial("Hour", "part" to "hour", "ticks" to "12"), dial("Marks", "part" to "ticks"), halo(box(3, 6, 9, 10)), roll("Minutes", MM, 6, "3x5"), tags = "hybrid"),
        look("clock.binary", "Binary", T, "Hours and minutes in columns of bits", widget("Clock", WidgetKind.CLOCK_BINARY), tags = "hybrid"),
        look("clock.voice", "Waveform clock", T, "The time over a quiet, talking waveform", gen("Waveform", WAVEFORM, "speed" to 4, opacity = 0.22f), widget("Digits", WidgetKind.CLOCK_STACKED), tags = "hybrid waveform"),
        look("clock.plasma", "Plasma clock", T, "Digits floating on slow blobs of light", gen("Plasma", GeneratorKind.PLASMA, "periodMs" to 12_000, opacity = 0.2f), widget("Digits", WidgetKind.CLOCK_STACKED)),
        look("clock.night", "Bedside", T, "Very dim, for dark rooms", widget("Digits", WidgetKind.CLOCK_STACKED, opacity = 0.18f)),
        // Scrolling.
        look("clock.glide", "Glide", T, "The time glides in, rests, and glides on", text("Time", "{time:HH:mm}", 3, MARQUEE, "5x7", 14f, hold = 1600, smooth = true), tags = "scrolling"),
        look("clock.lanes", "Two lanes", T, "Time above, date below, at different speeds", text("Time", "{time:HH:mm}", 1, MARQUEE, speed = 7f, smooth = true), text("Date", "{time:EEE d MMM}", 7, MARQUEE, speed = 11f, smooth = true), tags = "scrolling"),
        look("clock.surf", "Surf", T, "The time riding a wave", text("Time", "{time:HH:mm}", 3, MARQUEE, "5x7", 9f).fx(BOB, 0.4f, 2400), gen("Sea", GeneratorKind.AURORA, "periodMs" to 5000, opacity = 0.14f), tags = "scrolling"),
        look("clock.anchor", "Hour and ticker", T, "The hour stays put; minutes and day run underneath", roll("Hour", HH, 1), text("Ticker", ":{time:mm}  {time:EEEE}", 7, MARQUEE, speed = 10f, smooth = true), tags = "scrolling hybrid"),
        look("clock.ring.ticker", "Orbiting ticker", T, "Time scrolling inside a seconds comet", gen("Comet", GeneratorKind.ORBIT, "periodMs" to 60_000, "tail" to 6, opacity = 0.7f), text("Time", "{time:HH:mm}", 4, MARQUEE, speed = 8f, hold = 1200, smooth = true), tags = "scrolling hybrid"),
    )

    private fun box(x0: Int, y0: Int, x1: Int, y1: Int): Frame = cells(*(y0..y1).flatMap { y -> (x0..x1).map { it to y } }.toTypedArray())

    // ---- calls --------------------------------------------------------------------------------

    private const val CALLER = "{call.name:CALL}"
    private val R = SceneCategory.CALL
    private val L = SceneCategory.IN_CALL
    private val phone = Icons.PHONE
    private fun signal(opacity: Float = 1f) = waves("Waves", 6.0, 6.0, 45.0, listOf(2.2, 4.2, 6.2), spread = 40.0, opacity = opacity)
    private fun swap(a: Layer, b: Layer) = arrayOf(a, b)

    private val calls = listOf(
        look("call.phone", "Ringing", R, "A phone shaking with sound waves coming off it", icon("Phone", phone).fx(SHAKE, 0.1f, 1100), signal(), tags = "phone"),
        look("call.phone.name", "Who's calling", R, "The phone rings, then the name slides through", *swap(
            icon("Phone", phone).at(0, 1800).fx(SHAKE, 0.1f, 600).exit(Transition.PUSH_LEFT), text("Caller", CALLER, 4, MARQUEE, speed = 13f).at(1800, 6000).exit(Transition.FADE)), len = 6000, tags = "phone"),
        look("call.phone.ripple", "Phone in water", R, "Ripples running out from under the phone", gen("Ripples", GeneratorKind.RIPPLE, "periodMs" to 1100, "rings" to 2, opacity = 0.5f), halo(phone), icon("Phone", phone)),
        look("call.phone.swing", "Swinging phone", R, "A phone swinging on its hook", icon("Phone", phone).fx(SWING, 0.45f, 700), gen("Ring", GeneratorKind.HEARTBEAT, "periodMs" to 1400, "ring" to 1, opacity = 0.6f)),
        look("call.phone.outline", "Neon sign", R, "An outlined phone flickering like neon", icon("Phone", Icons.PHONE_OUTLINE).fx(GLOW, 0.2f).fx(STROBE, 0.5f, 1600)),
        look("call.phone.echo", "Echo", R, "A phone bouncing with ghosts behind it", icon("Phone", phone).fx(BOB, 0.5f, 900).fx(ECHO, 0.5f, 900)),
        look("call.phone.chase", "Hotline", R, "The phone inside a racing ring", gen("Ring", GeneratorKind.CHASE, "periodMs" to 1200, "segments" to 4, "duty" to 0.4, "dim" to 0), icon("Phone", phone).fx(PULSE, 0.6f, 600)),
        look("call.waveform", "Voice over", R, "The caller's name across a live waveform", gen("Waveform", WAVEFORM, "speed" to 9, opacity = 0.35f), text("Caller", CALLER, 4, MARQUEE, speed = 12f), tags = "waveform"),
        look("call.spotlight", "Spotlight", R, "A light roaming over the caller's name", gen("Haze", GeneratorKind.PLASMA, "periodMs" to 5000, opacity = 0.35f).fx(SPOTLIGHT, 1f, 2200), text("Caller", CALLER, 3, MARQUEE, "5x7", 14f)),
        // Connected.
        look("incall.phone", "Phone waves", L, "A phone with sound waves leaving it", icon("Phone", phone), signal(), tags = "phone waveform"),
        look("incall.waveform", "Waveform", L, "A voice running across the matrix", gen("Voice", WAVEFORM, "speed" to 8), tags = "waveform"),
        look("incall.bars", "Talking bars", L, "Seven bars moving like someone talking", gen("Voice", WAVEFORM, "speed" to 5, "gap" to 1), tags = "waveform"),
        look("incall.timer.wave", "Timer on a wave", L, "Call length over a soft waveform", gen("Voice", WAVEFORM, "speed" to 6, opacity = 0.28f), widget("Timer", WidgetKind.TIMER), tags = "timer waveform"),
        look("incall.timer.flip", "Flip timer", L, "Call length on folding digits", widget("Timer", WidgetKind.TIMER, "style" to "flip"), tags = "timer"),
        look("incall.phone.timer", "Phone, then time", L, "Alternates between the phone and how long you've talked", icon("Phone", phone).at(0, 3000).enter(Transition.FLIP).exit(Transition.FLIP), signal().at(0, 3000).enter(Transition.FADE).exit(Transition.FADE),
            widget("Timer", WidgetKind.TIMER).copy(freeRun = true).at(3000, 9000).enter(Transition.FLIP).exit(Transition.FLIP), len = 9000, tags = "timer phone"),
        look("incall.voices", "Conversation", L, "Two voices taking turns, top and bottom", gen("You", WAVEFORM, "speed" to 6, "amp" to 0.5).copy(transform = dev.glypher.core.model.Transform(offsetY = -3)).fx(PULSE, 0.85f, 5200),
            gen("Them", WAVEFORM, "speed" to 6, "amp" to 0.5, seed = 4).copy(transform = dev.glypher.core.model.Transform(offsetY = 3)), tags = "waveform"),
        // Over.
        look("ended.hangup", "Hung up", SceneCategory.DISCONNECTED, "The phone drops onto its cradle", icon("Phone", phone).at(0, 500).exit(Transition.FLIP, 240), icon("Receiver", Icons.PHONE_DOWN).at(500, 1500).enter(Transition.BOUNCE, 420).exit(Transition.FADE, 270), len = 1500, tags = "ended"),
        look("ended.flatline", "Line goes quiet", SceneCategory.DISCONNECTED, "The waveform settles into a flat line", gen("Voice", WAVEFORM, "speed" to 9).at(0, 900).exit(Transition.WAVEFORM, 500), icon("Line", box(0, 6, 12, 6)).at(700, 1700).enter(Transition.FADE, 250).exit(Transition.SPLIT, 420), len = 1700, tags = "ended waveform"),
        look("ended.melt", "Melt away", SceneCategory.DISCONNECTED, "The phone drips off the matrix", icon("Phone", phone).exit(Transition.MELT, 800), len = 1400, tags = "ended"),
        look("missed.arrow", "Missed", SceneCategory.ALERT, "A phone with a cross where the call should be", icon("Phone", phone).enter(Transition.FADE, 150).exit(Transition.FADE), icon("Cross", cells(8 to 1, 10 to 1, 9 to 2, 8 to 3, 10 to 3)).at(250, 1900).fx(BLINK, 0.8f, 420).exit(Transition.FADE), len = 1900, tags = "missed"),
        look("missed.shake", "You missed one", SceneCategory.ALERT, "The phone shakes its head and sinks", icon("Phone", phone).fx(SHAKE, 0.4f, 900).exit(Transition.PUSH_DOWN, 500), len = 1600, tags = "missed"),
        look("missed.return", "Call back?", SceneCategory.ALERT, "A phone, then an arrow pointing back", icon("Phone", phone).at(0, 900).exit(Transition.PUSH_LEFT), icon("Back", Icons.RETURN).at(900, 2000).enter(Transition.PUSH_LEFT).exit(Transition.FADE), len = 2000, tags = "missed"),
    )

    // ---- notifications ------------------------------------------------------------------------

    private val N = SceneCategory.NOTIFICATION
    private fun note(id: String, name: String, about: String, len: Long, vararg layers: Layer, tags: String = "") = look("notification.$id", name, N, about, *layers, len = len, tags = tags)
    private val notifications = listOf(
        note("bell.waves", "Loud bell", "A bell throwing sound to both sides", 1500, icon("Bell", Art.BELL).fx(WOBBLE, 0.25f, 260), waves("Left", 6.0, 5.0, 180.0, listOf(5.0, 6.2), 34.0, 160, 180), waves("Right", 6.0, 5.0, 0.0, listOf(5.0, 6.2), 34.0, 160, 180), tags = "waveform"),
        note("waveform", "Voice blip", "A short burst of speech", 1300, gen("Voice", WAVEFORM, "speed" to 12, seed = 3).enter(Transition.SPLIT, 300).exit(Transition.SPLIT, 350), tags = "waveform"),
        note("shock", "Shockwave", "A flash, then a wave runs out", 1000, icon("Core", cells(6 to 6, 5 to 6, 7 to 6, 6 to 5, 6 to 7)).at(0, 260).exit(Transition.FADE, 160), gen("Wave", GeneratorKind.RIPPLE, "periodMs" to 800, "width" to 1.8).at(120, 920)),
        note("chat", "Chat bubble", "A bubble pops up and wobbles", 1400, icon("Bubble", Icons.CHAT).enter(Transition.BOUNCE, 420).fx(WOBBLE, 0.25f, 500).exit(Transition.DISSOLVE, 280), tags = "chat"),
        note("mention", "Mention", "An @ spinning into place", 1400, icon("At", Icons.AT).enter(Transition.VORTEX, 450).exit(Transition.FADE), tags = "chat"),
        note("letter", "Letter flip", "An envelope turns over to face you", 1400, icon("Envelope", Icons.MAIL).enter(Transition.FLIP, 450).fx(SHIMMER, 0.6f, 900).exit(Transition.FLIP, 300), tags = "mail"),
        note("confetti", "Confetti", "A handful of confetti", 1600, gen("Confetti", CONFETTI, "periodMs" to 1500, "count" to 22).enter(Transition.WIPE_DOWN, 300).exit(Transition.DISSOLVE, 500)),
        note("spiral", "Whirl", "Two arms of light spin up and out", 1100, gen("Spiral", GeneratorKind.SPIRAL, "periodMs" to 900, "arms" to 2).enter(Transition.IRIS, 300).exit(Transition.IRIS, 400)),
        note("glitch", "Glitch", "The bell tears itself apart", 1200, icon("Bell", Art.BELL).fx(GLITCH, 0.9f).enter(Transition.GLITCH, 250).exit(Transition.GLITCH, 350)),
        note("knock", "Knock knock", "Two thumps from the middle", 900, gen("One", GeneratorKind.PULSAR, "periodMs" to 400, "count" to 26).at(0, 300).exit(Transition.FADE, 160), gen("Two", GeneratorKind.PULSAR, "periodMs" to 400, "count" to 26).at(400, 800).exit(Transition.FADE, 260)),
        note("sweep", "Light sweep", "One band of light crosses the matrix", 800, icon("Band", Art.disc(230)).fx(SHIMMER, 1f, 800)),
        note("drops", "Drops", "Rain, for about a second", 1200, gen("Rain", GeneratorKind.RAIN, "periodMs" to 800, "count" to 16).enter(Transition.RAINFALL, 300).exit(Transition.RAINFALL, 400)),
        note("checker", "Checkers", "Squares blink into place and out", 900, icon("Board", Frame.of(IntArray(169) { if (dev.glypher.core.matrix.MatrixSpec.isLit(it) && (it % 13 / 3 + it / 13 / 3) % 2 == 0) 210 else 0 })).enter(Transition.CHECKER, 350).exit(Transition.CHECKER, 350)),
        note("invader", "Invader", "A visitor scuttles through", 1500, icon("Invader", Icons.INVADER).path(Keyframe(0, -13, 0), Keyframe(500, 0, 0), Keyframe(950, 0, 0), Keyframe(1450, 13, 0)).fx(BOB, 0.25f, 300)),
        note("cat", "Cat", "A cat peeks over the edge", 1700, icon("Cat", Icons.CAT).enter(Transition.PUSH_UP, 450).exit(Transition.PUSH_DOWN, 350)),
        note("atom", "Atom", "Electrons whip round once", 1200, gen("Atom", GeneratorKind.ATOM, "periodMs" to 900).enter(Transition.ZOOM, 300).exit(Transition.FADE, 300)),
        note("star", "Shooting star", "A star bursts and twinkles out", 1300, icon("Star", Icons.STAR).enter(Transition.STARBURST, 400).fx(TWINKLE, 0.8f, 600).exit(Transition.STARDUST, 400)),
    )

    // ---- earphones ----------------------------------------------------------------------------

    private val ON = SceneCategory.CONNECTED
    private val OFF = SceneCategory.DISCONNECTED
    private val FAIL = SceneCategory.FAILURE
    private val ALERT = SceneCategory.ALERT
    private val OK = SceneCategory.SUCCESS
    private val budL = cells(*Icons.EARBUDS.let { f -> (0 until 169).filter { f[it] > 0 && it % 13 < 6 }.map { it % 13 to it / 13 } }.toTypedArray())
    private val budR = cells(*Icons.EARBUDS.let { f -> (0 until 169).filter { f[it] > 0 && it % 13 > 6 }.map { it % 13 to it / 13 } }.toTypedArray())
    private val earphones = listOf(
        look("earphones.in", "Buds in", ON, "Both buds drop in, left then right", icon("Left bud", budL).enter(Transition.BOUNCE, 450).exit(Transition.FADE), icon("Right bud", budR).at(180, 1700).enter(Transition.BOUNCE, 450).exit(Transition.FADE), flashRing(620), len = 1700, tags = "earphones"),
        look("earphones.sound", "Sound on", ON, "A bud with music pouring out of it", icon("Bud", Icons.EARBUD.shifted(-3, 0)).enter(Transition.PUSH_UP, 300).exit(Transition.FADE), waves("Sound", 4.0, 4.0, 0.0, listOf(4.2, 6.0, 7.8), 42.0, 180, 260).at(300, 1900).exit(Transition.FADE), len = 1900, tags = "earphones waveform"),
        look("earphones.case", "Open the case", ON, "The lid flips up and the buds look out", icon("Closed", Icons.BUD_CASE).at(0, 420), icon("Open", Icons.BUD_CASE_OPEN).at(420, 1800).exit(Transition.FADE), flashRing(420), len = 1800, tags = "earphones"),
        look("earphones.wave", "Headphones, live", ON, "Headphones with a waveform between the cups", icon("Headphones", Art.HEADPHONES).enter(Transition.BOUNCE, 420).exit(Transition.FADE), gen("Voice", WAVEFORM, "speed" to 9, "amp" to 0.45).at(400, 2000).exit(Transition.SPLIT),
            len = 2000, tags = "earphones waveform"),
        look("earphones.eq", "Warm-up", ON, "The buds fade in, then the bars jump", icon("Buds", Icons.EARBUDS).at(0, 900).enter(Transition.FADE).exit(Transition.BLINDS), gen("Bars", GeneratorKind.EQUALIZER, "bars" to 6, "gap" to 1, "speed" to 2).at(800, 2000).enter(Transition.WIPE_UP).exit(Transition.WIPE_DOWN), len = 2000, tags = "earphones"),
        look("earphones.out", "Buds out", OFF, "Both buds fall away, one after the other", icon("Left bud", budL).at(0, 1000).exit(Transition.PUSH_DOWN, 400), icon("Right bud", budR).at(0, 1250).exit(Transition.PUSH_DOWN, 400), len = 1350, tags = "earphones"),
        look("earphones.away", "Back in the case", OFF, "The lid comes down", icon("Open", Icons.BUD_CASE_OPEN).at(0, 600), icon("Closed", Icons.BUD_CASE).at(600, 1500).exit(Transition.FADE, 400), len = 1500, tags = "earphones"),
        look("earphones.quiet", "Fade to silence", OFF, "The waveform dies down to nothing", gen("Voice", WAVEFORM, "speed" to 7).fx(EVAPORATE, 1f, 2800).exit(Transition.WAVEFORM, 700), len = 1400, tags = "earphones waveform"),
        look("earphones.dust", "Dissolve", OFF, "Headphones turning to dust", icon("Headphones", Art.HEADPHONES).exit(Transition.STARDUST, 800), len = 1400, tags = "earphones"),
    )

    // ---- unlocked -----------------------------------------------------------------------------

    private val shackle = cells(*Art.LOCK.let { f -> (0 until 65).filter { f[it] > 0 }.map { it % 13 to it / 13 } }.toTypedArray())
    private val body = cells(*Art.LOCK.let { f -> (65 until 169).filter { f[it] > 0 }.map { it % 13 to it / 13 } }.toTypedArray())
    private val unlocks = listOf(
        look("unlock.spring", "Springs open", OK, "The shackle jumps and the ring flashes", icon("Body", body).exit(Transition.FADE), icon("Shackle", shackle).path(Keyframe(0), Keyframe(250), Keyframe(380, 3, -1)).copy(loop = false).exit(Transition.FADE), flashRing(340), len = 1200, tags = "unlock"),
        look("unlock.key", "Turn of a key", OK, "A key goes in and turns", icon("Key", Icons.KEY).at(0, 800).enter(Transition.PUSH_UP, 300).exit(Transition.FLIP, 260), icon("Open", Art.LOCK_OPEN).at(800, 1600).enter(Transition.FLIP, 220).exit(Transition.FADE), len = 1600, tags = "unlock"),
        look("unlock.print", "Fingerprint", OK, "A print scans, then you're in", icon("Print", Icons.FINGERPRINT).at(0, 900).enter(Transition.WIPE_DOWN, 500).exit(Transition.IRIS, 250), stroke("Tick", Art.CHECK_PATH).at(850, 1700).exit(Transition.FADE), flashRing(1100), len = 1700, tags = "unlock"),
        look("unlock.iris", "Open wide", OK, "The whole matrix opens from the middle", icon("Light", Art.disc(170)).enter(Transition.IRIS, 380).exit(Transition.IRIS, 380), len = 850, tags = "unlock"),
        look("unlock.curtain", "Curtain up", OK, "Curtains part on a burst of sparks", gen("Sparks", GeneratorKind.SPARKLE, "density" to 0.35, "fadeMs" to 300).enter(Transition.CURTAIN, 450).exit(Transition.CURTAIN, 450), len = 1300, tags = "unlock"),
        look("unlock.hello", "Hi there", OK, "A quick hello", text("Hi", "HI", 3, font = "5x7").enter(Transition.BOUNCE, 420).exit(Transition.PUSH_UP, 300), len = 1200, tags = "unlock"),
        look("unlock.wave", "Voice recognised", OK, "A waveform opens and closes", gen("Voice", WAVEFORM, "speed" to 14, seed = 6).enter(Transition.WAVEFORM, 300).exit(Transition.WAVEFORM, 400), len = 1000, tags = "unlock waveform"),
        look("unlock.door", "Front door", OK, "A door, opening into light", icon("Door", Icons.DOOR).at(0, 650), icon("Light", box(3, 1, 9, 10)).at(350, 1200).enter(Transition.PUSH_RIGHT, 420).exit(Transition.STARBURST, 400), len = 1200, tags = "unlock"),
        look("unlock.warp", "Dive in", OK, "Stars rush past as you go in", gen("Stars", GeneratorKind.WARP, "periodMs" to 600, "count" to 30).enter(Transition.ZOOM, 250).exit(Transition.FADE, 350), len = 900, tags = "unlock"),
    )

    // ---- Wi-Fi --------------------------------------------------------------------------------

    private val wifi = listOf(
        look("wifi.bounce", "Wi-Fi lands", ON, "The fan drops in and glows", icon("Wi-Fi", Art.WIFI).enter(Transition.BOUNCE, 450).fx(RADIATE, 0.6f, 700).exit(Transition.FADE), len = 1600, tags = "wifi"),
        look("wifi.bars", "Full bars", ON, "Signal bars climbing to the top", icon("Bars", Icons.BARS).enter(Transition.WIPE_UP, 650).fx(SHIMMER, 0.5f, 900).exit(Transition.FADE), len = 1600, tags = "wifi"),
        look("wifi.globe", "Online", ON, "The world spins into view", icon("Globe", Icons.GLOBE).enter(Transition.FLIP, 500).exit(Transition.ZOOM, 350), gen("Orbit", GeneratorKind.ORBIT, "periodMs" to 900, "tail" to 8), len = 1700, tags = "wifi"),
        look("wifi.check", "You're on", ON, "Wi-Fi turns over into a tick", icon("Wi-Fi", Art.WIFI).at(0, 800).enter(Transition.WIPE_UP, 400).exit(Transition.FLIP, 240), icon("Tick", Art.CHECK).at(800, 1600).enter(Transition.FLIP, 240).exit(Transition.FADE), len = 1600, tags = "wifi"),
        look("wifi.glitch", "Static", OFF, "The signal breaks up and vanishes", icon("Wi-Fi", Art.WIFI).fx(GLITCH, 1f).exit(Transition.GLITCH, 600), len = 1300, tags = "wifi"),
        look("wifi.melt", "Signal drips", OFF, "The fan melts down the matrix", icon("Wi-Fi", Art.WIFI).exit(Transition.MELT, 800), len = 1400, tags = "wifi"),
        look("wifi.barsdown", "Bars gone", OFF, "Bars drop to zero", icon("Bars", Icons.BARS).exit(Transition.WIPE_DOWN, 800), icon("Shadow", Icons.BARS, opacity = 0.1f).exit(Transition.FADE), len = 1500, tags = "wifi"),
        look("wifi.denied", "Wrong password", FAIL, "Wi-Fi shakes its head under a lock", icon("Wi-Fi", Art.WIFI).at(0, 800).fx(SHAKE, 0.4f, 800), icon("Lock", Art.LOCK).at(800, 1900).enter(Transition.BOUNCE, 350).exit(Transition.FADE), len = 1900, tags = "wifi"),
        look("wifi.nothing", "No signal", FAIL, "The arcs wink out one by one under a !", icon("Wi-Fi", Art.WIFI, opacity = 0.35f).at(0, 800).exit(Transition.PIXELATE, 500), icon("Mark", Art.EXCLAIM).at(800, 1800).fx(BLINK, 0.8f, 400).exit(Transition.FADE), len = 1800, tags = "wifi"),
        look("wifi.search", "Sweeping the air", SceneCategory.SEARCHING, "Waves running up through the fan", icon("Wi-Fi", Art.WIFI).fx(RADIATE, 0.95f, 1100), tags = "wifi"),
        look("wifi.globe.search", "Looking for the net", SceneCategory.SEARCHING, "A globe under a circling light", icon("Globe", Icons.GLOBE, opacity = 0.75f).fx(SPOTLIGHT, 0.9f, 1800), gen("Comet", GeneratorKind.ORBIT, "periodMs" to 1400, "tail" to 6), tags = "wifi"),
    )

    // ---- Bluetooth ----------------------------------------------------------------------------

    private val rune = Art.BLUETOOTH
    private fun sides(opacity: Float = 1f) = arrayOf(waves("Left waves", 6.0, 6.0, 180.0, listOf(3.6, 5.2), 38.0, 200, 300, opacity), waves("Right waves", 6.0, 6.0, 0.0, listOf(3.6, 5.2), 38.0, 200, 300, opacity))
    private val bluetooth = listOf(
        look("bluetooth.waves", "Blue waves", ON, "The rune sends waves both ways", icon("Rune", rune).enter(Transition.FADE, 200).exit(Transition.FADE), *sides().map { it.at(200, 1700).exit(Transition.FADE) }.toTypedArray(), len = 1700, tags = "bluetooth waveform"),
        look("bluetooth.flip", "Coin flip", ON, "The rune flips into view", icon("Rune", rune).enter(Transition.FLIP, 500).fx(GLOW, 0.5f).exit(Transition.FLIP, 350), flashRing(480), len = 1500, tags = "bluetooth"),
        look("bluetooth.chain", "Linked up", ON, "Two links close", icon("Chain", Icons.CHAIN.shifted(1, 0)).enter(Transition.SPLIT, 450).fx(SHIMMER, 0.6f, 800).exit(Transition.FADE), len = 1500, tags = "bluetooth"),
        look("bluetooth.shock", "Contact", ON, "Sparks fly and the rune is there", gen("Sparks", GeneratorKind.BURST, "periodMs" to 600, "spokes" to 12).at(0, 560), halo(rune).at(260, 1500), icon("Rune", rune).at(260, 1500).enter(Transition.STARBURST, 300).exit(Transition.FADE), len = 1500, tags = "bluetooth"),
        look("bluetooth.glitch", "Dropped out", OFF, "The rune breaks up", icon("Rune", rune).fx(GLITCH, 0.8f).exit(Transition.GLITCH, 500), len = 1200, tags = "bluetooth"),
        look("bluetooth.sink", "Sinks away", OFF, "The rune drops off the bottom", icon("Rune", rune).exit(Transition.PUSH_DOWN, 450), len = 1100, tags = "bluetooth"),
        look("bluetooth.pixels", "Out of range", OFF, "The rune gets blockier until it's gone", icon("Rune", rune).fx(PULSE, 0.4f, 600).exit(Transition.PIXELATE, 800), len = 1500, tags = "bluetooth"),
        look("bluetooth.pairing", "Shaking hands", SceneCategory.SEARCHING, "The rune with waves going out to both sides", icon("Rune", rune), *sides(0.9f), tags = "bluetooth waveform"),
        look("bluetooth.atom", "Bonding", SceneCategory.SEARCHING, "Electrons circling the rune", gen("Electrons", GeneratorKind.ATOM, "periodMs" to 1900, opacity = 0.45f), halo(rune), icon("Rune", rune), tags = "bluetooth"),
        look("bluetooth.paired.star", "Friends now", OK, "The rune, a burst, a smile", icon("Rune", rune).at(0, 800).enter(Transition.BOUNCE, 400).exit(Transition.STARBURST, 300), icon("Smile", Icons.SMILE).at(800, 1900).enter(Transition.STARBURST, 350).exit(Transition.FADE), len = 1900, tags = "bluetooth paired"),
        look("bluetooth.no", "Not paired", FAIL, "The rune, crossed out", icon("Rune", rune, opacity = 0.5f).exit(Transition.FADE), stroke("Slash", (2..10).map { it to 12 - it }).at(300, 1700).exit(Transition.FADE).fx(SHAKE, 0.2f, 1400), len = 1700, tags = "bluetooth"),
    )

    // ---- battery and charger --------------------------------------------------------------------

    private const val LEVEL = "{battery.level}"
    private val B = SceneCategory.CHARGING
    private fun level(small: Boolean = true) = CreativePresets.number(LEVEL, small)
    private val battery = listOf(
        look("charging.waveform", "Live wire", B, "Current humming behind your level", gen("Current", WAVEFORM, "speed" to 10, "amp" to 0.8, opacity = 0.4f), *level(), tags = "waveform"),
        look("charging.plasma", "Plasma", B, "Hot blobs rolling behind the level", gen("Plasma", GeneratorKind.PLASMA, "periodMs" to 5200, opacity = 0.5f), *level()),
        look("charging.atom", "Atomic", B, "Electrons circling the number", gen("Electrons", GeneratorKind.ATOM, "periodMs" to 2200, opacity = 0.6f), *level()),
        look("charging.spiral", "Turbine", B, "A turbine turning behind the level", gen("Turbine", GeneratorKind.SPIRAL, "periodMs" to 2800, "arms" to 3, opacity = 0.4f), *level()),
        look("charging.snake", "Snake", B, "A snake guarding your level", gen("Snake", GeneratorKind.SNAKE, "periodMs" to 7000, "tail" to 10, opacity = 0.7f), *level()),
        look("charging.bolt.swap", "Bolt / level", B, "A bolt zaps over into your level and back", icon("Bolt", Icons.BOLT).at(0, 1200).enter(Transition.ZAP).exit(Transition.ZAP).fx(TWINKLE, 0.5f, 500),
            widget("Number", WidgetKind.BIG_VALUE, "value" to LEVEL).at(1200, 5000).enter(Transition.ZAP).exit(Transition.ZAP), widget("Ring", WidgetKind.PROGRESS_RING, "value" to LEVEL, "dim" to "16", opacity = 0.4f), len = 5000),
        look("charging.scan", "Scanline", B, "Level on an old monitor", widget("Fill", WidgetKind.LEVEL_FILL, "value" to LEVEL, "wave" to "true", opacity = 0.4f).fx(SCANLINES, 0.8f), *level()),
        look("charger.bolt", "Bolt in", ON, "A bolt strikes and stays", icon("Bolt", Icons.BOLT).enter(Transition.ZAP, 350).fx(GLOW, 0.5f).fx(TWINKLE, 0.3f, 400).exit(Transition.FADE), flashRing(300), len = 1500, tags = "charger"),
        look("charger.cell", "Cell wakes", ON, "The battery fills to your level", icon("Shell", Art.BATTERY_SHELL).enter(Transition.FADE, 200).exit(Transition.FADE), icon("Charge", box(2, 5, 8, 7)).at(250, 1700).enter(Transition.PUSH_RIGHT, 600).fx(SHIMMER, 0.5f, 700).exit(Transition.FADE), len = 1700, tags = "charger"),
        look("charger.level", "Say the number", ON, "The plug, then your level", icon("Plug", Art.PLUG).at(0, 800).enter(Transition.PUSH_UP, 300).exit(Transition.PUSH_UP, 260), widget("Number", WidgetKind.BIG_VALUE, "value" to LEVEL).at(800, 2200).enter(Transition.PUSH_UP, 260).exit(Transition.FADE), len = 2200, tags = "charger"),
        look("charger.pulled", "Cut the power", OFF, "The bolt shorts out", icon("Bolt", Icons.BOLT).fx(STROBE, 0.9f, 400).exit(Transition.ZAP, 450), len = 1200, tags = "charger"),
        look("charger.left", "What's left", OFF, "Your level, then dark", widget("Number", WidgetKind.BIG_VALUE, "value" to LEVEL).enter(Transition.FADE).exit(Transition.MELT, 600), len = 1800, tags = "charger"),
        look("battery.party", "Full house", OK, "Confetti over a full battery", gen("Confetti", CONFETTI, "periodMs" to 1600, "count" to 18, opacity = 0.7f).exit(Transition.FADE), halo(Art.battery(7)), icon("Battery", Art.battery(7)).exit(Transition.FADE), len = 2400, tags = "full battery"),
        look("battery.hundred", "100", OK, "A ring closes round the number", text("Number", "100").enter(Transition.ZOOM, 400).exit(Transition.FADE), icon("Ring", Art.ring()).enter(Transition.SWEEP, 900).exit(Transition.FADE), len = 1900, tags = "full battery"),
        look("battery.crown", "Topped up", OK, "A crown for the fully charged", icon("Crown", Icons.CROWN).enter(Transition.BOUNCE, 500).fx(SHIMMER, 0.6f, 800).exit(Transition.FADE), len = 1700, tags = "full battery"),
        look("battery.drip", "Last drops", ALERT, "Charge dripping out of the cell", icon("Shell", Art.BATTERY_SHELL).exit(Transition.FADE), icon("Charge", box(2, 5, 8, 7)).at(0, 1300).exit(Transition.MELT, 1000), len = 1900, tags = "low battery"),
        look("battery.flat", "Flatlining", ALERT, "A heartbeat that barely makes it", gen("Pulse", WAVEFORM, "speed" to 8, "amp" to 0.8).at(0, 900).exit(Transition.WAVEFORM, 400), icon("Line", box(0, 6, 12, 6), opacity = 0.7f).fx(BLINK, 0.6f, 500).at(800, 1900).exit(Transition.FADE), len = 1900, tags = "low battery waveform"),
        look("battery.skull", "Feed me", ALERT, "Plug in. Now.", icon("Plug", Art.PLUG).at(0, 1000).fx(BOB, 0.4f, 500).exit(Transition.FLIP, 220), icon("Skull", Icons.SKULL).at(1000, 2000).enter(Transition.FLIP, 220).exit(Transition.FADE), len = 2000, tags = "low battery"),
    )

    // ---- modes --------------------------------------------------------------------------------

    private val z = cells(8 to 1, 9 to 1, 10 to 1, 9 to 2, 8 to 3, 9 to 3, 10 to 3)
    private val modes = listOf(
        look("dnd.sign", "No entry", ALERT, "The Do Not Disturb sign, stamped on", icon("Sign", Icons.NO_ENTRY).enter(Transition.ZOOM, 350).exit(Transition.FADE), len = 1500, tags = "dnd"),
        look("dnd.sleep", "Moon and Z", ALERT, "A moon with a sleepy Z floating off it", icon("Moon", Art.MOON.shifted(-1, 1)).enter(Transition.FADE).exit(Transition.FADE), icon("Z", z).at(300, 1900).enter(Transition.PUSH_UP, 300).fx(BOB, 0.25f, 900).exit(Transition.FADE), len = 1900, tags = "dnd"),
        look("dnd.stars", "Lights out", ALERT, "The moon comes out with the stars", gen("Stars", GeneratorKind.SPARKLE, "density" to 0.12, "fadeMs" to 700, opacity = 0.6f).exit(Transition.FADE), halo(Art.MOON), icon("Moon", Art.MOON).enter(Transition.IRIS, 500).exit(Transition.FADE), len = 1900, tags = "dnd"),
        look("dnd.curtain", "Curtains", ALERT, "Curtains close on a lit stage", icon("Stage", Art.disc(170)).exit(Transition.CURTAIN, 900), len = 1200, tags = "dnd"),
        look("dnd.off", "Good morning", OK, "The moon sets and the sun comes up", icon("Moon", Art.MOON).at(0, 800).exit(Transition.PUSH_DOWN, 400), icon("Sun", Icons.SUN).at(800, 2000).enter(Transition.PUSH_UP, 400).fx(GLOW, 0.4f).exit(Transition.FADE), len = 2000, tags = "dndoff"),
        look("dnd.awake", "Eyes open", OK, "Back with you", icon("Eye", Icons.EYE).enter(Transition.SPLIT, 450).exit(Transition.FADE), len = 1400, tags = "dndoff"),
        look("silent.mute", "Muted", ALERT, "A speaker loses its voice", icon("Speaker", Icons.SPEAKER).exit(Transition.FADE), waves("Sound", 3.0, 6.0, 0.0, listOf(4.5, 6.5, 8.4), 40.0, 110, 110).at(0, 500).exit(Transition.FADE, 200), icon("Cross", cells(8 to 5, 10 to 5, 9 to 6, 8 to 7, 10 to 7)).at(600, 1700).enter(Transition.ZOOM, 200).exit(Transition.FADE), len = 1700, tags = "silent waveform"),
        look("silent.hush", "Hush", ALERT, "The waveform is pressed flat", gen("Noise", WAVEFORM, "speed" to 12).at(0, 900).exit(Transition.SPLIT, 450), icon("Line", box(2, 6, 10, 6), opacity = 0.6f).at(800, 1600).exit(Transition.SPLIT, 450), len = 1600, tags = "silent waveform"),
        look("silent.bell", "Bell falls asleep", ALERT, "A bell swings slower and fades", icon("Bell", Art.BELL).fx(SWING, 0.35f, 700).exit(Transition.DISSOLVE, 700), len = 1700, tags = "silent"),
        look("sound.on", "Sound's back", OK, "The speaker finds its voice", icon("Speaker", Icons.SPEAKER).enter(Transition.FADE).exit(Transition.FADE), waves("Sound", 3.0, 6.0, 0.0, listOf(4.5, 6.5, 8.4), 40.0, 170, 250).at(250, 1700).exit(Transition.FADE), len = 1700, tags = "soundon waveform"),
        look("sound.bell", "Ding", OK, "One clear ring", icon("Bell", Art.BELL).fx(SWING, 0.4f, 500).exit(Transition.FADE), gen("Ring", GeneratorKind.RIPPLE, "periodMs" to 900, opacity = 0.35f).at(0, 900), len = 1400, tags = "soundon"),
        look("airplane.climb", "Take-off", ALERT, "A plane climbs out to the corner", icon("Plane", Icons.PLANE_DIAGONAL).path(Keyframe(0, -11, 11), Keyframe(700, 0, 0), Keyframe(1000, 0, 0), Keyframe(1600, 12, -12)).copy(loop = false), len = 1700, tags = "airplane"),
        look("airplane.clouds", "Above the clouds", ALERT, "Clouds slide by under the wings", icon("Cloud", Icons.CLOUD.shifted(0, 3), opacity = 0.35f).fx(SCROLL_X, 1f, 1600).exit(Transition.FADE), halo(Art.PLANE), icon("Plane", Art.PLANE).enter(Transition.PUSH_UP, 450).fx(BOB, 0.2f, 900).exit(Transition.PUSH_UP, 450), len = 2200, tags = "airplane"),
        look("airplane.window", "Window seat", ALERT, "Streaks past the window", icon("Window", Art.ring(), opacity = 0.6f).exit(Transition.FADE), gen("Streaks", GeneratorKind.METEORS, "periodMs" to 700, "count" to 8).enter(Transition.FADE).exit(Transition.FADE), len = 1700, tags = "airplane"),
        look("airplane.land", "Touchdown", OK, "The plane comes in and the signal returns", icon("Plane", Icons.PLANE_DIAGONAL).path(Keyframe(0, -12, -12), Keyframe(700, 0, 0)).copy(loop = false).at(0, 1100).exit(Transition.FADE, 200), icon("Bars", Icons.BARS).at(1100, 2100).enter(Transition.WIPE_UP, 400).exit(Transition.FADE), len = 2100, tags = "landed"),
        look("airplane.back", "Back online", OK, "Signal bars climb again", icon("Bars", Icons.BARS).enter(Transition.WIPE_UP, 700).exit(Transition.FADE), flashRing(700), len = 1500, tags = "landed"),
    )

    // ---- the rest -----------------------------------------------------------------------------

    private const val TITLE = "{media.title:MUSIC}"
    private val rest = listOf(
        look("music.waveform", "Waveform", SceneCategory.MUSIC, "The track as a running waveform", gen("Track", WAVEFORM, "speed" to 10, seed = 2), tags = "waveform"),
        look("music.bars", "Voice memo", SceneCategory.MUSIC, "Thin bars standing and jumping", gen("Track", WAVEFORM, "speed" to 7, "gap" to 1, seed = 8), tags = "waveform"),
        look("music.title.wave", "Title on a wave", SceneCategory.MUSIC, "The song name across a soft waveform", gen("Track", WAVEFORM, "speed" to 9, opacity = 0.25f), text("Title", "$TITLE  {media.artist}", 4, MARQUEE, speed = 10f, smooth = true), tags = "waveform"),
        look("music.buds", "In your ears", SceneCategory.MUSIC, "Earbuds bobbing to the beat", icon("Buds", Icons.EARBUDS).fx(BOB, 0.3f, 600), gen("Beat", GeneratorKind.HEARTBEAT, "periodMs" to 600, "ring" to 1, opacity = 0.35f)),
        look("music.plasma", "Trip", SceneCategory.MUSIC, "Kaleidoscopic blobs", gen("Plasma", GeneratorKind.PLASMA, "periodMs" to 3600).fx(KALEIDOSCOPE, 1f)),
        look("music.note.echo", "Reverb", SceneCategory.MUSIC, "A note trailing echoes", icon("Note", Icons.NOTE).fx(WOBBLE, 0.5f, 1600).fx(ECHO, 0.6f, 1200)),
        look("rec.waveform", "Voice note", SceneCategory.RECORDING, "Your voice running across", gen("Voice", WAVEFORM, "speed" to 8, seed = 5), tags = "waveform"),
        look("rec.mic.waves", "Mic and waves", SceneCategory.RECORDING, "Sound arriving at the mic from both sides", icon("Mic", Art.MIC), waves("Left", 6.0, 4.0, 180.0, listOf(5.6, 4.2), 36.0, 220, 260, 0.8f), waves("Right", 6.0, 4.0, 0.0, listOf(5.6, 4.2), 36.0, 220, 260, 0.8f), tags = "waveform"),
        look("rec.timer", "Rolling", SceneCategory.RECORDING, "How long you've been recording, over your voice", gen("Voice", WAVEFORM, "speed" to 7, opacity = 0.22f), widget("Timer", WidgetKind.TIMER), tags = "waveform timer"),
        look("progress.waveform", "Pouring in", SceneCategory.PROGRESS, "Data humming behind the percent", gen("Data", WAVEFORM, "speed" to 12, opacity = 0.35f), *CreativePresets.number("{progress.percent}"), tags = "waveform"),
        look("progress.snake", "Snake run", SceneCategory.PROGRESS, "A snake does laps while you wait", gen("Snake", GeneratorKind.SNAKE, "periodMs" to 5600, "tail" to 9, opacity = 0.7f), *CreativePresets.number("{progress.percent}")),
        look("alarm.swing", "Old alarm bell", SceneCategory.ALARM, "A bell swinging hard, waves on both sides", icon("Bell", Art.BELL).fx(SWING, 0.5f, 360), waves("Left", 6.0, 5.0, 180.0, listOf(5.0, 6.2), 34.0, 120, 160), waves("Right", 6.0, 5.0, 0.0, listOf(5.0, 6.2), 34.0, 120, 160), tags = "waveform"),
        look("alarm.strobe", "Get up", SceneCategory.ALARM, "The time, strobing over a starburst", gen("Burst", GeneratorKind.BURST, "periodMs" to 800, opacity = 0.4f), widget("Digits", WidgetKind.CLOCK_STACKED).fx(STROBE, 0.8f, 900)),
        look("timer.flip", "Flip counter", SceneCategory.TIMER, "Folding digits counting up", widget("Timer", WidgetKind.TIMER, "style" to "flip"), tags = "timer"),
        look("timer.snake", "Lap snake", SceneCategory.TIMER, "Time passing, with a snake for company", gen("Snake", GeneratorKind.SNAKE, "periodMs" to 8000, opacity = 0.35f), widget("Timer", WidgetKind.TIMER), tags = "timer"),
        look("nav.car", "On the road", SceneCategory.NAVIGATION, "A car rolling over a moving road", icon("Car", Icons.CAR).fx(BOB, 0.15f, 500), icon("Road", cells(1 to 10, 2 to 10, 3 to 10, 6 to 10, 7 to 10, 8 to 10, 11 to 10), opacity = 0.6f).fx(SCROLL_X, 1f, 900)),
        look("camera.video", "Rolling", SceneCategory.CAMERA, "A video camera with a tally light", icon("Camera", Icons.VIDEO, opacity = 0.7f), icon("Tally", cells(6 to 1)).fx(BLINK, 1f, 1000)),
        // Party pieces: good for shakes, flips and other rules of your own.
        look("fun.dice", "Magic eight", SceneCategory.AMBIENT, "A question mark tumbling in fog", gen("Fog", GeneratorKind.PLASMA, "periodMs" to 4000, opacity = 0.3f).exit(Transition.FADE), halo(Icons.QUESTION), icon("Mark", Icons.QUESTION).enter(Transition.VORTEX, 600).exit(Transition.FADE), len = 2400, tags = "gesture"),
        look("fun.cool", "Deal with it", SceneCategory.AMBIENT, "Sunglasses slide down into place", icon("Cool", Icons.COOL).enter(Transition.PUSH_DOWN, 700).exit(Transition.FADE), len = 2000, tags = "gesture"),
        look("fun.confetti", "Party", SceneCategory.AMBIENT, "Confetti everywhere", gen("Confetti", CONFETTI, "periodMs" to 1900, "count" to 26).exit(Transition.DISSOLVE, 500), len = 3000, tags = "gesture"),
        look("fun.snow", "Snow globe", SceneCategory.AMBIENT, "Shaken snow settling over a tree", icon("Tree", Icons.TREE, opacity = 0.7f).exit(Transition.FADE), gen("Snow", CONFETTI, "periodMs" to 3600, "count" to 20, opacity = 0.8f).exit(Transition.FADE, 500), len = 3600, tags = "gesture"),
        look("fun.swirl", "Swirl", SceneCategory.AMBIENT, "Light spinning down the drain", gen("Swirl", GeneratorKind.SPIRAL, "periodMs" to 1400, "arms" to 3).enter(Transition.IRIS, 400).exit(Transition.VORTEX, 600), len = 2400, tags = "gesture"),
        look("fun.ghost", "Peekaboo", SceneCategory.AMBIENT, "A ghost drifts in waves", icon("Ghost", Icons.GHOST).enter(Transition.PUSH_UP, 500).fx(WAVE, 0.4f, 1400).exit(Transition.STARDUST, 500), len = 2600, tags = "gesture"),
        look("ambient.plasma", "Plasma", SceneCategory.AMBIENT, "Slow blobs of light", gen("Plasma", GeneratorKind.PLASMA, "periodMs" to 9000)),
        look("ambient.snake", "Snake", SceneCategory.AMBIENT, "A snake wandering forever", gen("Snake", GeneratorKind.SNAKE, "periodMs" to 7000, "tail" to 12)),
        look("ambient.atom", "Atom", SceneCategory.AMBIENT, "Electrons on tilted orbits", gen("Atom", GeneratorKind.ATOM, "periodMs" to 2600)),
        look("ambient.eye", "Watcher", SceneCategory.AMBIENT, "An eye that drifts and blinks", icon("Eye", Icons.EYE).fx(WOBBLE, 0.25f, 5000).fx(STROBE, 0f, 4000)),
    )

    val scenes: List<Scene> = clocks + calls + notifications + earphones + unlocks + wifi + bluetooth + battery + modes + rest

}
