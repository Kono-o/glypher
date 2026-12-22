# Quick start

Start with a **Ready** signal you can trigger from a button. Then add a countdown that plays the same signal automatically. Both examples use the same file.

## 1. Try the design

Download [time.glypher](packs/time.glypher) and open it in **Hub › Connected apps › Open a pack**. In **Home › Simulator › Moments**, tap **Ready**. You should see GO over a burst of light.

<div class="row">
<figure><img src="media/recipe_ready.gif" alt="GO over a burst">Ready · moment</figure>
<figure><img src="media/recipe_brewing.gif" alt="The level in a steaming cup drops">Brewing · state</figure>
</div>

This tests the design independently of Android integration. On a Phone (4a) Pro, tap **Enable Glyph** on Home and select Glypher as your Always-on Glyph Toy to see it on the back.

## 2. Bundle the pack

Copy the download into your Android application module as `app/src/main/assets/app.glypher`. Create the `assets` directory if needed. Check the final name carefully, especially if your file manager hides extensions.

Add the Glypher Maven repository to the existing repositories block in `settings.gradle.kts`.

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven("https://kono-o.github.io/glypher/maven")
    }
}
```

In `app/build.gradle.kts`, add the dependency and sync Gradle.

```kotlin
dependencies {
    implementation("dev.glypher:connect:1.1.0")
}
```

The library supplies the required manifest entries. Build and install your app with the asset included.

## 3. Connect two buttons

For a small test screen, add two buttons to an existing Activity. Here `allowButton` and `readyButton` refer to your views. Put the imports at the top of the file and the listeners in `onCreate` after the views are available.

```kotlin
import dev.glypher.connect.Glypher
import dev.glypher.connect.Timer
```

```kotlin
val glypher = Glypher.connect(this)
allowButton.setOnClickListener { glypher.askAccess(this) }
readyButton.setOnClickListener { glypher.moment("ready") }
```

Tap the first button, review the pack in Glypher and choose **Allow**. Then tap the second button. You should see the same GO animation as in the Simulator. If only the Simulator works, check [access and packaging](testing.md#nothing-shows).

## 4. Let a timer trigger the signal

Replace the second listener with this one. Ten seconds makes it easy to watch the whole sequence.

```kotlin
readyButton.setOnClickListener {
    glypher.start("brewing", mapOf("brew" to Timer.seconds(10)))
}
```

`brewing` is the event ID. `brew` is the timer ID. The cup reads `{brew.left}`, so it should look half full after five seconds. The event’s `then` field triggers `ready` at zero. Keep the screen awake for this test because doze can delay updates.

## 5. Make it yours

Open the project’s **Glyphs** tab and edit the cup. Try swapping it for a progress ring bound to `{brew.percent}`. Export the project, replace the asset and rebuild the app. This time the ring should fill as the deadline approaches.

For a new project, use [Studio](studio.md). For an app that already has a running session when access is granted, see [Asking for access](access.md).
