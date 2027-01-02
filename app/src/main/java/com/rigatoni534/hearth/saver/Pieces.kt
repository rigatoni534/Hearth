package com.rigatoni534.hearth.saver

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.rigatoni534.hearth.wallpaper.NaturePhoto
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

/** What a screensaver can show. The last two are only for TVs. */
enum class SaverPiece { Time, Weather, Song, Wifi, Cast }

/** What's behind it. */
enum class SaverBack(val label: String) {
    Black("Black"), Shapes("Shapes"), Nature("All nature"), Mountains("Mountains"), Forests("Forests"), Water("Water"), Night("Night sky");

    val photos: List<NaturePhoto>
        get() = when (this) {
            Black, Shapes -> emptyList()
            Nature -> NaturePhoto.All
            Mountains -> NaturePhoto.Mountains
            Forests -> NaturePhoto.Forests
            Water -> NaturePhoto.Water
            Night -> NaturePhoto.Night
        }
}

/** [content] [size] times as big, or nothing when that's 0. */
@Composable
fun Sized(size: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    if (size > 0f) CompositionLocalProvider(LocalDensity provides Density(density.density * size, density.fontScale), content)
}

/** The time, and again whenever the minute changes. */
@Composable
fun clock(pattern: String): String {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(60_000 - now % 60_000 + 20)
        }
    }
    return remember(now, pattern) { Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault())) }
}

@Composable
fun timePattern() = if (DateFormat.is24HourFormat(LocalContext.current)) "HH:mm" else "h:mm"
