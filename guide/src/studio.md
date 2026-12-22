# Designing in Studio

A project groups the events, values and glyphs for one app. Open **Hub › Connected apps › New project** to start from scratch, or choose **Open a pack** and load [jobs.glypher](packs/jobs.glypher) to follow along with a working design.

## Build a download indicator

<div class="row">
<figure><img src="media/recipe_download.gif" alt="Water rising behind a percentage">In progress</figure>
<figure><img src="media/recipe_saved.gif" alt="OK zooms into view">Saved</figure>
<figure><img src="media/recipe_failed.gif" alt="An X shakes">Failed</figure>
</div>

### 1. Define the measurement

In **Values**, add a number called **Percent**. Set its range to 0–100, step to 1, unit to % and sample to 65. The sample gives you a useful frame to design against before the app sends anything.

### 2. Make two layers

In **Glyphs**, create a design called **Download**. If you opened the example, inspect the existing layers instead.

| Layer, bottom first | Settings | Purpose |
|---|---|---|
| Level fill | Value `{percent}`, wave enabled, opacity 35% | Shows approximate progress at a distance |
| Rolling number | Value `{percent}`, font `4x5`, row 4 | Shows the exact percentage on top |

Choose the value from Studio’s picker. Inside a project, the editor may show a longer name such as `{app.jobs.percent}`. The export uses `{percent}`. Keep the prefix out of your Kotlin calls.

Try full opacity on the fill. Near 100%, both the background and the number light the same LEDs. Lowering the background opacity restores the contrast. Changing the layer order alone won’t fix this with the default MAX blend.

### 3. Connect the events

In **Events**, add a **State** named Download. Under **Glyph & style**, select your new design. Add two **Moments**, Saved and Failed, and choose a check mark and a cross or draw your own. The supplied pack uses OK and a shaking X.

Your code uses the ID shown below each event name. Renaming the display label keeps the ID. The [transfer recipe](recipes/jobs.md#download-with-a-result) sends the initial value, reports changes and closes the state.

### 4. Check the edge cases

In **Home › Simulator**, enable Download in **Ongoing**. Under **Stories**, set Percent to 0, 9, 10, 99 and 100. Watch for clipped digits when the width changes. Turn Download off and play Saved and Failed in **Moments**. Can you tell the two results apart without reading a label?

For a second design, replace the fill with a spiral dot gauge. Use the same value and compare it at 25%, 50% and 75%.

## Give motion a purpose

- **Transition** controls how one event hands over to another. Use a fade to keep the change quiet.
- **Layer effect** changes an element while it is visible. Apply shake to the failure mark and leave the number steady.
- **Particle layer** moves independently. A faint orbit can show activity while a count stays still.
- **Keyframes** control movement and opacity over time. Use **Play backwards** to reverse a layer’s animation. The live measurement still follows your app.

The matrix has 13 rows and 13 columns, with the corners cut away. Keep wide text near the middle. For two ideas that compete for space, give them separate time windows as in the [goal animation](recipes/play.md#score-after-a-goal).

## States that end by themselves

For a countdown, add a timer value and select it under **Ends when this runs out**. **Then play** can point to a completion moment. Try the [tea timer](recipes/time.md#tea-timer) for a working example.

## Export

Fill in **About** so the access prompt identifies the app and explains its events. Add your website, contact and privacy link where appropriate. Export the project and copy it to `app/src/main/assets/app.glypher`. Rebuild the app to pick up changes. Keep your editable project or reopen the exported file later.
