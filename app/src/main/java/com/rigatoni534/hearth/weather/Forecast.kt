@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.weather

import android.Manifest
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.panels.Sheet
import com.rigatoni534.hearth.panels.groupShape
import com.rigatoni534.hearth.ui.SearchField
import com.rigatoni534.hearth.ui.SmallIcon
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import kotlinx.coroutines.delay

/** The whole forecast. With [picking] it starts at choosing where. */
@Composable
fun Forecast(store: WeatherStore, place: WeatherPlace, unit: TempUnit, frost: Backdrop?, picking: Boolean, onGone: () -> Unit) = Sheet(frost, full = true, onGone) { _ ->
    var choosing by remember { mutableStateOf(picking || place == WeatherPlace.None) }
    val weather = store.weather
    when {
        choosing -> PlacePicker(store) { store.moveTo(it); choosing = false }
        weather != null -> ForecastPage(weather, store.time, unit, store.trouble, rememberSeconds(true)) { choosing = true }
        else -> Column(Modifier.fillMaxWidth().weight(1f).padding(32.dp), Arrangement.spacedBy(20.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            val trouble = store.trouble
            if (trouble == null) LoadingIndicator(Modifier.size(64.dp))
            else {
                Text(
                    if (trouble == WeatherStore.Trouble.NoLocation) "Your location can't be found. Check that location is on, or pick a city." else "No connection. It tries again by itself.",
                    style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center,
                )
                Button({ store.refresh(force = true) }, shapes = ButtonDefaults.shapes()) { Text("Try again") }
                Button({ choosing = true }, shapes = ButtonDefaults.shapes(), colors = ButtonDefaults.filledTonalButtonColors()) { Text("Pick a city") }
            }
        }
    }
}

@Composable
private fun ColumnScope.PlacePicker(store: WeatherStore, onPick: (WeatherPlace) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    var name by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<Place>?>(emptyList()) }
    var searched by remember { mutableStateOf("") }
    var refused by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) onPick(WeatherPlace.Here) else refused = true }
    LaunchedEffect(name) {
        if (name.trim().length < 2) {
            found = emptyList()
            searched = ""
            return@LaunchedEffect
        }
        delay(350)
        found = store.search(name)
        searched = name
    }
    Text("Where's your weather?", Modifier.padding(horizontal = 20.dp).padding(bottom = 12.dp), scheme.onSurface, style = type.headlineSmallEmphasized)
    Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp)) {
        Button({ if (store.canLocate) onPick(WeatherPlace.Here) else ask.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Icon(painterResource(R.drawable.ic_place), null, Modifier.padding(end = 8.dp).size(24.dp))
            Text("Use my location", style = type.titleMedium)
        }
        Text(
            if (refused) "Hearth isn't allowed to see your location. Pick a city below, or allow it in Hearth's app info." else "Only about where you are, within a kilometer or so. Or pick a city:",
            Modifier.padding(horizontal = 8.dp), if (refused) scheme.error else scheme.onSurfaceVariant, style = type.bodyMedium,
        )
        SearchField(name, "City or town", { name = it }, {}, Modifier.fillMaxWidth())
    }
    val places = found
    LazyColumn(
        Modifier.fillMaxWidth().weight(1f).imePadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (places == null) item { Text("No connection", Modifier.padding(16.dp), scheme.onSurfaceVariant, style = type.bodyLarge) }
        else if (places.isEmpty() && searched.isNotEmpty()) item { Text("Nothing called that", Modifier.padding(16.dp), scheme.onSurfaceVariant, style = type.bodyLarge) }
        else itemsIndexed(places) { i, p ->
            Row(
                Modifier.fillMaxWidth().clip(groupShape(i, places.size)).background(scheme.surfaceContainerHighest.copy(alpha = 0.7f)).clickable(role = Role.Button) { onPick(WeatherPlace.At(p)) }.padding(16.dp),
                Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
            ) {
                SmallIcon(R.drawable.ic_place)
                Column {
                    Text(p.name.substringBefore(", "), style = type.titleMedium, color = scheme.onSurface)
                    p.name.substringAfter(", ", "").takeIf { it.isNotEmpty() }?.let { Text(it, style = type.bodyMedium, color = scheme.onSurfaceVariant) }
                }
            }
        }
    }
}

@Composable
internal fun ColumnScope.ForecastPage(weather: Weather, time: Long, unit: TempUnit, trouble: WeatherStore.Trouble?, seconds: androidx.compose.runtime.FloatState, onPlace: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val clock24 = DateFormat.is24HourFormat(LocalContext.current)
    val now = weather.at(time)
    val today = weather.day(time)
    val card = scheme.surfaceContainerHighest.copy(alpha = 0.7f)
    fun clock(t: Long) = weather.clock(t).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).let { if (clock24) DateTimeFormatter.ofPattern("HH:mm") else DateTimeFormatter.ofPattern("h:mm a") })
    LazyColumn(
        Modifier.fillMaxWidth().weight(1f),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Box(Modifier.fillMaxWidth().height(348.dp).clip(RoundedCornerShape(28.dp))) {
                val scene = remember(weather, time) { weather.scene(time) }
                WeatherView(scene, seconds, Modifier.fillMaxSize(), head = 196.dp)
                Box(Modifier.fillMaxSize().drawBehind { drawRect(Brush.verticalGradient(listOf(Color(0x4D081226), Color.Transparent), endY = size.height * 0.65f)) })
                Column(Modifier.padding(20.dp)) {
                    Row(
                        Modifier.clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Change the place", onClick = onPlace).background(Color(0x40101C38)).padding(start = 10.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
                    ) {
                        Icon(painterResource(R.drawable.ic_place), null, Modifier.size(20.dp), Color.White)
                        Text(weather.place.name.substringBefore(", "), style = type.titleSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Line(unit.degrees(now.temp), type.displayLargeEmphasized)
                        WeatherIcon(now.sky, now.day, Modifier.size(64.dp), light = false) { seconds.floatValue }
                    }
                    Line(weather.overview(time, clock24), type.titleLargeEmphasized, lines = 2)
                    Line("${now.sky.label}  ·  Feels like ${unit.degrees(now.feels)}", type.bodyLarge)
                }
            }
        }
        item { Hours(weather, time, unit, clock24, card) }
        item {
            val days = weather.days.filter { !it.date.isBefore(weather.clock(time).toLocalDate()) }
            val low = days.minOfOrNull { it.low } ?: 0.0
            val high = days.maxOfOrNull { it.high } ?: 1.0
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                days.forEachIndexed { i, day ->
                    Row(Modifier.fillMaxWidth().clip(groupShape(i, days.size)).background(card).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (day.date == today?.date) "Today" else day.date.dayOfWeek.getDisplayName(TextStyle.SHORT, LocalLocale.current.platformLocale), Modifier.width(56.dp), scheme.onSurface, style = type.titleMedium, maxLines = 1)
                        WeatherIcon(day.sky, true, Modifier.size(36.dp))
                        Text(if (day.chance >= 15) "${day.chance}%" else "", Modifier.width(48.dp), scheme.primary, style = type.labelLarge, textAlign = TextAlign.Center)
                        Text(unit.degrees(day.low), Modifier.width(40.dp), scheme.onSurfaceVariant, style = type.titleMedium, textAlign = TextAlign.End)
                        RangeBar(day, low, high, if (day.date == today?.date) now.temp else null, Modifier.weight(1f).height(10.dp).padding(horizontal = 10.dp))
                        Text(unit.degrees(day.high), Modifier.width(36.dp), scheme.onSurface, style = type.titleMediumEmphasized)
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Detail(R.drawable.ic_wind, "Wind", unit.speed(now.wind), "Gusts ${unit.speed(now.gusts)}", RoundedCornerShape(24.dp, 6.dp, 6.dp, 6.dp), card, Modifier.weight(1f))
                    Detail(R.drawable.ms_water_drop, "Humidity", "${now.humidity}%", if (now.humidity >= 70) "Damp" else if (now.humidity <= 30) "Dry" else "Comfortable", RoundedCornerShape(6.dp, 24.dp, 6.dp, 6.dp), card, Modifier.weight(1f))
                }
                if (today != null) Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    val uv = Math.round(today.uv)
                    Detail(R.drawable.ic_sun, "UV today", "$uv", if (uv >= 8) "Very high" else if (uv >= 6) "Wear sunscreen" else if (uv >= 3) "Moderate" else "Low", RoundedCornerShape(6.dp, 6.dp, 6.dp, 24.dp), card, Modifier.weight(1f))
                    val set = time in today.sunrise until today.sunset
                    val next = if (set) today.sunset else if (time < today.sunrise) today.sunrise else weather.day(time, 1)?.sunrise ?: today.sunrise
                    Detail(R.drawable.ic_sunrise, if (set) "Sunset" else "Sunrise", clock(next), if (set) "Rose at ${clock(today.sunrise)}" else "Set at ${clock(if (time < today.sunrise) weather.day(time, -1)?.sunset ?: today.sunset else today.sunset)}", RoundedCornerShape(6.dp, 6.dp, 24.dp, 6.dp), card, Modifier.weight(1f))
                }
            }
        }
        item {
            val links = LocalUriHandler.current
            Text(
                "Weather data by Open-Meteo.com\n${if (trouble == WeatherStore.Trouble.NoConnection) "No connection since" else "Updated"} ${clock(weather.readAt)}",
                Modifier.fillMaxWidth().clip(CircleShape).clickable(role = Role.Button) { runCatching { links.openUri("https://open-meteo.com/") } }.padding(12.dp),
                scheme.onSurfaceVariant, style = type.bodySmall, textAlign = TextAlign.Center,
            )
        }
    }
}

/** The next day, hour by hour, with the sunrise and the sunset where they belong. */
@Composable
private fun Hours(weather: Weather, time: Long, unit: TempUnit, clock24: Boolean, card: Color) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val hours = remember(weather, time) { weather.hours.filter { it.time > time - 3600 }.take(25) }
    val suns = remember(weather, time) { weather.days.flatMap { listOf(it.sunrise to "Sunrise", it.sunset to "Sunset") }.toMap() }
    LazyRow(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(card), contentPadding = PaddingValues(8.dp)) {
        items(hours) { hour ->
            Row {
                @Composable
                fun one(name: String, under: String, below: String, icon: @Composable () -> Unit) = Column(Modifier.width(60.dp).padding(vertical = 8.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
                    Text(name, style = type.labelLarge, color = scheme.onSurfaceVariant, maxLines = 1)
                    icon()
                    Text(under, style = type.titleMediumEmphasized, color = scheme.onSurface, maxLines = 1)
                    Text(below, style = type.labelMedium, color = scheme.primary, maxLines = 1)
                }
                one(if (hour.time <= time) "Now" else hourName(weather, hour.time, clock24), unit.degrees(hour.temp), if (hour.chance >= 15) "${hour.chance}%" else "") { WeatherIcon(hour.sky, hour.day, Modifier.size(36.dp)) }
                suns.entries.firstOrNull { it.key in maxOf(hour.time, time) until hour.time + 3600 }?.let { (at, what) ->
                    one(weather.clock(at).format(DateTimeFormatter.ofPattern(if (clock24) "HH:mm" else "h:mm")), what, "") {
                        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.ic_sunrise), null, Modifier.size(28.dp), Color(0xFFFFA63D)) }
                    }
                }
            }
        }
    }
}

/** Where a day's temperatures are between the coldest and the warmest of the week. A dot for [now]. */
@Composable
private fun RangeBar(day: Weather.Day, low: Double, high: Double, now: Double?, modifier: Modifier) {
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
    val dot = MaterialTheme.colorScheme.onSurface
    Canvas(modifier) {
        val r = CornerRadius(size.height / 2)
        fun x(t: Double) = ((t - low) / (high - low).coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f) * (size.width - size.height)
        drawRoundRect(track, cornerRadius = r)
        drawRoundRect(Brush.horizontalGradient(listOf(warmth(day.low), warmth(day.high)), x(day.low), x(day.high) + size.height), Offset(x(day.low), 0f), Size(x(day.high) - x(day.low) + size.height, size.height), r)
        if (now != null) drawCircle(dot, size.height * 0.32f, Offset(x(now) + size.height / 2, size.height / 2))
    }
}

private fun warmth(celsius: Double): Color {
    val steps = listOf(-10.0 to Color(0xFF7C8CFF), 0.0 to Color(0xFF58B4FF), 10.0 to Color(0xFF4FD0B8), 20.0 to Color(0xFFFFC94D), 30.0 to Color(0xFFFF8A3D), 38.0 to Color(0xFFF0504A))
    val i = steps.indexOfLast { it.first <= celsius }
    if (i < 0) return steps.first().second
    if (i == steps.lastIndex) return steps.last().second
    val (a, b) = steps[i] to steps[i + 1]
    return androidx.compose.ui.graphics.lerp(a.second, b.second, ((celsius - a.first) / (b.first - a.first)).toFloat())
}

@Composable
private fun Detail(@DrawableRes icon: Int, name: String, value: String, about: String, shape: RoundedCornerShape, card: Color, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier.clip(shape).background(card).padding(16.dp), Arrangement.spacedBy(2.dp)) {
        Row(Modifier.padding(bottom = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            SmallIcon(icon)
            Text(name, style = MaterialTheme.typography.titleSmall, color = scheme.onSurfaceVariant)
        }
        Text(value, style = MaterialTheme.typography.headlineSmallEmphasized, color = scheme.onSurface, maxLines = 1)
        Text(about, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
