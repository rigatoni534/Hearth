# Better Widgets

Better Widgets are homescreen widgets that the **homescreen draws itself**. Your app says what's in one, and the
homescreen shows it in the user's own colors, shapes, glass and springs. So it always looks like it belongs there, and it moves
like the rest of the homescreen does.

Any app can have them. Nothing is built in for one app or another: you put them in your manifest, and a homescreen that knows
Better Widgets finds them. [Hearth](https://github.com/rigatoni534/Hearth) is the first one that does, from version 1.1.0.

- **You describe, the homescreen draws.** Text, buttons, switches, sliders, progress, bars, swatches. No layouts, no bitmaps.
- **The user decides.** Your widgets are listed, but none of your code runs and nothing shows up until the user allows your app.
- **No library.** It's a content provider and some JSON. There's one Kotlin file to copy if you like.

| Here | What it is |
|---|---|
| This page | How to add Better Widgets to your app |
| [PROTOCOL.md](PROTOCOL.md) | Every call, key and element, for writing it without the Kotlin file, or for a homescreen of your own |
| [BetterWidgets.kt](BetterWidgets.kt) | The Kotlin file to copy |
| [example/](example) | A small widget, complete |

## Add one in five steps

### 1. Copy the file

Put [BetterWidgets.kt](BetterWidgets.kt) in your app, in `com/rigatoni534/betterwidgets/`. It needs nothing but Android (8.0 or newer) and Kotlin.

### 2. List your widgets

`res/xml/better_widgets.xml`:

```xml
<better-widgets xmlns:android="http://schemas.android.com/apk/res/android">
    <better-widget
        id="steps"
        android:label="@string/steps"
        android:description="@string/steps_about"
        android:icon="@drawable/ic_steps"
        size="4x2"
        min_size="2x1" />
</better-widgets>
```

The homescreen reads this without starting your app. `size` is how many places it takes up at first, wide x tall. It isn't
exactly the same on every homescreen, so let your content go by the dp it's told instead.

### 3. Say what's in them

```kotlin
class MyWidgets : BetterWidgetProvider() {
    override fun content(context: Context, id: String, size: Size): Widget? = when (id) {
        "steps" -> {
            val steps = Steps.read(context)
            widget {
                row(gap = 12) {
                    icon("shoe", 24, "on_tertiary").background("tertiary").shape("cookie_9").padding(10)
                    column {
                        text("${steps.today} steps", "title_large", bold = true)
                        text("Goal: ${steps.goal}", color = "muted")
                    }.weight()
                    button("Reset", style = "tonal").tap(action("reset"))
                }
                // Only when there's room.
                if (size.heightDp >= 200) bars(steps.week, marked = 6).weight()
            }.image("shoe", Icon.createWithResource(context, R.drawable.ic_shoe))
        }
        else -> null
    }

    override fun action(context: Context, id: String, action: String, value: Any?) {
        if (action == "reset") Steps.reset(context)
    }
}
```

This never runs on the main thread, so you can read files and databases. Be quick about it, though: someone's looking at it.

### 4. Register them

`AndroidManifest.xml`:

```xml
<queries>
    <!-- Only if you want to know about homescreens (step 5 and "Ask to be added"). -->
    <intent><action android:name="com.rigatoni534.betterwidgets.HOST" /></intent>
</queries>

<application>
    <provider
        android:name=".MyWidgets"
        android:authorities="${applicationId}.betterwidgets"
        android:exported="true">
        <intent-filter>
            <action android:name="com.rigatoni534.betterwidgets.PROVIDER" />
        </intent-filter>
        <meta-data
            android:name="com.rigatoni534.betterwidgets"
            android:resource="@xml/better_widgets" />
    </provider>
</application>
```

That's the registration. Your widgets are now in Hearth, under **Add widget**.

### 5. Say when something changed

```kotlin
BetterWidgets.changed(context, "steps")
```

The homescreen asks you again, if it's on screen. Call it whenever you like: it's cheap, and homescreens don't ask more than
a few times a second. Don't poll, and don't keep your app awake for it.

## The user says yes first

1. Your widgets are listed from your manifest. Your app isn't started for that.
2. The user picks one. The first time, the homescreen asks whether they allow your app, with its name and package.
3. Only then your provider is called.

Users can turn your app off again in **Hearth settings → Better Widgets**. If your app is ever replaced by one that's signed with
another key, they're asked again.

### Ask to be added

You can offer a widget from inside your app. The homescreen opens and asks; you can't add it yourself.

```kotlin
// Not on the main thread.
val host = BetterWidgets.hosts(context).values.firstOrNull()
if (host != null && BetterWidgets.status(context, host) != "blocked") BetterWidgets.requestAdd(activity, host, "steps")
```

## Who can read your widgets

Your provider is exported, so check who's calling. `BetterWidgetProvider` already does: it only answers **the homescreen that the
user picked**. To be stricter, or to let in more, change `allowed`:

```kotlin
override fun allowed(context: Context, app: String) = app == "com.rigatoni534.hearth"
```

Leave out anything you wouldn't put on a lock screen: people show others their phones.

## Music apps

What's playing needs no description. If your playback service is a [Media3](https://developer.android.com/media/media3/session/background-playback)
`MediaSessionService`, add one action to it:

```xml
<service android:name=".PlaybackService" android:exported="true" android:foregroundServiceType="mediaPlayback">
    <intent-filter>
        <action android:name="androidx.media3.session.MediaSessionService" />
        <action android:name="com.rigatoni534.coolintegration.PLAYER" />
    </intent-filter>
</service>
```

Hearth then has a widget with your app's song, cover, seek bar and buttons, and its colors can follow the cover. It can show
the lyrics too, lit up word by word: see [Lyrics](PROTOCOL.md#lyrics). This part is Better Together, which
[PastaPlayer](https://github.com/rigatoni534/PastaPlayer-Redux) uses.

## Make it a good one

- **Use names for colors** (`primary`, `muted`), not exact ones. They follow the user's wallpaper, and light and dark.
- **Show more with more room.** `size` is in dp. Under 130 dp high, one row is enough.
- **One thing per widget.** Two small ones are better than a crowded one.
- **Short words.** Long ones are cut off; `marquee = true` lets a title scroll.
- **Say what pictures are** with `describe`, for people who use a screen reader.

## Try it without a homescreen

```sh
adb shell content call --uri content://YOUR.APP.betterwidgets --method content --arg steps
```

`adb` isn't the homescreen, so allow it in debug builds: `override fun allowed(context: Context, app: String) = BuildConfig.DEBUG || super.allowed(context, app)`.
When something doesn't show up in Hearth, look at `adb logcat -s BetterWidgets`.
