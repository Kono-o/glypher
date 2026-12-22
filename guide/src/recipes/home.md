# Home and travel

These recipes assume your app or automation already knows what happened. For a sensor or appliance connected through Home Assistant, use the same event IDs in [broadcasts](../automation.md).

[Download the home and travel pack](../packs/home.glypher) · [Setup and imports](../cookbook.md#using-a-pack)

## Doorbell

<div class="beside">
<img src="../media/recipe_doorbell.gif" alt="Two waves expand from the centre">
<div>

A single `doorbell` moment runs two 850 ms ripple cycles. The animation conveys a ring without displaying a visitor’s name or camera feed.

</div>
</div>

```kotlin
glypher.moment("doorbell")
```

Trigger on the change from idle to pressed. Repeated sensor reports for a held button should produce one moment.

## Laundry cycle

<div class="beside">
<img src="../media/recipe_washing.gif" alt="Spinning arms behind a minute estimate">
<div>

The two arms spin independently of the estimate. Keep the last number on screen during a long wash phase, then update it if the appliance revises its estimate.

</div>
</div>

```kotlin
glypher.start("washing", mapOf("minutes" to 42))
glypher.update("minutes", 18)
// On the machine’s completion event
glypher.stop("washing")
glypher.moment("done")
```

A zero estimate can precede the door unlocking. Use the machine’s actual completion event for `done`. For a broadcast example, see [Laundry from adb](../automation.md#laundry-from-adb).

## Vehicle charging

<div class="beside">
<img src="../media/recipe_charging.gif" alt="A battery icon shows the vehicle charge">
<div>

Read the vehicle’s charge from your own data source. The pack uses `{charge}`. The built-in `{battery.level}` would show the phone’s battery.

</div>
</div>

```kotlin
glypher.start("charging", mapOf("charge" to 36))
glypher.update("charge", 80)
glypher.stop("charging")
```

Decide whether 80% means a target reached or a charge that is still running. End the state when the vehicle reports it has stopped.

## Platform change

<div class="beside">
<img src="../media/recipe_train.gif" alt="Platform 4B in compact letters">
<div>

Keep `platform` as text so a suffix or leading zero survives. A moment gives the new platform a few seconds on screen.

</div>
</div>

```kotlin
glypher.moment("train", mapOf("platform" to "4B"))
```

Compare the new assignment with the previous one before sending. Test `04`, `12A` and a long label. Keep the full itinerary in the app.

## Courier nearby

<div class="beside">
<img src="../media/recipe_delivery.gif" alt="A ring surrounds the arrival estimate">
<div>

The ring is calibrated for the last 30 minutes. It shrinks as the estimate falls. A number works better than a timer when traffic can push the estimate back up.

</div>
</div>

```kotlin
glypher.start("delivery", mapOf("minutes" to 25))
glypher.update("minutes", 12)
glypher.update("minutes", 16)
// After handover
glypher.stop("delivery")
```

At 15 minutes the ring should be half full. This pack shares `minutes` with laundry. Give them separate value IDs if both may run together.

## Chance of rain

<div class="beside">
<img src="../media/recipe_forecast.gif" alt="A percentage over rising dots">
<div>

The percentage carries the forecast. The particles are decorative. The 3.5-second moment leaves time for a three-digit reading to scroll.

</div>
</div>

```kotlin
glypher.moment("forecast", mapOf("rain" to 85))
```

Trigger once when the forecast crosses a chosen threshold. Wait for it to fall below a lower threshold before arming the alert again.

## Find a phone from a tag

<div class="beside">
<img src="../media/recipe_keys.gif" alt="A bright scan line sweeps across the disc">
<div>

A paired tag can start a scan pattern on a face-down phone. The state has a two-minute timeout in case the stop signal never arrives.

</div>
</div>

```kotlin
glypher.start("keys")
// When the user acknowledges the search
glypher.stop("keys")
```

Keep the audible locator available too. The LEDs may be covered or a higher-priority event may be active.
