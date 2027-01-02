@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.weather

import android.text.format.DateFormat
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.ui.frosted
import com.rigatoni534.hearth.ui.pressSquish
import com.rigatoni534.hearth.ui.pressedCorner

/** Hearth's own weather widgets. [cells] is how big they start: wide as the screen, or half of it, by so many parts of 12 of its height. */
enum class WeatherWidgets(val key: String, val label: String, val about: String, val wide: Boolean, val tall: Int) {
    Now("weather", "Weather", "How it is outside and what's coming, in a picture that changes with the season.", true, 4),
    Hours("weather:hours", "Hour by hour", "The day's temperatures and rain, as a line.", true, 3),
    Days("weather:days", "Coming days", "Up to ten days ahead, with their highs and lows.", true, 4),
    Sun("weather:sun", "Sun and moon", "Where the sun is on its way, and the moon at night.", false, 3),
    Places("weather:places", "Your places", "The weather in all of them, next to each other.", true, 3);

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key }
    }
}

/** One of [WeatherWidgets] besides the picture one, on glass. [where] is what it's about. */
@Composable
fun WeatherPane(kind: WeatherWidgets, store: WeatherStore, where: WeatherPlace, unit: TempUnit, frost: Backdrop?, modifier: Modifier = Modifier) {
    val press = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(pressedCorner(press, 28.dp, 40.dp))
    val view = LocalView.current
    val bounds = remember { arrayOf(Rect.Zero) }
    val at = store.of(where)
    val weather = at.weather
    BoxWithConstraints(
        modifier.fillMaxSize().onGloballyPositioned { bounds[0] = it.boundsInRoot() }.pressSquish(press, 0.98f).frosted(frost, shape, MaterialTheme.colorScheme.surfaceContainerHigh).clip(shape)
            .clickable(press, LocalIndication.current, role = Role.Button) { WeatherActivity.open(view, bounds[0], where) },
        contentAlignment = Alignment.Center,
    ) {
        val named = where != store.home.where
        when {
            kind == WeatherWidgets.Places -> if (store.places.isEmpty()) Nothing() else PlacesFace(store, unit, maxHeight) { WeatherActivity.open(view, bounds[0], it) }
            weather == null -> Nothing(if (at.trouble != null) "No connection" else null)
            kind == WeatherWidgets.Hours -> HoursFace(weather, at.name.takeIf { named }, store.time, unit, maxWidth, maxHeight)
            kind == WeatherWidgets.Days -> DaysFace(weather, at.name.takeIf { named }, store.time, unit, maxWidth, maxHeight)
            else -> SunFace(weather, store.time, maxWidth, maxHeight)
        }
    }
}

@Composable
private fun Nothing(text: String? = "Pick a place for your weather") = Column(Modifier.padding(12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
    WeatherIcon(Sky.FewClouds, true, Modifier.size(48.dp))
    if (text != null) Text(text, style = MaterialTheme.typography.titleSmallEmphasized, color = MaterialTheme.colorScheme.onSurface, maxLines = 2)
}

@Composable
private fun Title(name: String?) {
    if (name != null) Text(name, Modifier.padding(horizontal = 16.dp).padding(bottom = 4.dp), MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmallEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun HoursFace(weather: Weather, name: String?, time: Long, unit: TempUnit, w: Dp, h: Dp) {
    val n = (w / 54.dp).toInt().coerceIn(2, 14)
    // A wide one goes further, and not only closer together.
    val step = if (n >= 6) 2 else 1
    val hours = remember(weather, time, n) { weather.hours.filter { it.time > time - 3600 }.filterIndexed { i, _ -> i % step == 0 }.take(n) }
    if (hours.size < 2) return Nothing("No forecast right now")
    val clock24 = DateFormat.is24HourFormat(LocalContext.current)
    val room = h - 24.dp - 92.dp - (if (name != null) 24.dp else 0.dp) - (if (hours.any { it.chance >= 15 }) 18.dp else 0.dp)
    Column(Modifier.fillMaxSize().padding(vertical = 12.dp), Arrangement.Center) {
        Title(name)
        HourGraph(weather, hours, time, unit, clock24, Shown.Temp, Modifier.fillMaxWidth().padding(horizontal = 6.dp), graph = room.coerceIn(18.dp, 120.dp))
    }
}

@Composable
private fun DaysFace(weather: Weather, name: String?, time: Long, unit: TempUnit, w: Dp, h: Dp) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val today = weather.clock(time).toLocalDate()
    val days = remember(weather, today) { weather.days.filter { !it.date.isBefore(today) } }
    if (days.isEmpty()) return Nothing("No forecast right now")
    if (h < 150.dp) Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        for (day in days.take((w / 56.dp).toInt().coerceAtLeast(1))) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(dayName(day.date, day.date == today), style = type.labelLarge, color = scheme.onSurfaceVariant, maxLines = 1)
            WeatherIcon(day.sky, true, Modifier.size(if (h < 90.dp) 28.dp else 36.dp))
            Text(unit.degrees(day.high), style = type.titleMediumEmphasized, color = scheme.onSurface, maxLines = 1)
            if (h >= 100.dp) Text(unit.degrees(day.low), style = type.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1)
        }
    } else {
        val n = ((h - 24.dp - if (name != null) 24.dp else 0.dp) / 34.dp).toInt().coerceIn(1, days.size)
        val shown = days.take(n)
        Column(Modifier.fillMaxSize().padding(vertical = 12.dp), Arrangement.SpaceEvenly) {
            Title(name)
            for (day in shown) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(dayName(day.date, day.date == today), Modifier.width(52.dp), scheme.onSurface, style = type.titleSmallEmphasized, maxLines = 1)
                WeatherIcon(day.sky, true, Modifier.size(28.dp))
                if (w >= 280.dp) Text(if (day.chance >= 15) "${day.chance}%" else "", Modifier.width(44.dp).padding(start = 8.dp), scheme.primary, style = type.labelLarge, maxLines = 1)
                if (w >= 220.dp) {
                    Text(unit.degrees(day.low), Modifier.width(40.dp), scheme.onSurfaceVariant, style = type.titleSmall, maxLines = 1, textAlign = TextAlign.End)
                    RangeBar(day, shown.minOf { it.low }, shown.maxOf { it.high }, if (day.date == today) weather.at(time).temp else null, Modifier.weight(1f).height(8.dp).padding(horizontal = 8.dp))
                } else Box(Modifier.weight(1f))
                Text(unit.degrees(day.high), style = type.titleSmallEmphasized, color = scheme.onSurface, maxLines = 1)
            }
        }
    }
}

@Composable
private fun SunFace(weather: Weather, time: Long, w: Dp, h: Dp) {
    val today = weather.day(time) ?: return Nothing("No forecast right now")
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val clock24 = DateFormat.is24HourFormat(LocalContext.current)
    val up = time in today.sunrise until today.sunset
    val next = if (up) today.sunset else if (time < today.sunrise) today.sunrise else weather.day(time, 1)?.sunrise ?: today.sunrise
    val small = w < 130.dp || h < 110.dp
    Column(Modifier.fillMaxSize().padding(if (small) 8.dp else 14.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        if (up) SunArc(today, time, Modifier.fillMaxWidth().weight(1f))
        else Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { Moon(moonOn(today.date), Modifier.size(minOf(w, h) * 0.42f)) }
        Text(weather.clockText(next, clock24), style = if (small) type.titleMediumEmphasized else type.titleLargeEmphasized, color = scheme.onSurface, maxLines = 1)
        if (!small) Text(if (up) "Sunset" else if (h >= 150.dp) "Sunrise · ${moonName(moonOn(today.date)).lowercase()}" else "Sunrise", style = type.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PlacesFace(store: WeatherStore, unit: TempUnit, h: Dp, onOpen: (WeatherPlace) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val clock24 = DateFormat.is24HourFormat(LocalContext.current)
    val shown = store.places.take(((h - 16.dp) / 48.dp).toInt().coerceAtLeast(1))
    Column(Modifier.fillMaxSize().padding(vertical = 8.dp), Arrangement.SpaceEvenly) {
        for (place in shown) {
            val at = store.of(place)
            val weather = at.weather
            Row(Modifier.fillMaxWidth().weight(1f).clickable(role = Role.Button) { onOpen(place) }.padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                val now = weather?.at(store.time)
                WeatherIcon(now?.sky ?: Sky.FewClouds, now?.day ?: true, Modifier.size(32.dp))
                Column(Modifier.weight(1f)) {
                    Text(at.name, style = type.titleSmallEmphasized, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (weather == null) (if (at.trouble != null) "No connection" else "Loading") else "${weather.clockText(store.time, clock24)} · ${now!!.sky.label}", style = type.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (now != null) Text(unit.degrees(now.temp), style = type.titleLargeEmphasized, color = scheme.onSurface)
            }
        }
    }
}
