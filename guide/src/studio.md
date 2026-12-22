# Designing in Studio

You make your glyphs with the same Studio everyone uses, on the phone, with the real matrix to look at. The difference is the
**project** around them, which becomes your pack.

## Set the project up

**Hub › Connected apps › New project.** It has four tabs:

- **Events**: your moments and states. The id under each name is what your code calls it, so pick the name with that in mind:
  "Set done" becomes `set_done`. Renaming later is safe in the app, but the id stays.
- **Values**: numbers, timers and texts. Add these *before* drawing, so Studio can offer them.
- **Glyphs**: what you've drawn for this pack.
- **About**: the name and line people see when your app asks for access.

## Draw with your values

Add a text or a gauge in Studio and your values come first in the list of live values. Pick **Reps**, and the layer shows
`{app.fitapp.reps}`. That's its long name on the phone; the exported file just says `{reps}`.

Under **Glyph › Try values** there is a slider for each value your glyph uses. Drag it and see how your design holds up:

- Does the number still fit at 100?
- Is an empty gauge still recognisable?
- Does a long name scroll at a readable speed?

## Try the whole thing

The **Simulator** on Home does exactly what your app will do, including the transitions in and out: your moments are under
**Moments**, your states under **Ongoing** (they stay on until you tap them again), and your values on **Stories**, to set by
hand. For the hard cases, start your state, then let a call come in.

**Glyph & style** opens the event's own page, for intros and outros, transitions, effects, and playing on top of other
glyphs. All of it goes into the export.

## States that end by themselves

If a state has a timer, open **Events** and set **Ends when this runs out**. Choose a moment under **Then play**, and you have
"rest over" without your app being awake for it. More in [Values and timers](values.md#timers).

## Export

**Export** saves `yourapp.glypher`. Put it in your app as `assets/app.glypher`. To carry on from another phone, or from a
file someone sent you, use **Connected apps › Open a pack**.

## Design notes for 137 dots

- **One idea per glyph.** People see it from the corner of an eye, across a table.
- **Two digits are comfortable**, three are tight. Let anything longer scroll.
- **Leave room.** The matrix is round, so the corners don't exist. Keep numbers in the middle rows.
- **Start and end dark** for moments. Fading out reads as "done"; stopping short looks like a fault.
- **Calm states, lively moments.** A state may show for an hour. Save the fireworks for the record.
