# Hearth

Hearth is an Android homescreen app built with Material 3 Expressive (M3E) and designed to integrate closely with [my other apps](https://github.com/rigatoni534?tab=repositories).

## Goals

- **A full homescreen:** Hearth replaces your default Android launcher.
- **Material 3 Expressive:** M3E shapes, motion, color and type throughout.
- **Close app integration:** my other apps work as part of the homescreen, beyond just having an icon on it.

## Better Widgets

Any app can put a live widget on Hearth's homescreen, and the user always decides whether it gets there. The [betterwidgets branch](https://github.com/rigatoni534/Hearth/tree/betterwidgets) has the protocol, a helper to copy into your app, and an example.

## Install

Get the newest one from [Releases](https://github.com/rigatoni534/Hearth/releases/latest): `Hearth-<version>.apk` for phones and tablets, `Hearth-TV-<version>.apk` for Android TV and Google TV. After that Hearth finds new versions by itself.

### Give the whole phone your color

Hearth can set the phone's Material You colors by swapping its wallpaper. To set them without touching the wallpaper, allow it once from a computer with USB debugging:

```
adb shell pm grant com.rigatoni534.hearth android.permission.WRITE_SECURE_SETTINGS
```
