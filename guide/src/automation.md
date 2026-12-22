# Tasker, Home Assistant, adb

No app of your own? Any tool that can send an Android broadcast can play your glyphs.

1. Make a project in **Hub › Connected apps**, with the events and values you want.
2. On the same page, switch on **Tasker and similar**.

It's off by default, because Android doesn't tell Glypher who sent a broadcast. For the same reason this only reaches **your own
projects**, never the events of other apps.

## The broadcasts

| Action | Does |
|---|---|
| `dev.glypher.action.MOMENT` | plays a moment |
| `dev.glypher.action.START` | starts a state |
| `dev.glypher.action.STOP` | stops a state, or all of them without `event` |
| `dev.glypher.action.UPDATE` | sets values |

Send them to the package `dev.glypher`, with these extras:

- `app`: the id of your project, as shown on its **About** tab
- `event`: the id of the event
- any other extra is a value: `reps` = `12`

Timers are written as text. `until:` takes the start and the end, in milliseconds since 1970: `until:1766400000000:1766400090000`.

## Laundry from adb

Import [home.glypher](packs/home.glypher) and enable **Tasker and similar**. Replace `home` below with the project ID shown in **About**. Run the commands one at a time so you can see each change.

```sh
adb shell am broadcast -p dev.glypher -a dev.glypher.action.START --es app home --es event washing --es minutes 42
adb shell am broadcast -p dev.glypher -a dev.glypher.action.UPDATE --es app home --es minutes 18
adb shell am broadcast -p dev.glypher -a dev.glypher.action.STOP --es app home --es event washing
adb shell am broadcast -p dev.glypher -a dev.glypher.action.MOMENT --es app home --es event done
```

<div class="row">
<figure><img src="media/recipe_washing.gif" alt="Two arms spin behind the minute estimate">Washing</figure>
<figure><img src="media/recipe_done.gif" alt="The letters OK">Done</figure>
<figure><img src="media/recipe_doorbell.gif" alt="Two ripples">Doorbell</figure>
</div>

The first command starts the state with an estimate. The second changes the number without restarting the animation. The third ends the state. Only send the fourth after a successful cycle. To test a doorbell instead, change the last event to `doorbell`.

If Android reports that the broadcast completed but nothing changes, check `adb logcat -s GlypherConnect`. Look for the project ID and reply code. Android delivering the intent and Glypher accepting it are separate steps.

## Tasker

Add the action **System › Send Intent**:

| Field | Value |
|---|---|
| Action | `dev.glypher.action.START` |
| Extra | `app:home` |
| Extra | `event:washing` |
| Extra | `minutes:%minutes` |
| Package | `dev.glypher` |
| Target | Broadcast Receiver |

## Home Assistant

<div class="beside">
<img src="media/washing.gif" alt="A washing machine window with light turning in it">
<div>

Replace the notification service and project ID with yours. This example starts a 42-minute wash estimate through the companion app.

```yaml
action: notify.mobile_app_phone
data:
  message: command_broadcast_intent
  data:
    intent_package_name: dev.glypher
    intent_action: dev.glypher.action.START
    intent_extras: "app:home,event:washing,minutes:42"
```

</div>
</div>

For completion, use `dev.glypher.action.STOP` with `app:home,event:washing`, then `dev.glypher.action.MOMENT` with `app:home,event:done`. Omit the second command for cancellation.
