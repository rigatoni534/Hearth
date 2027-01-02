# The Better Widgets protocol, version 1

Names that are here don't change. New ones can be added: **ignore what you don't know**, on both sides.

Two kinds of apps talk to each other. An **app** has widgets. A **host** is a homescreen that shows them. Both are
content providers, and both use `ContentResolver.call(uri, method, arg, extras)`. Android tells each side who the other one is
(`getCallingPackage`), so nobody can pretend to be another app.

- [The app's provider](#the-apps-provider)
- [The list of widgets](#the-list-of-widgets)
- [What the host calls](#what-the-host-calls)
- [What the app answers](#what-the-app-answers)
- [The content](#the-content)
- [Elements](#elements)
- [Colors, shapes and text styles](#colors-shapes-and-text-styles)
- [What the app can call](#what-the-app-can-call)
- [Lyrics](#lyrics)
- [If you make a homescreen](#if-you-make-a-homescreen)

## The app's provider

Exported, with the intent action `com.rigatoni534.betterwidgets.PROVIDER`, and a `<meta-data>` named
`com.rigatoni534.betterwidgets` that points to the list of widgets. An app can have more than one. Only the first authority counts.

The app decides who it answers. Answer only the user's homescreen, unless you have a reason not to.

## The list of widgets

An XML resource with `<better-widget>` elements:

| Attribute | |
|---|---|
| `id` | **Needed.** Up to 64 characters, without `/`. Don't change it: it's saved on people's homescreens. |
| `android:label` | Its name. Text or `@string`. |
| `android:description` | A sentence on what it does. |
| `android:icon` | A `@drawable`. Otherwise it's your app's icon. |
| `size` | How big it is at first, in places: `4x2` is four wide and two tall. Each number is 1 to 12. |
| `min_size`, `max_size` | How small and big the user can make it. Without them: 1x1, and the whole page. |

## What the host calls

All of these come with these extras:

| Extra | Type | |
|---|---|---|
| `protocol` | Int | 1 |
| `widget` | String | The widget's `id` |
| `instance` | String | Which one it is. The same widget can be on the homescreen twice. |
| `elements` | String[] | The [elements](#elements) the host can draw |
| `width_dp`, `height_dp` | Int | The room there is. Only with `content` and `action`. |
| `dark` | Boolean | Whether the phone's in dark mode. Only with `content` and `action`. |

| Method | `arg` | When |
|---|---|---|
| `content` | the widget's `id` | It wants to know what's in the widget: it came on screen, its size changed, or you said there's news. |
| `action` | the action's name | Something was touched. The extra `value` is what it is now: Boolean, Double or String. Answer with the new content. |
| `added` | the widget's `id` | The user added it. |
| `removed` | the widget's `id` | The user removed it. Uninstalling the homescreen doesn't call this. |

It's only called while the widget can be seen (`added` and `removed` aside), one call at a time for each app.

**News:** call `ContentResolver.notifyChange` on `content://<authority>/<widget id>`, and the host asks for `content` again.

## What the app answers

A `Bundle`:

| Key | Type | |
|---|---|---|
| `protocol` | Int | 1 |
| `content` | String | [The content](#the-content), as JSON |
| `images` | Bundle | The pictures that the content uses, by name: each one an `Icon` or a `Bitmap`. An `Icon` from a link (`createWithContentUri`) is left out. At most 24, and Hearth makes them smaller than 1024 px. |
| `intents` | Bundle | Places in your app that the content can open, by name: each one a `PendingIntent`. Make them immutable. |
| `error` | String | Instead of `content`. It's only for the log: `not_allowed`, `unknown_widget`, or what you like. |

Everything in one answer has to stay under about 1 MB, which is Android's limit. Use `Icon.createWithResource` for your own pictures: that one weighs nothing.

## The content

```json
{
  "seed": "#2E7D32",
  "padding": 16,
  "tap": { "open": "app" },
  "body": { "type": "text", "text": "Hello", "style": "headline" }
}
```

| Key | | |
|---|---|---|
| `body` | object | One [element](#elements). Usually a `column` or a `row`. Those fill the widget. |
| `seed` | `"#RRGGBB"` | Makes a color scheme out of this one, for an album cover or a brand. Without it the widget has the user's own colors, which usually looks better. |
| `background` | color | Instead of the homescreen's own background, which can be frosted or liquid glass |
| `padding` | dp | Around the body. 16 without it. |
| `tap` | [tap](#taps) | What touching the widget does, besides its buttons. Opens your app without it. `null` is nothing. |
| `refresh_ms` | number | Ask again after this long, while it's on screen. At least 1000. Prefer `notifyChange`, `time` and `progress`. |

### Taps

| | |
|---|---|
| `{ "open": "app" }` | Opens your app |
| `{ "open": "settings" }` | Sends the `PendingIntent` named `settings` from `intents` |
| `{ "action": "reset" }` | Calls your `action` with `reset` |
| `{ "action": "pick", "value": 3 }` | The same, with this `value` |

## Elements

Every element has a `type`. These work on all of them:

| Key | | |
|---|---|---|
| `weight` | number | Its share of the room that's left in its row or column |
| `width`, `height` | dp | |
| `fill` | true | As big as what it's in |
| `padding` | dp | Inside its background |
| `background` | [color](#colors-shapes-and-text-styles) | What's in it gets a color that can be read on this |
| `shape` | [shape](#colors-shapes-and-text-styles) | |
| `corner` | dp | Rounded corners, if there's no `shape` |
| `tap` | [tap](#taps) | For a switch, slider or choices it's what a change does |
| `description` | text | What a screen reader says |

There can be 200 elements in a widget, 12 levels deep.

### `column`, `row`, `box`

`children` is a list of elements. A column goes down, a row goes across, and a box puts them on top of each other.

| Key | |
|---|---|
| `gap` | dp between them |
| `align` | Across: `start`, `center` or `end`. A column starts with `start`, a row with `center`. For a box: `center`, or `top_start`, `top`, `top_end`, `start`, `end`, `bottom_start`, `bottom`, `bottom_end`. |
| `arrange` | Along: `start`, `center`, `end`, or `between` (as far apart as they can be) |
| `scroll` | `true` lets a row scroll sideways |

### `text`

`text`, `style` ([styles](#colors-shapes-and-text-styles)), `bold`, `color`, `max_lines` (1 without it), `align` (`start`, `center`, `end`), and
`marquee`: `true` lets one long line scroll by.

### `time`

A clock that goes on by itself, without asking you: the time now, or with `since` or `until` (ms since 1970, like `System.currentTimeMillis()`) how long ago or how
long still. Also `style`, `bold` and `color`. For timers, stopwatches and countdowns.

### `image` and `icon`

`image` is a name from `images`. An `image` is a picture: `fit` is `cover` (fills its place) or `contain` (all of it shows). Give it a size. An `icon` is one color: `size` in dp, and `color`.

### `button`

`text`, `image`, or both. `style` is `filled`, `tonal`, `tertiary` or `text`. `enabled` can be `false`.

### `switch`

`on`, and `text` in front of it. Its `tap` gets the new state as a Boolean.

### `slider`

`value`, `min` (0), `max` (1) and `steps` between them (0 is smooth). Its `tap` gets the new value as a Double, once it's let go.

### `progress`

`value` from 0 to 1, or `since` and `until` (ms since 1970) to go on by itself. `style` is `line` or `circle`. `wavy` is `true` without it. `color`.

### `bars`

`values`, and `labels` under them. `marked` is the number of the one that stands out, from 0. `color`. Give it a `weight` or a `height`. Up to 60.

### `choices`

A row to pick one from, that scrolls. `choices` is a list of `{ "id", "text", "colors", "image" }`, all but `id` optional. Up to four `colors` (`#RRGGBB`) make a
swatch, for themes. `picked` is the `id` that's on. Its `tap` gets the picked `id` as a String.

### `spacer`

`size` in dp, or a `weight`.

## Colors, shapes and text styles

**Colors** are names from the user's theme: `primary`, `secondary`, `tertiary`, `error`, each of those with `_container` after it, `surface`, `surface_low`,
`surface_high`, `muted` (for text that matters less) and `outline`. With `on_` in front it's the color that can be read on top, like `on_primary_container`. Or an exact one:
`#RRGGBB` or `#AARRGGBB`.

**Shapes** are Material 3 Expressive's: `circle`, `pill`, `square`, `slanted`, `arch`, `oval`, `diamond`, `pentagon`, `gem`, `sunny`, `very_sunny`, `cookie_4`, `cookie_6`,
`cookie_7`, `cookie_9`, `cookie_12`, `clover_4`, `clover_8`, `burst`, `soft_burst`, `flower`, `puffy`, `ghostish`, `bun`, `heart`.

**Text styles**, from big to small: `display`, `headline`, `title_large`, `title`, `body`, `small`, `label`.

## What the app can call

A host has a provider with the action `com.rigatoni534.betterwidgets.HOST`. Find it with `queryIntentContentProviders`. There can be more than one.

| Method | `arg` | |
|---|---|---|
| `hello` | | How you stand with the user |
| `request_add` | a widget's `id` | The same, and `confirm`: a `PendingIntent` that opens the host and asks the user to add it. Send it from your activity, after the user tapped something. |

The answer to both:

| Key | Type | |
|---|---|---|
| `protocol` | Int | 1 |
| `host`, `host_version` | String | `Hearth`, `1.1.0` |
| `status` | String | `new` (the user hasn't decided), `allowed` or `blocked` |
| `elements` | String[] | What it can draw |
| `added` | String[] | The `id`s of your widgets that are on the homescreen now |
| `confirm` | PendingIntent | Only with `request_add`, and not when you're blocked |
| `error` | String | When something's wrong: `no_widget`, `unknown_method`, `unknown_app` |

## Lyrics

For [music apps](README.md#music-apps). Once the host's media controller is connected, it sends your session the custom command
`com.rigatoni534.coolintegration.LYRICS` with `subscribe` = `true`. If you have lyrics:

1. Add that command to the session commands the controller gets in `onConnect`.
2. Answer it (`onCustomCommand`) with the line that's being sung now, in the result's extras.
3. Send the same command to that controller (`sendCustomCommand`) for every new line.

| Key | Type | |
|---|---|---|
| `state` | String | `synced`, `unsynced` (there are lyrics, without times), `none`, or `off` (the user turned it off in your app) |
| `index` | Int | The line's number, -1 before the first one |
| `line`, `next_line` | String | This line and the next. `line` is empty in a break. |
| `word_from`, `word_to` | IntArray | For each word: where it starts and ends in `line` |
| `word_start_ms`, `word_end_ms` | LongArray | For each word: when it's sung, in the song |
| `word_lead_ms` | Long | How much early words light up |

The words are optional.

## If you make a homescreen

- **Ask the user** before you call an app for the first time. Listing its widgets doesn't need a call.
- Remember who signed the app, and ask again when that changes.
- Declare the host provider and both actions in `<queries>`, or Android hides the apps from you.
- Use `acquireUnstableContentProviderClient`. Otherwise Android stops your homescreen along with an app that crashes.
- Call each app on its own thread, off the main one. One that hangs shouldn't hold up the others.
- Don't load `Icon`s that are links, and leave out elements you don't know.
- Only ask while the widget can be seen, and no more than a few times a second.

Hearth's own side of it is in [`better/`](https://github.com/rigatoni534/Hearth/tree/main/app/src/main/java/com/rigatoni534/hearth/better).
