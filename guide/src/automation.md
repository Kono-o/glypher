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

## From a computer

Handy while developing:

```sh
adb shell am broadcast -p dev.glypher -a dev.glypher.action.MOMENT --es app home --es event doorbell
adb shell am broadcast -p dev.glypher -a dev.glypher.action.START  --es app home --es event washing --es left 42
```

## Tasker

Add the action **System › Send Intent**:

| Field | Value |
|---|---|
| Action | `dev.glypher.action.START` |
| Extra | `app:home` |
| Extra | `event:washing` |
| Extra | `left:%minutes` |
| Package | `dev.glypher` |
| Target | Broadcast Receiver |

## Home Assistant

<div class="beside">
<img src="media/washing.gif" alt="A washing machine window with light turning in it">
<div>

The companion app can send broadcasts through a notification command:

```yaml
action: notify.mobile_app_phone
data:
  message: command_broadcast_intent
  data:
    intent_package_name: dev.glypher
    intent_action: dev.glypher.action.START
    intent_extras: "app:home,event:washing"
```

</div>
</div>

Send `…STOP` with the same extras when the washing is done, and `…MOMENT` for a doorbell.
