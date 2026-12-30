@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.tv

import android.Manifest
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.panels.groupShape
import com.rigatoni534.hearth.ui.SearchField
import com.rigatoni534.hearth.ui.outlined
import com.rigatoni534.hearth.weather.Line
import com.rigatoni534.hearth.weather.Place
import com.rigatoni534.hearth.weather.WeatherIcon
import com.rigatoni534.hearth.weather.WeatherPlace
import com.rigatoni534.hearth.weather.WeatherView
import com.rigatoni534.hearth.weather.degrees
import com.rigatoni534.hearth.weather.hourName
import com.rigatoni534.hearth.weather.overview
import com.rigatoni534.hearth.weather.sceneFor
import com.rigatoni534.hearth.weather.speed
import java.time.format.TextStyle
import kotlinx.coroutines.delay

private val Pane = Color(0x66101C38)

/** The forecast, over the whole TV. */
@Composable
internal fun TvForecast(seconds: FloatState, onPlace: () -> Unit, onGone: () -> Unit) = Over(onGone) {
    val context = LocalContext.current
    val prefs = context.hearth.prefs
    val store = context.hearth.weather
    val weather = store.weather ?: return@Over
    val time = store.time
    val unit = prefs.weatherUnit
    val clock24 = DateFormat.is24HourFormat(context)
    val now = remember(weather, time) { weather.at(time) }
    val type = MaterialTheme.typography
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.reach() }
    Box(Modifier.fillMaxSize()) {
        WeatherView(remember(weather, time, prefs.weatherEffect) { sceneFor(weather, time, prefs.weatherEffect) }, seconds, Modifier.fillMaxSize(), lift = 200.dp)
        Column(
            Modifier.fillMaxSize().drawBehind { drawRect(Brush.horizontalGradient(listOf(Color(0x8C081226), Color(0x00081226)), endX = size.width * 0.65f)) }
                .padding(horizontal = SideRoom, vertical = TopRoom),
        ) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Line(weather.place.name, type.titleLargeEmphasized)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Line(unit.degrees(now.temp), type.displayLargeEmphasized.copy(fontSize = type.displayLargeEmphasized.fontSize * 1.5f))
                        WeatherIcon(now.sky, now.day, Modifier.size(84.dp), light = false) { seconds.floatValue }
                    }
                    Line(remember(weather, time, clock24) { weather.overview(time, clock24) }, type.headlineMediumEmphasized)
                    Line(
                        listOfNotNull("Feels ${unit.degrees(now.feels)}", "Wind ${unit.speed(now.wind)}", "Humidity ${now.humidity}%", weather.day(time)?.let { "UV ${Math.round(it.uv)}" }).joinToString("  ·  "),
                        type.titleMedium, Modifier.padding(top = 4.dp),
                    )
                }
                Pill("Change place", Modifier.focusRequester(first), R.drawable.ic_place) { onPlace() }
            }
            Box(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth().height(98.dp).background(Pane, RoundedCornerShape(28.dp)).padding(horizontal = 10.dp), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                for (hour in weather.hours.filter { it.time > time }.take(12)) Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally) {
                    Text(hourName(weather, hour.time, clock24), color = Color.White.copy(alpha = 0.85f), style = type.labelLarge, maxLines = 1)
                    WeatherIcon(hour.sky, hour.day, Modifier.size(34.dp), light = false)
                    Text(unit.degrees(hour.temp), color = Color.White, style = type.titleMediumEmphasized, maxLines = 1)
                }
            }
            val today = weather.clock(time).toLocalDate()
            val locale = LocalConfiguration.current.locales[0]
            Row(Modifier.fillMaxWidth().padding(top = 10.dp).height(92.dp).background(Pane, RoundedCornerShape(28.dp)).padding(horizontal = 10.dp), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                for (day in weather.days.filter { it.date >= today }.take(7)) Row(Modifier.weight(1f), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                    WeatherIcon(day.sky, true, Modifier.size(38.dp), light = false)
                    Column {
                        Text(if (day.date == today) "Today" else day.date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale), color = Color.White.copy(alpha = 0.85f), style = type.labelLarge, maxLines = 1)
                        Text(unit.degrees(day.high), color = Color.White, style = type.titleMediumEmphasized, maxLines = 1)
                        Text(unit.degrees(day.low), color = Color.White.copy(alpha = 0.7f), style = type.bodyMedium, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** Where the weather's from: a search, or about where the TV is. */
@Composable
internal fun TvPlaces(onGone: () -> Unit) = Over(onGone) {
    val store = LocalContext.current.hearth.weather
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    var name by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<Place>?>(emptyList()) }
    var searched by remember { mutableStateOf("") }
    var refused by remember { mutableStateOf(false) }
    var typing by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    fun pick(place: WeatherPlace) {
        store.moveTo(place)
        onGone()
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) pick(WeatherPlace.Here) else refused = true }
    LaunchedEffect(Unit) { first.reach() }
    LaunchedEffect(name) {
        if (name.trim().length < 2) {
            found = emptyList()
            searched = ""
            return@LaunchedEffect
        }
        delay(400)
        found = store.search(name)
        searched = name
    }
    // At the top: the keyboard comes up from below.
    Box(Modifier.fillMaxSize().background(scheme.scrim.copy(alpha = 0.6f)), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.padding(top = TopRoom).width(620.dp).background(scheme.surfaceContainer, RoundedCornerShape(36.dp)).padding(24.dp), Arrangement.spacedBy(12.dp)) {
            Text("Where's your weather?", color = scheme.onSurface, style = type.headlineMediumEmphasized)
            SearchField(
                name, "City or town", { name = it }, {},
                Modifier.fillMaxWidth().focusRequester(first).onFocusChanged { typing = it.hasFocus }.then(if (typing) Modifier.outlined(scheme.primary, CircleShape, 3.dp) else Modifier),
            )
            val places = found
            when {
                places == null -> Text("No connection", color = scheme.onSurfaceVariant, style = type.bodyLarge)
                places.isEmpty() && searched.isNotEmpty() -> Text("Nothing called that", color = scheme.onSurfaceVariant, style = type.bodyLarge)
                places.isNotEmpty() -> Column(Modifier.height(224.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(3.dp)) {
                    places.forEachIndexed { i, p ->
                        Reachable({ pick(WeatherPlace.At(p)) }, Modifier.fillMaxWidth().height(48.dp), grow = 1.01f, shape = groupShape(i, places.size)) {
                            Text(p.name, Modifier.fillMaxWidth().padding(horizontal = 20.dp), scheme.onSurface, style = type.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Pill("Use where this TV is", icon = R.drawable.ic_place) { if (store.canLocate) pick(WeatherPlace.Here) else ask.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }
            Text(if (refused) "Hearth isn't allowed to see where the TV is. Search for a city." else "Only about where it is, within a kilometer or so.", color = if (refused) scheme.error else scheme.onSurfaceVariant, style = type.bodyMedium)
        }
    }
}
