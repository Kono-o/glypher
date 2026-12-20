package dev.glypher.core.toys

import dev.glypher.core.matrix.PixelFont
import dev.glypher.core.toys.Shelf.GAME
import dev.glypher.core.toys.Shelf.PLAY
import dev.glypher.core.toys.Shelf.TOOL
import dev.glypher.core.toys.ToyOption.Choice
import dev.glypher.core.toys.ToyOption.Range
import dev.glypher.core.toys.ToyOption.Words

/** Every toy, game and tool, in the order the app shows them. */
object ToyBox {
    private fun range(key: String, label: String, default: Int, from: Int, to: Int, unit: String = "", step: Int = 1) = ToyOption(key, label, "$default", Range(from, to, step, unit))
    private fun pick(key: String, label: String, default: String, vararg values: Pair<String, String>) = ToyOption(key, label, default, Choice(values.toList()))

    val all: List<ToyInfo> = listOf(
        ToyInfo("bottle", "Spin the bottle", "Who's it going to be?", "Put it in the middle, then tap or flick", PLAY) { r, o -> Bottle(r, o) },
        ToyInfo("dice", "Dice", "One or two, six sides or twenty", "Shake to roll", PLAY, listOf(range("count", "Dice", 1, 1, 2), pick("sides", "Sides", "6", "4" to "4", "6" to "6", "8" to "8", "10" to "10", "12" to "12", "20" to "20", "100" to "100"))) { r, o -> Dice(r, o) },
        ToyInfo("coin", "Coin flip", "Heads or tails, with a tally", "Flick the phone up, or tap", PLAY) { r, o -> Coin(r, o) },
        ToyInfo("eight", "Magic 8 ball", "It knows things", "Ask out loud, then shake", PLAY) { r, o -> EightBall(r, o) },
        ToyInfo("hamster", "Hamster wheel", "Someone needs exercise", "Tilt or shake to make it run", PLAY) { r, o -> Hamster(r, o) },
        ToyInfo("pendulum", "Pendulum", "One weight, or two for chaos", "Tilt to swing", PLAY, listOf(range("arms", "Arms", 2, 1, 3))) { r, o -> Pendulum(r, o) },
        ToyInfo("sand", "Sand", "Grains that fall where you lean", "Tilt to pour, tap to add, shake to mix", PLAY, listOf(range("amount", "Amount", 35, 10, 70, "%"))) { r, o -> Sandbox(r, o) },
        ToyInfo("water", "Water", "Half a glass of light", "Tilt to slosh, shake to splash", PLAY, listOf(range("amount", "Amount", 45, 15, 75, "%"))) { r, o -> Water(r, o) },
        ToyInfo("spinner", "Fidget spinner", "How fast can you go?", "Swipe or flick, again and again", PLAY, listOf(range("arms", "Arms", 3, 2, 6))) { r, o -> Spinner(r, o) },
        ToyInfo("globe", "Snow globe", "A tree and a small storm", "Shake it", PLAY, listOf(range("flakes", "Flakes", 26, 8, 60))) { r, o -> SnowGlobe(r, o) },
        ToyInfo("buddy", "Buddy", "It watches you back", "Tap to tickle, tilt to move its eyes", PLAY) { r, o -> Buddy(r, o) },
        ToyInfo("fishing", "Fishing", "Wait for the tug", "Feel for the bite, then flick up fast", PLAY) { r, o -> Fishing(r, o) },
        ToyInfo("safe", "Safe cracker", "Open it by feel alone", "Turn the phone like a dial and stop on the heavy click", PLAY) { r, o -> Safe(r, o) },
        ToyInfo("potato", "Hot potato", "Don't be holding it", "Tap to light, then pass it round", PLAY, listOf(range("least", "At least", 8, 3, 30, " s"), range("extra", "Up to this much more", 18, 2, 60, " s"))) { r, o -> HotPotato(r, o) },
        ToyInfo("rps", "Rock paper scissors", "Best of three?", "Pump the phone three times", PLAY) { r, o -> RockPaperScissors(r, o) },
        ToyInfo("cradle", "Newton's cradle", "Click, clack", "Tap to lift one ball, twice for two", PLAY, listOf(range("balls", "Balls", 5, 3, 5))) { r, o -> Cradle(r, o) },
        ToyInfo("wrap", "Bubble wrap", "It never runs out", "Pop them one by one", PLAY) { r, o -> BubbleWrap(r, o) },
        ToyInfo("marble", "Marble", "A ball in a bowl, with real knocks", "Tilt to roll, shake to kick", PLAY, listOf(range("bounce", "Bounce", 70, 0, 98, "%"))) { r, o -> Marble(r, o) },
        ToyInfo("launcher", "Fireworks", "Your own display", "Tap the sky, or flick", PLAY) { r, o -> Launcher(r, o) },
        ToyInfo("pond", "Pond", "Ripples that bounce off the edge", "Tap the water", PLAY) { r, o -> Pond(r, o) },
        ToyInfo("candle", "Candle", "Blow it out", "Shake or blow to put it out, tap to light", PLAY, senses = setOf(Sense.SOUND)) { r, o -> Candle(r, o) },
        ToyInfo("life", "Game of Life", "Cells that live and die by three rules", "Tap to draw, shake to start over", PLAY, listOf(range("speed", "Speed", 5, 1, 15, "/s"))) { r, o -> Life(r, o) },

        ToyInfo("blocks", "Falling blocks", "Fill the rows", "Tilt to move, tap to turn, swipe down to drop", GAME) { r, o -> Blocks(r, o) },
        ToyInfo("stack", "Stack", "Build it higher", "Tap when the block lines up", GAME) { r, o -> Stack(r, o) },
        ToyInfo("snake", "Snake", "Eat, grow, don't bite yourself", "Swipe, tilt, or turn with the volume keys", GAME) { r, o -> Snake(r, o) },
        ToyInfo("pong", "Pong", "Beat the top bat for five points", "Tilt to move", GAME) { r, o -> Pong(r, o) },
        ToyInfo("bricks", "Brick breaker", "Clear the wall, then a faster one", "Tilt to move", GAME) { r, o -> Bricks(r, o) },
        ToyInfo("flap", "Flap", "Through the gaps", "Tap to flap", GAME) { r, o -> Flap(r, o) },
        ToyInfo("dodge", "Asteroids", "Stay out of the way", "Tilt to steer", GAME) { r, o -> Dodge(r, o) },
        ToyInfo("catch", "Berry rain", "Catch the dots, not the blinking ones", "Tilt the basket", GAME) { r, o -> Catch(r, o) },
        ToyInfo("maze", "Tilt maze", "A new maze each time, against the clock", "Lean the phone to roll to the blinking exit", GAME) { r, o -> Maze(r, o) },
        ToyInfo("racer", "Night drive", "The road keeps getting narrower", "Tilt to steer", GAME) { r, o -> Racer(r, o) },
        ToyInfo("hopper", "Hopper", "Up and up", "Tilt to land on the next step", GAME) { r, o -> Hopper(r, o) },
        ToyInfo("echo", "Echo", "Remember the order", "Tap the sides, or tilt, to repeat it", GAME) { r, o -> Echo(r, o) },
        ToyInfo("reflex", "Reflex", "How quick are you?", "Tap the moment it lights up", GAME) { r, o -> Reflex(r, o) },
        ToyInfo("tug", "Tug of war", "Two players, one phone", "Each hammers their own half", GAME) { r, o -> Tug(r, o) },

        ToyInfo("level", "Level", "Flat or on its edge", "Lay it down or stand it up. Tap to zero", TOOL, listOf(range("tolerance", "Counts as level within", 1, 1, 5, "°"))) { r, o -> Level(r, o) },
        ToyInfo("compass", "Compass", "North, felt as well as seen", "Hold it flat and turn", TOOL, listOf(pick("style", "Face", "needle", "needle" to "Needle", "letters" to "Letters")), setOf(Sense.HEADING)) { r, o -> Compass(r, o) },
        ToyInfo("protractor", "Angle finder", "Measure any slope or corner", "Stand it on one side, tap to zero, then on the other", TOOL) { r, o -> Protractor(r, o) },
        ToyInfo("stopwatch", "Stopwatch", "With laps", "Tap to start and stop, swipe for a lap, shake to reset", TOOL) { r, o -> Stopwatch(r, o) },
        ToyInfo("timer", "Sand timer", "Turn it over to start again", "Tap to start, or flip the phone. Keep Glypher open to hear it finish", TOOL, listOf(range("minutes", "Minutes", 3, 0, 60), range("seconds", "Seconds", 0, 0, 55, step = 5))) { r, o -> Sand(r, o) },
        ToyInfo("pomodoro", "Focus timer", "Work, rest, repeat", "Tap to start or pause, swipe left to skip. Runs while Glypher is open", TOOL, listOf(range("work", "Focus", 25, 5, 60, " min", 5), range("rest", "Break", 5, 1, 30, " min"))) { r, o -> Pomodoro(r, o) },
        ToyInfo("metronome", "Metronome", "A beat you can feel", "Tap along to set the tempo", TOOL, listOf(range("bpm", "Tempo", 100, 40, 220, " bpm"), range("beats", "Beats in a bar", 4, 1, 8))) { r, o -> Metronome(r, o) },
        ToyInfo("breathe", "Breathe", "Follow it with your eyes shut", "Let the buzzing pace you", TOOL, listOf(pick("pattern", "Pattern", "box", "box" to "Box 4-4-4-4", "478" to "4-7-8", "calm" to "Calm 4-6", "coherent" to "Even 5.5"))) { r, o -> Breathe(r, o) },
        ToyInfo("light", "Light", "The matrix as a lamp", "Tap to switch it on and off", TOOL, listOf(pick("mode", "Mode", "steady", "steady" to "Steady", "candle" to "Candle", "breathe" to "Breathe", "beacon" to "Beacon", "sos" to "SOS"), range("size", "Size", 100, 10, 100, "%"), range("level", "Brightness", 100, 10, 100, "%"))) { r, o -> Light(r, o) },
        ToyInfo("counter", "Counter", "Laps, people, birds", "Volume keys work too, even face down", TOOL, listOf(range("start", "Start at", 0, 0, 100))) { r, o -> Counter(r, o) },
        ToyInfo("score", "Scoreboard", "For two sides", "Tap a side to add a point", TOOL) { r, o -> Scoreboard(r, o) },
        ToyInfo("picker", "Number picker", "Draw lots", "Shake for a number", TOOL, listOf(range("most", "Up to", 10, 2, 100), pick("repeats", "Repeats", "yes", "yes" to "Allowed", "no" to "Each number once"))) { r, o -> Picker(r, o) },
        ToyInfo("sign", "Sign", "Say it across a room", "Tap to pause", TOOL, listOf(ToyOption("text", "Message", "Back in 5", Words("What should it say?")), ToyOption("font", "Font", "serif-bold", Choice(PixelFont.ALL.map { it.id to it.label })), range("speed", "Speed", 11, 3, 30))) { r, o -> Sign(r, o) },
        ToyInfo("morse", "Morse", "Flash a message", "Tap to start it again", TOOL, listOf(ToyOption("text", "Message", "SOS", Words("Letters and digits")), range("speed", "Words a minute", 8, 3, 20))) { r, o -> Morse(r, o) },
        ToyInfo("sound", "Sound meter", "Roughly how loud it is", "Uses the microphone, only while this is open. Nothing is recorded", TOOL, senses = setOf(Sense.SOUND)) { r, o -> SoundMeter(r, o) },
        ToyInfo("lux", "Light meter", "Is it bright enough to read?", "Point the screen at the light", TOOL, senses = setOf(Sense.LIGHT)) { r, o -> LightMeter(r, o) },
        ToyInfo("metal", "Metal detector", "Finds screws in walls, sometimes", "Sweep slowly. Tap to zero", TOOL, senses = setOf(Sense.MAGNET)) { r, o -> MetalDetector(r, o) },
    )

    fun byId(id: String): ToyInfo? = all.firstOrNull { it.id == id }
}
