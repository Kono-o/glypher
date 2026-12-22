# Transfers and background jobs

Start one state when work begins. Update its values as the job progresses. Stop the state on success, failure **and** cancellation. Each example below uses a single active job.

[Download the transfers and background jobs pack](../packs/jobs.glypher) · [Setup and imports](../cookbook.md#using-a-pack)

## Download with a result

<div class="beside">
<img src="../media/recipe_download.gif" alt="A wave rises behind rolling digits">
<div>

The fill and the number both read `percent`. The fill has 35% opacity, keeping 100 legible when the background is full.

</div>
</div>

```kotlin
glypher.start("download", mapOf("percent" to 0))

fun progress(done: Long, total: Long) {
    if (total > 0) glypher.update("percent", (100.0 * done / total).toInt().coerceIn(0, 100))
}

fun finish(ok: Boolean) {
    glypher.stop("download")
    glypher.moment(if (ok) "saved" else "failed")
}
```

<div class="row">
<figure><img src="../media/recipe_saved.gif" alt="OK zooms in">Saved</figure>
<figure><img src="../media/recipe_failed.gif" alt="An X shakes">Failed</figure>
</div>

A reported 100% can still precede a failed file write. Send `saved` only after the file closes successfully. For a cancelled transfer, just stop the state.

## Reconnect during a transfer

<div class="beside">
<img src="../media/recipe_retry.gif" alt="Three segments chase around the rim">
<div>

The pack places `retry` above `download`. Leave the transfer active underneath, so its latest percentage returns when the connection recovers.

</div>
</div>

```kotlin
glypher.start("retry")
// Once data starts flowing again
glypher.update("percent", 63)
glypher.stop("retry")
```

For an unknown total, start with the chase alone. When the total becomes known, start `download` with the current percentage before stopping `retry`.

## Backup by file count

<div class="beside">
<img src="../media/recipe_backup.gif" alt="A spiral fills one LED at a time">
<div>

DOT_FILL with `order=spiral` makes a quiet progress indicator. This example measures files completed, which suits a collection of similarly sized photos.

</div>
</div>

```kotlin
glypher.start("backup", mapOf("percent" to 0))
fun copied(files: Int, total: Int) {
    if (total > 0) glypher.update("percent", 100.0 * files / total)
}
```

Stop `backup` when the queue drains. If one large video dominates the job, calculate progress from bytes instead.

## Queue depth

<div class="beside">
<img src="../media/recipe_batch.gif" alt="A moving dot orbits the remaining count">
<div>

Show the number of files left when more work can arrive during a batch. The orbit signals activity even if the count stays the same.

</div>
</div>

```kotlin
fun queueChanged(remaining: Int) {
    if (remaining > 0) glypher.start("batch", mapOf("queue" to remaining))
    else glypher.stop("batch")
}
```

Call this on queue changes. Starting an existing state renews its timeout. For frequent callbacks, start once and use `update("queue", remaining)` until the batch ends.

## Build pipeline

<div class="beside">
<img src="../media/recipe_build.gif" alt="A short stage name scrolls across the matrix">
<div>

The text value `phase` offers TEST, BUILD and SHIP in the Simulator. A single state keeps the same type and position across all three stages.

</div>
</div>

```kotlin
glypher.start("build", mapOf("phase" to "TEST"))
// On each stage change
glypher.update("phase", "BUILD")
glypher.update("phase", "SHIP")
// After deployment succeeds
glypher.stop("build")
glypher.moment("saved")
```

Send the updates from separate stage callbacks. Rapid updates can merge. If tests fail, stop `build` and send `failed` without advancing the stage.

## Long print job

<div class="beside">
<img src="../media/recipe_printing.gif" alt="A bar and percentage show print progress">
<div>

The `printing` event sets `maxMinutes` to 720 for jobs that run past the usual four hours. A timeout also limits how long a stale reading stays visible.

</div>
</div>

```kotlin
glypher.start("printing", mapOf("percent" to 17))
// From a later printer status report
glypher.update("percent", 42)
// On cancellation or completion
glypher.stop("printing")
```

If a job may last more than 12 hours, renew with `start` after confirming the printer is still working. A value update alone does not renew the timeout.
