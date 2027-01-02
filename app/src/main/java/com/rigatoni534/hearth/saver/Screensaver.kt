@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.saver

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.shapes.BouncingShapes
import com.rigatoni534.hearth.shapes.ShapeMotion
import com.rigatoni534.hearth.theme.HearthTheme
import com.rigatoni534.hearth.together.PlayerLink
import com.rigatoni534.hearth.together.Players
import com.rigatoni534.hearth.ui.MarqueeText
import com.rigatoni534.hearth.weather.Effects
import com.rigatoni534.hearth.weather.WeatherIcon
import com.rigatoni534.hearth.weather.degrees
import com.rigatoni534.hearth.weather.overview
import com.rigatoni534.hearth.weather.rememberSeconds
import com.rigatoni534.hearth.weather.sceneFor
import com.rigatoni534.hearth.weather.weatherEffects
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.delay

/** The phone's screensaver: the time, the weather and the song that's on. */
@Composable
fun PhoneScreensaver() {
    val context = LocalContext.current
    val hearth = context.hearth
    val scope = rememberCoroutineScope()
    val players = remember { Players(context.applicationContext, scope) }
    val song = hearth.prefs.saverSize(SaverPiece.Song) > 0f
    val allowed = if (song) hearth.betters.players else emptyList()
    LaunchedEffect(allowed) { players.allow(allowed) }
    DisposableEffect(Unit) {
        players.start()
        onDispose { players.stop() }
    }
    val player = players.now?.takeIf { it.playing && it.song != null }
    HearthTheme(songSeed = player?.seed?.takeIf { hearth.prefs.songColors }?.let(::Color), dark = true) { Saver(player) }
}

@Composable
private fun Saver(player: PlayerLink?) {
    val context = LocalContext.current
    val hearth = context.hearth
    val prefs = hearth.prefs
    val store = hearth.weather
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val back = prefs.saverBack
    LaunchedEffect(Unit) { store.watch() }
    val outside = if (prefs.saverEffects) outside() else null
    val seconds = rememberSeconds(outside != null || store.weather != null)
    val dim = prefs.saverDim
    Box(Modifier.fillMaxSize().drawWithContent { drawContent(); if (dim > 0f) drawRect(Color.Black.copy(alpha = dim)) }.background(Color.Black)) {
        val falls = if (outside == null) Modifier else Modifier.drawWithContent {
            drawContent()
            weatherEffects(outside, seconds.floatValue, density)
        }
        when (back) {
            SaverBack.Black -> Box(Modifier.fillMaxSize().then(falls))
            SaverBack.Shapes -> BouncingShapes(Modifier.fillMaxSize().then(falls), motion = prefs.wallpaper.takeIf { it != ShapeMotion.React } ?: ShapeMotion.Float, config = prefs.tuning(prefs.wallpaper))
            else -> NatureBackdrop(back, outside, Shades, seconds::floatValue)
        }
        Wandering(prefs.saverMoves, Modifier.fillMaxSize().padding(24.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Sized(prefs.saverSize(SaverPiece.Time)) {
                    Column {
                        val big = type.displayLargeEmphasized
                        Text(clock(timePattern()), color = scheme.onSurface, style = big.copy(fontSize = big.fontSize * 1.9f, lineHeight = big.fontSize * 1.7f, fontFeatureSettings = "tnum"), maxLines = 1)
                        Text(clock("EEEE, MMMM d"), color = scheme.onSurfaceVariant, style = type.titleLargeEmphasized, maxLines = 1)
                    }
                }
                val weather = store.weather
                if (weather != null) Sized(prefs.saverSize(SaverPiece.Weather)) {
                    val now = remember(weather, store.time) { weather.at(store.time) }
                    val clock24 = android.text.format.DateFormat.is24HourFormat(context)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        WeatherIcon(now.sky, now.day, Modifier.size(44.dp), light = false) { seconds.floatValue }
                        Text(prefs.weatherUnit.degrees(now.temp), color = scheme.onSurface, style = type.headlineLargeEmphasized, maxLines = 1)
                        Text(remember(weather, store.time, clock24) { weather.overview(store.time, clock24) }, color = scheme.onSurfaceVariant, style = type.titleMediumEmphasized, maxLines = 1)
                    }
                }
                AnimatedVisibility(player != null, enter = fadeIn(tween(800)) + expandVertically(tween(600)), exit = fadeOut(tween(800)) + shrinkVertically(tween(600))) {
                    Sized(prefs.saverSize(SaverPiece.Song)) { Playing(player) }
                }
            }
        }
    }
}

/** What the weather looks like over everything, or null while it's not known. */
@Composable
private fun outside(): Effects? {
    val hearth = LocalContext.current.hearth
    val store = hearth.weather
    val weather = store.weather
    val effect = hearth.prefs.weatherEffect
    if (weather == null && effect == null) return null
    return remember(weather, store.time, effect) {
        val scene = sceneFor(weather, store.time, effect)
        Effects(scene.sky, scene.light, scene.season, scene.wind, Color.White, alone = true)
    }
}

private val Shades = listOf<Brush>(SolidColor(Color.Black.copy(alpha = 0.42f)))

/** How long everything stays in one place. */
private const val StayMs = 60_000L

/**
 * [content], somewhere else every minute when it [moves]: an OLED screen that shows the same thing in the same place for
 * long keeps a shadow of it. It fades out and comes back at its new place, so nothing's ever dragged over the screen.
 */
@Composable
fun Wandering(moves: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var at by remember { mutableStateOf(0f to 0.5f) }
    val seen = remember { Animatable(1f) }
    LaunchedEffect(moves) {
        seen.snapTo(1f)
        if (!moves) at = 0.5f to 0.5f
        while (moves) {
            delay(StayMs)
            seen.animateTo(0f, tween(900))
            at = elsewhere(at, Random)
            seen.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
        }
    }
    Layout({ Box { content() } }, modifier) { all, room ->
        val p = all.first().measure(Constraints())
        // Too big for the screen gets smaller, until it fits.
        val scale = minOf(1f, room.maxWidth / p.width.coerceAtLeast(1).toFloat(), room.maxHeight / p.height.coerceAtLeast(1).toFloat())
        val freeX = room.maxWidth - p.width * scale
        val freeY = room.maxHeight - p.height * scale
        layout(room.maxWidth, room.maxHeight) {
            p.placeWithLayer((freeX * at.first).roundToInt(), (freeY * at.second).roundToInt()) {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0f)
                alpha = seen.value
            }
        }
    }
}

/** Another place, as parts of the free room. Far enough from [now] that it isn't on top of where it was. */
internal fun elsewhere(now: Pair<Float, Float>, random: Random): Pair<Float, Float> {
    while (true) {
        val x = random.nextFloat()
        val y = random.nextFloat()
        if (abs(y - now.second) >= 0.25f) return x to y
    }
}

@Composable
private fun Playing(player: PlayerLink?) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    // The last one stays while it fades away.
    var song by remember { mutableStateOf(player?.song) }
    var cover by remember { mutableStateOf(player?.cover) }
    LaunchedEffect(player?.song, player?.cover) {
        if (player?.song != null) {
            song = player.song
            cover = player.cover
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Crossfade(cover, Modifier.size(72.dp).clip(RoundedCornerShape(18.dp)).background(scheme.primaryContainer), tween(800), label = "cover") { art ->
            if (art != null) Image(art.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Box(Modifier.fillMaxSize(), Alignment.Center) { Icon(painterResource(R.drawable.ms_music_note_fill), null, Modifier.size(32.dp), scheme.onPrimaryContainer) }
        }
        Column(Modifier.width(220.dp), Arrangement.spacedBy(2.dp)) {
            MarqueeText(song?.title.orEmpty(), type.titleLargeEmphasized, color = scheme.onSurface, align = TextAlign.Start)
            song?.artist?.let { MarqueeText(it, type.titleMedium, color = scheme.onSurfaceVariant, align = TextAlign.Start) }
        }
    }
}
