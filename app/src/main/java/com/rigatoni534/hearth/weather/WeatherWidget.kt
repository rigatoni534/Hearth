@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.weather

import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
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
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.rigatoni534.hearth.ui.frosted
import com.rigatoni534.hearth.ui.pressSquish
import com.rigatoni534.hearth.ui.pressedCorner
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The weather on the homescreen: how warm it is and what's about to change, in front of a picture of
 * the season with the weather in it, or without [pictures] on glass, like PastaPlayer's. [effect] takes the place of
 * the real weather in the picture. It shows more the bigger it is. Tap it for the weather app.
 */
@Composable
fun WeatherWidget(store: WeatherStore, where: WeatherPlace, unit: TempUnit, pictures: Boolean, effect: Sky?, season: Season?, frost: Backdrop?, seconds: FloatState, modifier: Modifier = Modifier) {
    val press = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(pressedCorner(press, 28.dp, 40.dp))
    val at = store.of(where)
    val weather = at.weather
    val view = LocalView.current
    val bounds = remember { arrayOf(Rect.Zero) }
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { bounds[0] = it.boundsInRoot() }
            .pressSquish(press, 0.98f)
            .then(if (weather == null || !pictures) Modifier.frosted(frost, shape, MaterialTheme.colorScheme.surfaceContainerHigh) else Modifier)
            .clip(shape)
            .clickable(press, LocalIndication.current, role = Role.Button) { WeatherActivity.open(view, bounds[0], where) },
        contentAlignment = Alignment.Center,
    ) {
        if (weather == null) NoWeather(at, maxWidth, maxHeight)
        else WeatherFace(weather, store.time, unit, pictures, effect, season, seconds, maxWidth, maxHeight, at.name.takeIf { where != store.home.where })
    }
}

@Composable
private fun NoWeather(store: WeatherStore.PlaceWeather, w: Dp, h: Dp) {
    val small = w < 130.dp || h < 80.dp
    val waiting = store.trouble == null && store.where != WeatherPlace.None
    val text = when {
        waiting -> null
        store.trouble == WeatherStore.Trouble.NoConnection -> "No connection"
        store.trouble == WeatherStore.Trouble.NoLocation -> "Can't find your location"
        else -> "Pick a place for your weather"
    }
    Column(Modifier.padding(12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        if (waiting) LoadingIndicator(Modifier.size(48.dp)) else WeatherIcon(Sky.FewClouds, true, Modifier.size(if (small) 48.dp else 64.dp))
        if (text != null && !small) Text(text, style = MaterialTheme.typography.titleMediumEmphasized, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
    }
}

/** What's in the widget when it's [w] by [h]. */
@Composable
internal fun WeatherFace(weather: Weather, time: Long, unit: TempUnit, pictures: Boolean, effect: Sky?, season: Season?, seconds: FloatState, w: Dp, h: Dp, name: String? = null, notice: (@Composable () -> Unit)? = null) {
    val clock24 = DateFormat.is24HourFormat(LocalContext.current)
    val now = remember(weather, time) { weather.at(time) }
    val scene = remember(weather, time, effect, season) { sceneFor(weather, time, effect, season) }
    val overview = remember(weather, time, clock24) { weather.overview(time, clock24) }
    val today = remember(weather, time) { weather.day(time) }
    val large = w >= 240.dp && h >= 250.dp
    val light = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    if (!pictures) {
        // Only what falls or blows, in a colour that can be seen on the glass.
        val color = if (light) Color(0xFF4F6F9C) else Color.White
        val fx = remember(scene, color) { Effects(scene.sky, scene.light, scene.season, scene.wind, color, haze = 0.3f) }
        Canvas(Modifier.fillMaxSize().graphicsLayer()) { weatherEffects(fx, seconds.floatValue, density) }
    } else WeatherView(scene, seconds, Modifier.fillMaxSize(), lift = if (large) 100.dp else 0.dp)
    // The text stays easy to read, whatever comes by behind it.
    if (pictures) Box(Modifier.fillMaxSize().drawBehind { drawRect(shade(if (w < 200.dp && h < 130.dp || w < 130.dp) 0.5f else 0f)) })
    val type = MaterialTheme.typography
    val range = today?.let { "H ${unit.degrees(it.high)}  L ${unit.degrees(it.low)}" }
    val ink = if (pictures) null else MaterialTheme.colorScheme.onSurface
    @Composable
    fun Line(text: String, style: TextStyle, modifier: Modifier = Modifier, lines: Int = 1) = Line(text, style, modifier, lines, ink)
    val icon = @Composable { size: Dp -> WeatherIcon(now.sky, now.day, Modifier.size(size), light = !pictures && light) { seconds.floatValue } }
    when {
        w < 130.dp && h < 130.dp -> Column(Modifier.fillMaxSize().padding(6.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            icon(minOf(w, h) * 0.45f)
            Line(unit.degrees(now.temp), type.titleLargeEmphasized)
        }
        w < 130.dp -> Column(Modifier.fillMaxSize().padding(top = 12.dp), Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally) {
            icon(48.dp)
            Line(unit.degrees(now.temp), type.headlineMediumEmphasized)
            if (today != null) Line("${unit.degrees(today.high)} / ${unit.degrees(today.low)}", type.labelLarge)
        }
        h < 130.dp -> Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            icon(minOf(h * 0.6f, 60.dp))
            Column(Modifier.weight(1f)) {
                Line(unit.degrees(now.temp), if (h < 84.dp) type.titleLargeEmphasized else type.headlineMediumEmphasized)
                if (w >= 200.dp) Line(overview, type.bodyLargeEmphasized)
            }
        }
        w < 240.dp -> Column(Modifier.fillMaxSize().padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Line(unit.degrees(now.temp), type.displayMediumEmphasized)
                icon(48.dp)
            }
            Line(overview, type.titleMediumEmphasized, lines = 2)
            if (h >= 220.dp && range != null) Line(range, type.bodyMedium)
        }
        else -> Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Line(unit.degrees(now.temp), if (large) type.displayLargeEmphasized else type.displayMediumEmphasized)
                icon(if (large) 60.dp else 52.dp)
            }
            if (name != null) Line(name, type.labelLargeEmphasized, Modifier.width(w * 0.62f))
            // Next to what's on the right, not over it.
            Line(overview, if (w < 320.dp) type.titleMediumEmphasized else type.titleLargeEmphasized, Modifier.width(w * 0.62f), lines = 2)
            // A warning says more than the high and low do.
            if (notice != null) Box(Modifier.padding(top = 6.dp)) { notice() }
            else if (range != null && h >= 150.dp) Line("$range  ·  Feels ${unit.degrees(now.feels)}", type.bodyMediumEmphasized, Modifier.padding(top = 2.dp))
            if (large) {
                Box(Modifier.weight(1f))
                HourStrip(weather, time, unit, clock24, ink, ((w - 40.dp) / 58.dp).toInt())
            }
        }
    }
}

/** The coming hours, on a pane over the picture. */
@Composable
private fun HourStrip(weather: Weather, time: Long, unit: TempUnit, clock24: Boolean, ink: Color?, n: Int) {
    val type = MaterialTheme.typography
    Row(
        Modifier.fillMaxWidth().height(92.dp).background(if (ink == null) Color(0x52101C38) else ink.copy(alpha = 0.08f), RoundedCornerShape(24.dp)).padding(horizontal = 6.dp),
        Arrangement.SpaceEvenly, Alignment.CenterVertically,
    ) {
        for (hour in weather.hours.filter { it.time > time }.take(n)) Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally) {
            Text(hourName(weather, hour.time, clock24), style = type.labelMedium, color = (ink ?: Color.White).copy(alpha = 0.85f), maxLines = 1)
            if (ink == null) WeatherIcon(hour.sky, hour.day, Modifier.size(30.dp), light = false) else WeatherIcon(hour.sky, hour.day, Modifier.size(30.dp))
            Text(unit.degrees(hour.temp), style = type.labelLargeEmphasized, color = ink ?: Color.White, maxLines = 1)
        }
    }
}

internal fun hourName(weather: Weather, time: Long, clock24: Boolean): String = weather.clock(time).format(DateTimeFormatter.ofPattern(if (clock24) "HH" else "h a", Locale.getDefault()))

/** Darkest in the corner with the text, and gone before the picture's things. In a small widget the text is everywhere, so there it's at least [least]. */
private fun DrawScope.shade(least: Float) = Brush.radialGradient(
    listOf(0.42f, 0.34f, 0f).map { Color(0xFF081226).copy(alpha = maxOf(it, 0.42f * least)) }, Offset.Zero, maxOf(size.width * 0.72f, size.height * 0.6f),
)

/** White text over a picture, or text in [ink] on glass. */
@Composable
internal fun Line(text: String, style: TextStyle, modifier: Modifier = Modifier, lines: Int = 1, ink: Color? = null) =
    Text(text, modifier, ink ?: Color.White, style = style.copy(shadow = if (ink == null) TextShadow else null, lineHeight = if (style.fontSize > 40.sp) style.fontSize * 1.1f else style.lineHeight), maxLines = lines, overflow = TextOverflow.Ellipsis)

private val TextShadow = androidx.compose.ui.graphics.Shadow(Color(0x40081226), blurRadius = 8f)
