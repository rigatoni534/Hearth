@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)

package com.rigatoni534.hearth.tv

import android.Manifest
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.panels.groupShape
import com.rigatoni534.hearth.ui.SearchField
import com.rigatoni534.hearth.ui.outlined
import com.rigatoni534.hearth.weather.AirCard
import com.rigatoni534.hearth.weather.AlertCard
import com.rigatoni534.hearth.weather.DaysCard
import com.rigatoni534.hearth.weather.Details
import com.rigatoni534.hearth.weather.HourGraph
import com.rigatoni534.hearth.weather.Line
import com.rigatoni534.hearth.weather.Place
import com.rigatoni534.hearth.weather.Shown
import com.rigatoni534.hearth.weather.SoonCard
import com.rigatoni534.hearth.weather.SunCard
import com.rigatoni534.hearth.weather.TempUnit
import com.rigatoni534.hearth.weather.Weather
import com.rigatoni534.hearth.weather.WeatherIcon
import com.rigatoni534.hearth.weather.WeatherPlace
import com.rigatoni534.hearth.weather.WeatherStore
import com.rigatoni534.hearth.weather.WeatherView
import com.rigatoni534.hearth.weather.clockText
import com.rigatoni534.hearth.weather.degrees
import com.rigatoni534.hearth.weather.fallsSoon
import com.rigatoni534.hearth.weather.overview
import com.rigatoni534.hearth.weather.scene
import com.rigatoni534.hearth.weather.speed
import kotlinx.coroutines.delay

/** The weather as an app of its own: a tab for each place, and everything there is to know below it. */
@Composable
internal fun TvWeather(seconds: FloatState, onGone: () -> Unit) = Over(onGone) {
    val context = LocalContext.current
    val store = context.hearth.weather
    val places = store.places
    var at by remember { mutableIntStateOf(places.indexOf(store.home.where).coerceAtLeast(0)) }
    var editing by remember { mutableStateOf(false) }
    LaunchedEffect(places) { places.forEach { store.of(it).refresh() } }
    val place = places.getOrNull(at.coerceAtMost(places.lastIndex)) ?: store.home.where
    val tabs = remember(places.size) { List(places.size) { FocusRequester() } }
    LaunchedEffect(Unit) { tabs.getOrNull(at)?.reach() }
    val shown = store.of(place)
    val weather = shown.weather
    val time = store.time
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        if (weather != null) Crossfade(place, animationSpec = tween(350), label = "place") { now ->
            store.of(now).weather?.let { w -> WeatherView(remember(w, time) { w.scene(time) }, seconds, Modifier.fillMaxSize(), lift = 200.dp) }
        }
        val surface = MaterialTheme.colorScheme.surface
        // The picture steps back for what's read further down.
        Box(Modifier.fillMaxSize().drawBehind {
            drawRect(Brush.horizontalGradient(listOf(Color(0x8C081226), Color(0x00081226)), endX = size.width * 0.65f))
            drawRect(surface, alpha = (scroll.value / (size.height * 0.5f)).coerceIn(0f, 1f) * 0.8f)
        })
        CompositionLocalProvider(LocalBringIntoViewSpec provides Roomy) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = SideRoom, vertical = TopRoom), Arrangement.spacedBy(16.dp)) {
                Row(
                    Modifier.wider(SideRoom).fillMaxWidth().horizontalScroll(rememberScrollState()).focusProperties { onEnter = { tabs.getOrNull(at)?.requestFocus() } }.focusGroup().padding(horizontal = SideRoom, vertical = 4.dp),
                    Arrangement.spacedBy(8.dp),
                ) {
                    places.forEachIndexed { i, one ->
                        Pill(
                            store.of(one).name, Modifier.focusRequester(tabs[i]).onFocusChanged { if (it.isFocused) at = i },
                            if (one == store.home.where) R.drawable.ms_home else if (one == WeatherPlace.Here) R.drawable.ic_place else null, on = i == at, role = Role.Tab,
                        ) { at = i }
                    }
                    Pill(if (places.isEmpty()) "Add a place" else "Places", icon = R.drawable.ic_list) { editing = true }
                }
                if (weather != null) Forecast(weather, shown, time, seconds) else Box(Modifier.fillMaxWidth().height(360.dp), contentAlignment = Alignment.Center) {
                    if (shown.trouble == null) LoadingIndicator(Modifier.size(72.dp))
                    else Text(if (shown.trouble == WeatherStore.Trouble.NoLocation) "Can't find this TV. Add a city." else "No connection. It tries again by itself.", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.headlineSmallEmphasized)
                }
            }
        }
    }
    if (editing) TvPlaces { editing = false }
}

/** Goes [by] past both sides, for rows that scroll: what's reached in them grows, and would be cut off at the edge. */
private fun Modifier.wider(by: Dp) = layout { it, room ->
    val more = by.roundToPx()
    val placed = it.measure(room.copy(minWidth = 0, maxWidth = room.maxWidth + 2 * more))
    layout((placed.width - 2 * more).coerceAtLeast(0), placed.height) { placed.place(-more, 0) }
}

/** What's reached ends up with some room around it, so it's clear there's more. */
internal val Roomy = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val room = containerSize * 0.12f
        // What belongs to it is mostly below: the graph under its tabs, the name under a picture.
        val below = containerSize * 0.32f
        return when {
            // Too tall for that: from its top.
            size > containerSize - room - below -> offset - room
            offset < room -> offset - room
            offset + size > containerSize - below -> offset + size - containerSize + below
            else -> 0f
        }
    }
}

@Composable
private fun Forecast(weather: Weather, at: WeatherStore.PlaceWeather, time: Long, seconds: FloatState) {
    val context = LocalContext.current
    val unit = context.hearth.prefs.weatherUnit
    val clock24 = DateFormat.is24HourFormat(context)
    val now = remember(weather, time) { weather.at(time) }
    val today = weather.day(time)
    val type = MaterialTheme.typography
    Column(Modifier.fillMaxWidth().height(232.dp)) {
        Line(weather.place.name, type.titleLargeEmphasized)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Line(unit.degrees(now.temp), type.displayLargeEmphasized.copy(fontSize = type.displayLargeEmphasized.fontSize * 1.5f))
            WeatherIcon(now.sky, now.day, Modifier.size(84.dp), light = false) { seconds.floatValue }
        }
        Line(remember(weather, time, clock24) { weather.overview(time, clock24) }, type.headlineMediumEmphasized)
        Line(
            listOfNotNull("Feels like ${unit.degrees(now.feels)}", today?.let { "High ${unit.degrees(it.high)}" }, today?.let { "Low ${unit.degrees(it.low)}" }, "Wind ${unit.speed(now.wind)}").joinToString("  ·  "),
            type.titleMedium, Modifier.padding(top = 4.dp),
        )
    }
    for (alert in weather.alerts.filter { it.until == null || it.until > time }) AlertCard(alert, weather, clock24)
    Hours(weather, time, unit, clock24)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
        Box(Modifier.weight(1.15f)) { DaysCard(weather, time, unit, clock24) }
        Column(Modifier.weight(1f), Arrangement.spacedBy(16.dp)) {
            if (weather.fallsSoon(time)) Stop { SoonCard(weather, time, clock24) }
            Stop { SunCard(weather, time, clock24) }
            weather.air?.let { Stop { AirCard(it) } }
        }
    }
    Stop { Details(weather, time, unit, columns = 4) }
    Text(
        "Weather data by Open-Meteo.com" + (if (weather.alerts.isNotEmpty()) ", warnings by the National Weather Service" else "") +
            "  ·  ${if (at.trouble == WeatherStore.Trouble.NoConnection) "No connection since" else "Updated"} ${weather.clockText(weather.readAt, clock24)}",
        Modifier.fillMaxWidth().padding(bottom = 12.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = type.bodyMedium, textAlign = TextAlign.Center,
    )
}

/** Somewhere the remote can stop, for what's only there to read. */
@Composable
private fun Stop(content: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Box(Modifier.fillMaxWidth().remote(source) { }.then(if (focused) Modifier.outlined(MaterialTheme.colorScheme.onSurface, RoundedCornerShape(28.dp), 3.dp) else Modifier)) { content() }
}

@Composable
private fun Hours(weather: Weather, time: Long, unit: TempUnit, clock24: Boolean) {
    var shown by remember { mutableStateOf(Shown.Temp) }
    val scheme = MaterialTheme.colorScheme
    val hours = remember(weather, time) { weather.hours.filter { it.time > time - 3600 }.take(16) }
    if (hours.size < 2) return
    Column(Modifier.fillMaxWidth().background(scheme.surfaceContainerHigh.copy(alpha = CardTint), RoundedCornerShape(28.dp)).padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Row(Modifier.focusRestorer().focusGroup(), Arrangement.spacedBy(8.dp)) {
            for (one in Shown.entries) Pill(one.label, on = one == shown, role = Role.RadioButton, height = 40.dp) { shown = one }
        }
        HourGraph(weather, hours, time, unit, clock24, shown, Modifier.fillMaxWidth())
    }
}

/** Which places there are, and a search for more. */
@Composable
internal fun TvPlaces(onGone: () -> Unit) = Over(onGone) {
    val hearth = LocalContext.current.hearth
    val store = hearth.weather
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val places = store.places
    var name by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<Place>?>(emptyList()) }
    var searched by remember { mutableStateOf("") }
    var refused by remember { mutableStateOf(false) }
    var typing by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    fun pick(place: WeatherPlace) {
        store.add(place)
        store.of(place).refresh()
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
        Column(Modifier.padding(top = TopRoom).width(660.dp).background(scheme.surfaceContainer, RoundedCornerShape(36.dp)).padding(24.dp), Arrangement.spacedBy(12.dp)) {
            Text(if (places.isEmpty()) "Where's your weather?" else "Your places", color = scheme.onSurface, style = type.headlineMediumEmphasized)
            SearchField(
                name, if (places.isEmpty()) "City or town" else "Add a city or town", { name = it }, {},
                Modifier.fillMaxWidth().focusRequester(first).onFocusChanged { typing = it.hasFocus }.then(if (typing) Modifier.outlined(scheme.primary, CircleShape, 3.dp) else Modifier),
            )
            val results = found
            when {
                results == null -> Text("No connection", color = scheme.onSurfaceVariant, style = type.bodyLarge)
                results.isEmpty() && searched.isNotEmpty() -> Text("Nothing called that", color = scheme.onSurfaceVariant, style = type.bodyLarge)
                results.isNotEmpty() -> Column(Modifier.height(224.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(3.dp)) {
                    results.forEachIndexed { i, p ->
                        Reachable({ pick(WeatherPlace.At(p)) }, Modifier.fillMaxWidth().height(48.dp), grow = 1.01f, shape = groupShape(i, results.size)) {
                            Text(p.name, Modifier.fillMaxWidth().padding(horizontal = 20.dp), scheme.onSurface, style = type.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                places.isNotEmpty() -> Column(Modifier.heightIn(max = 224.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(3.dp)) {
                    places.forEachIndexed { i, one ->
                        val home = one == store.home.where
                        val weather = store.of(one).weather
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Reachable({ store.moveTo(one) }, Modifier.weight(1f).height(52.dp), grow = 1.01f, shape = groupShape(i, places.size), role = Role.RadioButton) {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                                    Icon(painterResource(if (home) R.drawable.ms_home else R.drawable.ic_place), null, Modifier.size(22.dp), if (home) scheme.primary else scheme.onSurfaceVariant)
                                    Text(store.of(one).name, Modifier.weight(1f), scheme.onSurface, style = type.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (weather != null) Text(hearth.prefs.weatherUnit.degrees(weather.at(store.time).temp), color = scheme.onSurface, style = type.titleMediumEmphasized)
                                }
                            }
                            Reachable({ store.remove(one) }, Modifier.size(52.dp), grow = 1.06f, corner = 16.dp) { Icon(painterResource(R.drawable.ic_delete), "Remove ${store.of(one).name}", Modifier.size(22.dp), scheme.onSurfaceVariant) }
                        }
                    }
                }
            }
            if (places.isNotEmpty() && name.isEmpty()) Text("OK on a place shows it on the homescreen.", color = scheme.onSurfaceVariant, style = type.bodyMedium)
            if (WeatherPlace.Here !in places) {
                Pill("Use where this TV is", icon = R.drawable.ic_place) { if (store.canLocate) pick(WeatherPlace.Here) else ask.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }
                Text(if (refused) "Hearth isn't allowed to see where the TV is. Search for a city." else "Only about where it is, within a kilometer or so.", color = if (refused) scheme.error else scheme.onSurfaceVariant, style = type.bodyMedium)
            }
        }
    }
}
