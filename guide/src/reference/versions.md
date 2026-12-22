# Versions and promises

## What stays the same

An app you ship today should still light up in years to come. So:

- **Pack version 1 stays readable.** New fields will be optional, and an older Glypher skips the ones it doesn't know.
- **Names don't change**: ids, codes, transitions, effects, particles and widgets are only ever added.
- **Protocol 1 stays.** `hello` says which one a phone has.

A transition or effect that an older Glypher doesn't know is replaced by the default, and an unknown widget or particle can
look different. Test with the oldest Glypher you care about if you use brand-new ones.

## Library

| Version | Needs Glypher | |
|---|---|---|
| 1.0.0 | 0.0.6 | first version |
| 1.1.0 | 0.0.7 | 14 more particles, `Layer.reverse()`. In packs: `about`, `unit`, `step` and `choices` for values; `website`, `privacy` and `contact` for the app |

## Licence

The library, the sample and this guide are [MIT licensed](https://github.com/Kono-o/glypher/blob/main/LICENSE). Use them in
anything, paid apps included. A mention is nice, not required.

Nothing's own SDK isn't part of the library: Glypher talks to the LEDs, and your app only talks to Glypher.

## Questions, ideas, bugs

[Open an issue](https://github.com/Kono-o/glypher/issues). If your app uses Glypher Connect, say so there: we'd love to see it.
