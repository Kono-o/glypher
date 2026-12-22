# Quick start

We'll make an app say hello on the matrix. You need a Phone (4a) Pro with Glypher, set up as the Always-on Glyph Toy.

## 1. Make a pack in Glypher

A **pack** is one file with everything your app can show. You make it on the phone:

1. Open **Hub › Connected apps › New project** and give it your app's name.
2. On **Events**, tap **+ Moment** and call it `Hello`. Its id, `hello`, is shown underneath. That's what your code will say.
3. Open the **Simulator** from Home and tap `Hello` under **Moments**. The matrix gives a thumbs up: every new event starts
   with a built-in glyph.
4. On **Glyphs**, tap **+ New glyph**, draw something and save. Then choose it under **Events › Glyph & style › My glyphs**.
5. Tap **Export** and send the file to your computer.

<div class="beside">
<img src="media/hello.gif" alt="A heart that zooms in, beats twice and bursts into stardust">
<div>

Prefer to begin with something that works? Take the
[sample app's pack](https://github.com/Kono-o/glypher/blob/main/sample/workout/src/main/assets/app.glypher)
and open it with **Connected apps › Open a pack**.

</div>
</div>

## 2. Put it in your app

Save the file as `app/src/main/assets/app.glypher`. The name matters: that's where Glypher looks.

Add the library:

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven("https://kono-o.github.io/glypher/maven")
    }
}
```

```kotlin
// app/build.gradle.kts
dependencies {
    implementation("dev.glypher:connect:1.1.0")
}
```

There is nothing to add to your manifest. The library works from Android 6.0 and has no dependencies of its own.

## 3. Ask once

Your app shows nothing until the user agrees. Give them a button:

```kotlin
val glypher = Glypher.connect(this)

showOnMatrixButton.setOnClickListener { glypher.askAccess(this) }
```

A sheet slides up over your app with everything it would show, playing live. After **Allow** they're back where they were.

## 4. Say hello

```kotlin
glypher.moment("hello")
```

Turn the phone over. That's you on the back of it.

## Where next

- [How it fits together](ideas.md): moments, states and values, in five minutes.
- [Cookbook](cookbook.md): timers, deliveries, games and more, ready to copy.
- [The sample app](https://github.com/Kono-o/glypher/tree/main/sample/workout): a whole workout counter in one Kotlin file.
