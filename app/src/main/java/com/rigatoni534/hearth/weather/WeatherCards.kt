@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.weather

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.panels.groupShape
import com.rigatoni534.hearth.ui.Choices
import com.rigatoni534.hearth.ui.SmallIcon
import com.rigatoni534.hearth.ui.outlined
import java.time.LocalDate
import java.time.format.TextStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/* What the weather app's pages are made of. */

/** A group of its own, with its name on top. */
@Composable
private fun Card(@DrawableRes icon: Int, name: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(vertical = 16.dp), Arrangement.spacedBy(12.dp)) {
        Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            SmallIcon(icon)
            Text(name, style = MaterialTheme.typography.titleMediumEmphasized, color = MaterialTheme.colorScheme.onSurface)
        }
        content()
    }

// ---- Warnings ----

/** Opens and closes with a tap. With a remote or a keyboard, a line around it shows it's the one that's reached. */
@Composable
private fun Modifier.opens(shape: RoundedCornerShape, label: String, onOpen: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val reached by source.collectIsFocusedAsState()
    return then(if (reached) Modifier.outlined(MaterialTheme.colorScheme.onSurface, shape, 3.dp) else Modifier)
        .clickable(source, LocalIndication.current, role = Role.Button, onClickLabel = label, onClick = onOpen)
}

@Composable
internal fun AlertCard(alert: Alert, weather: Weather, clock24: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val motion = MaterialTheme.motionScheme
    var open by rememberSaveable { mutableStateOf(false) }
    val color = if (alert.severe) scheme.errorContainer else scheme.tertiaryContainer
    val ink = if (alert.severe) scheme.onErrorContainer else scheme.onTertiaryContainer
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(color).opens(RoundedCornerShape(28.dp), if (open) "Close" else "Read it") { open = !open }.padding(20.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_warning), null, Modifier.size(28.dp), ink)
            Column(Modifier.weight(1f)) {
                Text(alert.title, style = type.titleLargeEmphasized, color = ink)
                val until = alert.until?.let { t -> "Until " + weather.clock(t).let { at -> (if (at.toLocalDate() == weather.clock(weather.readAt).toLocalDate()) "" else at.dayOfWeek.getDisplayName(TextStyle.SHORT, java.util.Locale.getDefault()) + " ") + weather.clockText(t, clock24) } }
                if (until != null) Text(until, style = type.bodyMedium, color = ink)
            }
        }
        AnimatedVisibility(open, enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()), exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())) {
            Column(Modifier.padding(top = 16.dp), Arrangement.spacedBy(12.dp)) {
                if (alert.todo.isNotEmpty()) Text(alert.todo, style = type.bodyLargeEmphasized, color = ink)
                if (alert.about.isNotEmpty()) Text(alert.about, style = type.bodyMedium, color = ink)
                if (alert.from.isNotEmpty()) Text(alert.from, style = type.labelLarge, color = ink)
            }
        }
    }
}

// ---- The next two hours ----

internal fun Weather.soon(time: Long) = quarters.filter { it.time + 900 > time }.take(12)

/** Something falls within three hours, or is falling now. */
internal fun Weather.fallsSoon(time: Long) = soon(time).let { it.size >= 4 && it.any { q -> q.falling >= 0.1 } }

@Composable
internal fun SoonCard(weather: Weather, time: Long, clock24: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val soon = weather.soon(time)
    val most = soon.maxOf { it.falling }.coerceAtLeast(1.5)
    val snow = soon.any { it.sky.snowy }
    Card(if (snow) R.drawable.ms_ac_unit else R.drawable.ic_rain, if (snow) "Snow in the next hours" else "Rain in the next hours") {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(88.dp).semantics { contentDescription = weather.overview(time, clock24) }, Arrangement.spacedBy(4.dp), Alignment.Bottom) {
            for (q in soon) {
                val part = (q.falling / most).toFloat().coerceIn(0f, 1f)
                Box(Modifier.weight(1f).height((8 + 80 * part).dp).background(if (q.falling < 0.05) scheme.surfaceContainerHighest else lerp(scheme.primaryContainer, scheme.primary, part), RoundedCornerShape(50)))
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.SpaceBetween) {
            for (i in listOf(0, soon.size / 2, soon.lastIndex)) Text(if (i == 0) "Now" else weather.clockText(soon[i].time, clock24), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        }
    }
}

// ---- Hours ----

internal enum class Shown(val label: String) { Temp("Temp"), Rain("Rain"), Wind("Wind"), Sun("UV") }

private val HourWidth = 60.dp

@Composable
internal fun HoursCard(weather: Weather, time: Long, unit: TempUnit, clock24: Boolean) {
    var shown by rememberSaveable { mutableStateOf(Shown.Temp) }
    val hours = remember(weather, time) { weather.hours.filter { it.time > time - 3600 }.take(36) }
    if (hours.size < 2) return
    Card(R.drawable.ic_timer, "Hour by hour") {
        Choices(Shown.entries, shown, { it.label }, { shown = it }, Modifier.padding(horizontal = 16.dp))
        Column(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
            HourGraph(weather, hours, time, unit, clock24, shown, Modifier.width(HourWidth * hours.size))
        }
    }
}

/** [hours] next to each other, with a line or bars of what's [shown]. [ink] is for over a picture or glass. */
@Composable
internal fun HourGraph(weather: Weather, hours: List<Weather.Hour>, time: Long, unit: TempUnit, clock24: Boolean, shown: Shown, modifier: Modifier, graph: Dp = 64.dp, light: Boolean? = null) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    fun value(h: Weather.Hour) = when (shown) {
        Shown.Temp -> h.temp
        Shown.Rain -> h.chance.toDouble()
        Shown.Wind -> h.wind
        Shown.Sun -> h.more.uv
    }
    fun text(h: Weather.Hour) = when (shown) {
        Shown.Temp -> unit.degrees(h.temp)
        Shown.Rain -> "${h.chance}%"
        Shown.Wind -> unit.speed(h.wind).substringBefore(' ')
        Shown.Sun -> "${Math.round(h.more.uv)}"
    }
    fun color(h: Weather.Hour) = when (shown) {
        Shown.Temp -> warmth(h.temp)
        Shown.Rain -> Color(0xFF58A6FF)
        Shown.Wind -> lerp(Color(0xFF6FD3C1), Color(0xFFB07CFF), (h.wind / 60).toFloat().coerceIn(0f, 1f))
        Shown.Sun -> uvColor(h.more.uv)
    }
    val low = when (shown) { Shown.Temp -> hours.minOf { it.temp }; else -> 0.0 }
    val high = when (shown) { Shown.Temp -> maxOf(hours.maxOf { it.temp }, low + 4); Shown.Rain -> 100.0; Shown.Wind -> maxOf(hours.maxOf { it.wind }, 20.0); Shown.Sun -> maxOf(hours.maxOf { it.more.uv }, 6.0) }
    Column(modifier) {
        Row(Modifier.fillMaxWidth()) {
            for (h in hours) Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
                Text(if (h.time <= time) "Now" else hourName(weather, h.time, clock24), style = type.labelLarge, color = scheme.onSurfaceVariant, maxLines = 1)
                if (shown == Shown.Wind) Icon(painterResource(R.drawable.ic_up), compass(h.more.from), Modifier.size(32.dp).padding(4.dp).graphicsLayer { rotationZ = h.more.from + 180f }, scheme.onSurface)
                else if (light == null) WeatherIcon(h.sky, h.day, Modifier.size(32.dp)) else WeatherIcon(h.sky, h.day, Modifier.size(32.dp), light = light)
            }
        }
        Canvas(Modifier.fillMaxWidth().height(graph).padding(vertical = 8.dp)) {
            val step = size.width / hours.size
            fun at(i: Int) = Offset(step * (i + 0.5f), size.height * (1 - ((value(hours[i]) - low) / (high - low)).toFloat().coerceIn(0f, 1f)))
            if (shown == Shown.Rain || shown == Shown.Sun) {
                for (i in hours.indices) {
                    val w = step * 0.42f
                    val top = at(i).y.coerceAtMost(size.height - w * 0.3f)
                    drawRoundRect(scheme.onSurface.copy(alpha = 0.06f), Offset(step * (i + 0.5f) - w / 2, 0f), Size(w, size.height), CornerRadius(w / 2))
                    if (value(hours[i]) > 0.4) drawRoundRect(color(hours[i]), Offset(step * (i + 0.5f) - w / 2, top), Size(w, size.height - top), CornerRadius(w / 2))
                }
            } else {
                val line = Path().apply {
                    moveTo(at(0).x, at(0).y)
                    for (i in 1..hours.lastIndex) {
                        val a = at(i - 1)
                        val b = at(i)
                        cubicTo((a.x + b.x) / 2, a.y, (a.x + b.x) / 2, b.y, b.x, b.y)
                    }
                }
                val colors = Brush.horizontalGradient(hours.map(::color), at(0).x, at(hours.lastIndex).x)
                val under = Path().apply {
                    addPath(line)
                    lineTo(at(hours.lastIndex).x, size.height)
                    lineTo(at(0).x, size.height)
                    close()
                }
                drawPath(under, colors, alpha = 0.18f)
                drawPath(line, colors, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
                drawCircle(scheme.surface, 7.dp.toPx(), at(0))
                drawCircle(color(hours[0]), 5.dp.toPx(), at(0))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            for (h in hours) Text(text(h), Modifier.weight(1f), scheme.onSurface, style = type.titleSmallEmphasized, maxLines = 1, textAlign = TextAlign.Center)
        }
        if (shown == Shown.Temp && hours.any { it.chance >= 15 }) Row(Modifier.fillMaxWidth()) {
            for (h in hours) Text(if (h.chance >= 15) "${h.chance}%" else "", Modifier.weight(1f), scheme.primary, style = type.labelMedium, maxLines = 1, textAlign = TextAlign.Center)
        }
    }
}

internal fun uvColor(uv: Double): Color = when {
    uv < 3 -> Color(0xFF5FC46B)
    uv < 6 -> Color(0xFFF2C230)
    uv < 8 -> Color(0xFFF58A2E)
    uv < 11 -> Color(0xFFE6494B)
    else -> Color(0xFF9B5DE0)
}

internal fun warmth(celsius: Double): Color {
    val steps = listOf(-10.0 to Color(0xFF7C8CFF), 0.0 to Color(0xFF58B4FF), 10.0 to Color(0xFF4FD0B8), 20.0 to Color(0xFFFFC94D), 30.0 to Color(0xFFFF8A3D), 38.0 to Color(0xFFF0504A))
    val i = steps.indexOfLast { it.first <= celsius }
    if (i < 0) return steps.first().second
    if (i == steps.lastIndex) return steps.last().second
    val (a, b) = steps[i] to steps[i + 1]
    return lerp(a.second, b.second, ((celsius - a.first) / (b.first - a.first)).toFloat())
}

// ---- Days ----

@Composable
internal fun DaysCard(weather: Weather, time: Long, unit: TempUnit, clock24: Boolean) {
    val today = weather.clock(time).toLocalDate()
    val days = weather.days.filter { !it.date.isBefore(today) }
    if (days.isEmpty()) return
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        days.forEachIndexed { i, day ->
            val name = "${day.date}"
            DayRow(weather, day, days, day.date == today, weather.at(time).temp, unit, clock24, open == name, groupShape(i, days.size)) { open = if (open == name) null else name }
        }
    }
}

@Composable
private fun DayRow(weather: Weather, day: Weather.Day, all: List<Weather.Day>, today: Boolean, now: Double, unit: TempUnit, clock24: Boolean, open: Boolean, shape: RoundedCornerShape, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val motion = MaterialTheme.motionScheme
    Column(Modifier.fillMaxWidth().clip(shape).background(scheme.surfaceContainerHigh).opens(shape, if (open) "Close" else "More about this day", onOpen)) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(dayName(day.date, today), Modifier.width(56.dp), scheme.onSurface, style = type.titleMedium, maxLines = 1)
            WeatherIcon(day.sky, true, Modifier.size(36.dp))
            Text(if (day.chance >= 15) "${day.chance}%" else "", Modifier.width(48.dp), scheme.primary, style = type.labelLarge, textAlign = TextAlign.Center)
            Text(unit.degrees(day.low), Modifier.width(40.dp), scheme.onSurfaceVariant, style = type.titleMedium, textAlign = TextAlign.End)
            RangeBar(day, all.minOf { it.low }, all.maxOf { it.high }, if (today) now else null, Modifier.weight(1f).height(10.dp).padding(horizontal = 10.dp))
            Text(unit.degrees(day.high), Modifier.width(36.dp), scheme.onSurface, style = type.titleMediumEmphasized)
            val turn by animateFloatAsState(if (open) 90f else 0f, motion.fastSpatialSpec(), label = "open")
            SmallIcon(R.drawable.ms_chevron_right, null, Modifier.graphicsLayer { rotationZ = turn })
        }
        AnimatedVisibility(open, enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()), exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
                Text(
                    buildString {
                        append(day.sky.label).append(". High of ${unit.degrees(day.high)}, low of ${unit.degrees(day.low)}.")
                        if (day.snow >= 0.5) append(" About ${unit.snow(day.snow)} of snow.") else if (day.falling >= 0.3) append(" About ${unit.rain(day.falling)} of rain.")
                        if (day.gusts >= 40) append(" Gusts up to ${unit.speed(day.gusts)}.")
                    },
                    color = scheme.onSurface, style = type.bodyLarge,
                )
                val hours = weather.hoursOf(day.date).filter { weather.clock(it.time).hour % 3 == 0 }
                if (hours.size > 2) HourGraph(weather, hours, 0, unit, clock24, Shown.Temp, Modifier.fillMaxWidth(), graph = 48.dp)
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Small(R.drawable.ic_sunrise, "${weather.clockText(day.sunrise, clock24)} – ${weather.clockText(day.sunset, clock24)}")
                    Small(R.drawable.ic_sun, "UV ${Math.round(day.uv)}")
                    Small(R.drawable.ic_wind, unit.speed(day.wind))
                }
            }
        }
    }
}

@Composable
private fun Small(@DrawableRes icon: Int, text: String) = Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(painterResource(icon), null, Modifier.size(20.dp), MaterialTheme.colorScheme.onSurfaceVariant)
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun dayName(date: LocalDate, today: Boolean) = if (today) "Today" else date.dayOfWeek.getDisplayName(TextStyle.SHORT, LocalConfiguration.current.locales[0])

/** Where a day's temperatures are between the coldest and the warmest of them all. A dot for [now]. */
@Composable
internal fun RangeBar(day: Weather.Day, low: Double, high: Double, now: Double?, modifier: Modifier) {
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

// ---- Everything else ----

@Composable
internal fun Details(weather: Weather, time: Long, unit: TempUnit, columns: Int = 2) {
    val now = weather.at(time)
    val hour = weather.hour(time) ?: return
    val today = weather.day(time)
    val scheme = MaterialTheme.colorScheme
    val tiles = buildList<@Composable (RoundedCornerShape, Modifier) -> Unit> {
        val off = now.feels - now.temp
        add { s, m -> Tile(R.drawable.ic_thermometer, "Feels like", unit.degrees(now.feels), if (off <= -2) "The wind makes it colder" else if (off >= 2) "The damp air makes it warmer" else "Like the real temperature", s, m) }
        add { s, m ->
            Tile(R.drawable.ic_wind, "Wind", unit.speed(now.wind), "From ${compass(hour.more.from)}, gusts ${unit.speed(now.gusts)}", s, m) {
                drawCircle(scheme.onSurface.copy(alpha = 0.12f), size.minDimension / 2 - 2.dp.toPx(), style = Stroke(3.dp.toPx()))
                rotate(hour.more.from + 180f) {
                    val r = size.minDimension / 2
                    val arrow = Path().apply {
                        moveTo(center.x, center.y - r * 0.7f)
                        lineTo(center.x + r * 0.38f, center.y + r * 0.5f)
                        lineTo(center.x, center.y + r * 0.24f)
                        lineTo(center.x - r * 0.38f, center.y + r * 0.5f)
                        close()
                    }
                    drawPath(arrow, scheme.primary)
                }
            }
        }
        add { s, m -> Tile(R.drawable.ms_water_drop, "Humidity", "${now.humidity}%", "Dew point ${unit.degrees(hour.more.dew)}", s, m) { gauge(now.humidity / 100f, scheme.primary, scheme.onSurface.copy(alpha = 0.12f)) } }
        if (today != null) add { s, m ->
            val uv = hour.more.uv
            val about = if (today.uv >= 8) "Very high today" else if (today.uv >= 6) "Wear sunscreen today" else if (today.uv >= 3) "Moderate today" else "Low all day"
            Tile(R.drawable.ic_sun, "UV", "${Math.round(uv)}", "$about, up to ${Math.round(today.uv)}", s, m) { gauge((uv / 11).toFloat(), uvColor(uv), scheme.onSurface.copy(alpha = 0.12f)) }
        }
        if (hour.more.pressure > 0) add { s, m ->
            val before = weather.hour(time - 3 * 3600)?.more?.pressure ?: hour.more.pressure
            val change = hour.more.pressure - before
            Tile(R.drawable.ic_gauge, "Pressure", unit.pressure(hour.more.pressure), if (change >= 1) "Rising" else if (change <= -1) "Falling" else "Steady", s, m)
        }
        if (hour.more.sight > 0) add { s, m -> Tile(R.drawable.ic_eye, "Visibility", unit.sight(hour.more.sight), if (hour.more.sight >= 10_000) "Clear view" else if (hour.more.sight >= 4_000) "A bit hazy" else "Hard to see far", s, m) }
        if (today != null) add { s, m ->
            val tomorrow = weather.day(time, 1)
            if (today.snow >= 0.5) Tile(R.drawable.ms_ac_unit, "Snow today", unit.snow(today.snow), "Tomorrow ${unit.snow(tomorrow?.snow ?: 0.0)}", s, m)
            else Tile(R.drawable.ic_rain, "Rain today", unit.rain(today.falling), "Tomorrow ${unit.rain(tomorrow?.falling ?: 0.0)}", s, m)
        }
        add { s, m -> Tile(R.drawable.ic_cloud, "Clouds", "${hour.more.clouds}%", if (hour.more.clouds >= 80) "Covered" else if (hour.more.clouds >= 30) "Some blue in between" else "Mostly open", s, m) { gauge(hour.more.clouds / 100f, scheme.secondary, scheme.onSurface.copy(alpha = 0.12f)) } }
    }
    val rows = tiles.chunked(columns)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        rows.forEachIndexed { r, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                row.forEachIndexed { c, tile ->
                    val top = if (r == 0) 28.dp else 6.dp
                    val bottom = if (r == rows.lastIndex) 28.dp else 6.dp
                    val left = c == 0
                    val right = c == row.lastIndex
                    tile(RoundedCornerShape(if (left) top else 6.dp, if (right) top else 6.dp, if (right) bottom else 6.dp, if (left) bottom else 6.dp), Modifier.weight(1f).height(144.dp))
                }
            }
        }
    }
}

@Composable
private fun Tile(@DrawableRes icon: Int, name: String, value: String, about: String, shape: RoundedCornerShape, modifier: Modifier, picture: (DrawScope.() -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(modifier.clip(shape).background(scheme.surfaceContainerHigh).padding(16.dp), Arrangement.SpaceBetween) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            SmallIcon(icon)
            Text(name, Modifier.weight(1f), scheme.onSurfaceVariant, style = type.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(value, Modifier.weight(1f), scheme.onSurface, style = type.headlineSmallEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (picture != null) Canvas(Modifier.size(40.dp)) { picture() }
        }
        Text(about, style = type.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Three quarters of a ring, filled up to [part]. */
private fun DrawScope.gauge(part: Float, color: Color, track: Color) {
    val w = 5.dp.toPx()
    val box = Size(size.width - w, size.height - w)
    val line = Stroke(w, cap = StrokeCap.Round)
    drawArc(track, 135f, 270f, false, Offset(w / 2, w / 2), box, style = line)
    if (part > 0.01f) drawArc(color, 135f, 270f * part.coerceAtMost(1f), false, Offset(w / 2, w / 2), box, style = line)
}

@Composable
internal fun AirCard(air: Air) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val colors = listOf(Color(0xFF5FC46B), Color(0xFFF2C230), Color(0xFFF58A2E), Color(0xFFE6494B), Color(0xFF9B5DE0), Color(0xFF8C2F4B))
    Card(R.drawable.ic_leaf, "Air quality") {
        Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.Bottom) {
                Text("${air.index}", style = type.displaySmallEmphasized, color = scheme.onSurface)
                Text(air.label, Modifier.padding(bottom = 6.dp), scheme.onSurface, style = type.titleMedium)
            }
            Canvas(Modifier.fillMaxWidth().height(12.dp)) {
                drawRoundRect(Brush.horizontalGradient(colors), cornerRadius = CornerRadius(size.height / 2))
                val x = size.height / 2 + air.part * (size.width - size.height)
                drawCircle(Color.White, size.height * 0.75f, Offset(x, size.height / 2))
                drawCircle(colors[air.level], size.height * 0.45f, Offset(x, size.height / 2))
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                for ((name, value) in listOf("PM2.5" to air.fine, "PM10" to air.coarse, "Ozone" to air.ozone, "NO₂" to air.nitrogen)) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${Math.round(value)}", style = type.titleMediumEmphasized, color = scheme.onSurface)
                    Text(name, style = type.labelMedium, color = scheme.onSurfaceVariant)
                }
            }
            if (air.pollen.isNotEmpty()) Text("Pollen: " + air.pollen.joinToString { it.first.lowercase() }, style = type.bodyMedium, color = scheme.onSurfaceVariant)
        }
    }
}

// ---- The sun and the moon ----

@Composable
internal fun SunCard(weather: Weather, time: Long, clock24: Boolean) {
    val today = weather.day(time) ?: return
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Card(R.drawable.ic_sunrise, "Sun and moon") {
        Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp)) {
            SunArc(today, time, Modifier.fillMaxWidth().height(110.dp))
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Column {
                    Text(weather.clockText(today.sunrise, clock24), style = type.titleMediumEmphasized, color = scheme.onSurface)
                    Text("Sunrise", style = type.labelMedium, color = scheme.onSurfaceVariant)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val length = (today.sunset - today.sunrise) / 60
                    Text("${length / 60} h ${length % 60} min", style = type.titleMediumEmphasized, color = scheme.onSurface)
                    Text("Of daylight", style = type.labelMedium, color = scheme.onSurfaceVariant)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(weather.clockText(today.sunset, clock24), style = type.titleMediumEmphasized, color = scheme.onSurface)
                    Text("Sunset", style = type.labelMedium, color = scheme.onSurfaceVariant)
                }
            }
            val moon = moonOn(today.date)
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                Moon(moon, Modifier.size(52.dp))
                Column {
                    Text(moonName(moon), style = type.titleMediumEmphasized, color = scheme.onSurface)
                    val toFull = Math.round(((0.5f - moon).let { if (it <= 0.03f) it + 1 else it }) * MoonDays)
                    Text(if (abs(moon - 0.5f) < 0.03f) "Tonight" else if (toFull == 1L) "Full moon tomorrow" else "Full moon in $toFull days", style = type.bodyMedium, color = scheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** The sun on its way from one side to the other. At night it's under the horizon. */
@Composable
internal fun SunArc(today: Weather.Day, time: Long, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Canvas(modifier) {
        val ground = size.height * 0.82f
        val r = minOf(size.width * 0.44f, ground - 14.dp.toPx())
        // Wider than it's high, where there's room.
        val wide = size.width * 0.44f
        fun at(part: Float) = Offset(size.width / 2 - cos(part * PI).toFloat() * wide, ground - sin(part * PI).toFloat() * r)
        val path = Path().apply { for (i in 0..60) at(i / 60f).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
        drawPath(path, scheme.onSurface.copy(alpha = 0.14f), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
        val part = (time - today.sunrise).toFloat() / (today.sunset - today.sunrise).coerceAtLeast(1)
        val sun = Color(0xFFFFB02E)
        if (part in 0f..1f) {
            val gone = Path().apply {
                val n = (60 * part).toInt()
                for (i in 0..n) at(i / 60f).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) }
                at(part).let { lineTo(it.x, it.y) }
            }
            drawPath(gone, Brush.horizontalGradient(listOf(Color(0xFFFF7A3D), sun)), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
            drawCircle(sun.copy(alpha = 0.25f), 16.dp.toPx(), at(part))
            drawCircle(sun, 10.dp.toPx(), at(part))
        } else drawCircle(sun.copy(alpha = 0.4f), 7.dp.toPx(), Offset(if (part < 0) at(0f).x else at(1f).x, ground + 10.dp.toPx()))
        drawLine(scheme.onSurface.copy(alpha = 0.25f), Offset(0f, ground), Offset(size.width, ground), 2.dp.toPx(), StrokeCap.Round)
    }
}

/** The moon, lit as far as it is. [along] is 0 when it's new, and a half when it's full. */
@Composable
internal fun Moon(along: Float, modifier: Modifier) = Canvas(modifier.aspectRatio(1f).semantics { contentDescription = moonName(along) }) {
    val r = size.minDimension / 2
    drawCircle(Color(0xFF3A4160), r)
    // Half of it is lit, and the edge of that is an ellipse that goes from one side to the other.
    val edge = cos(along * 2 * PI).toFloat() * r
    val grows = along <= 0.5f
    val lit = Path().apply {
        for (i in 0..40) {
            val a = -PI / 2 + PI * i / 40
            val x = cos(a).toFloat() * r * if (grows) 1 else -1
            val y = sin(a).toFloat() * r
            if (i == 0) moveTo(center.x + x, center.y + y) else lineTo(center.x + x, center.y + y)
        }
        for (i in 40 downTo 0) {
            val a = -PI / 2 + PI * i / 40
            lineTo(center.x + cos(a).toFloat() * edge * if (grows) 1 else -1, center.y + sin(a).toFloat() * r)
        }
        close()
    }
    drawPath(lit, Color(0xFFF3EBD3))
    for ((x, y, s) in listOf(Triple(-0.3f, -0.25f, 0.18f), Triple(0.28f, 0.1f, 0.24f), Triple(-0.1f, 0.48f, 0.13f))) drawCircle(Color(0x1F3A3320), r * s, center + Offset(r * x, r * y))
}
