# User customisation

Someone using your workout app may prefer a quiet ring to a countdown in digits. Give them a way to edit that event directly from the rest settings.

```kotlin
// Attach each action to a separate control
editButton.setOnClickListener { glypher.editGlyph(activity, "resting") }
newButton.setOnClickListener { glypher.createGlyph(activity, "resting") }
settingsButton.setOnClickListener { glypher.openSettings(activity) }
```

Pass the **event ID** (`resting`). The sample’s default design is called `rest_ring`, but the user may already have replaced it.

## What changes after an edit?

| Action | Result |
|---|---|
| Edit the current design | Studio opens a copy with the current layers. Saving assigns the copy to the event. |
| Create a design | Studio opens a blank matrix with the app’s values available. |
| Ship an updated pack | Unmodified events follow the new defaults. Personal overrides stay in place. |
| Restore the app’s design | The event uses the bundled design again. |
| Uninstall the connected app | Its events and original glyphs disappear. Personal copies remain. |

## Design for future updates

Keep IDs stable when renaming a label. A custom ring that reads `{rest.left}` still needs the `rest` timer after you rename the visible label to “Recovery”. If you change the meaning of a value, introduce a new ID and keep supplying the old one while existing designs depend on it.

To test an upgrade, customise one event and leave another untouched. Install the new version over the old one and check both. Then restore the customised event to see the new default.

Your app cannot inspect the user’s design, see which other apps are connected or determine which glyph currently has priority.
