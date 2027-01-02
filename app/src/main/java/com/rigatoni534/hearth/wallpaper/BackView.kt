package com.rigatoni534.hearth.wallpaper

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.rigatoni534.hearth.Prefs
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.shapes.BouncingShapes
import com.rigatoni534.hearth.weather.Light
import com.rigatoni534.hearth.weather.Season
import com.rigatoni534.hearth.weather.Sky
import com.rigatoni534.hearth.weather.WeatherView
import com.rigatoni534.hearth.weather.sceneFor
import kotlin.math.max
import kotlin.math.roundToInt

/** The colour of names straight on the wallpaper. Null on Hearth's own, where the theme's can be read. */
val LocalOnBack = staticCompositionLocalOf<Color?> { null }

/** The picture of [back], once it's read. */
@Composable
fun rememberPicture(back: Back, small: Boolean = false): Picture? {
    val context = LocalContext.current
    val screen = LocalWindowInfo.current.containerSize
    val prefs = context.hearth.prefs
    // Comes again when the phone's wallpaper changed while Hearth was away.
    val resumes = if (back == Back.Phone) context.hearth.backs.turns else 0
    val picture by produceState<Picture?>(null, back, small, resumes) {
        value = if (back.pictured) context.hearth.backs.read(back, if (small) 320 else screen.width.coerceAtLeast(320), if (small) 480 else screen.height.coerceAtLeast(480)) else null
    }
    LaunchedEffect(picture) { picture?.let { if (!small && prefs.back == back) prefs.backSeed = it.seed } }
    return picture
}

/**
 * [back], all over. [pan] is how far along the pages it is, from 0 to 1, and pictures that are wider than the
 * screen go along with that. [moving] is what Moving shows.
 */
@Composable
fun BackView(back: Back, picture: Picture?, modifier: Modifier = Modifier, pan: () -> Float = { 0.5f }, seconds: FloatState = StandsStill, moving: @Composable () -> Unit) {
    val prefs = LocalContext.current.hearth.prefs
    Crossfade(back, modifier, tween(350), label = "back") { now ->
        when (now) {
            Back.Moving -> moving()
            is Back.Art -> ArtView(now.art, Modifier.fillMaxSize())
            is Back.Landscape -> {
                val store = LocalContext.current.hearth.weather
                val scene = remember(now, store.weather, store.time, prefs.weatherEffect) {
                    val real = sceneFor(store.weather, store.time, if (now.season == null) prefs.weatherEffect else Sky.FewClouds, now.season)
                    // A season that's picked is the nicest day of it, and night at night.
                    if (now.season == null) real else real.copy(snow = now.season == Season.Winter, wind = 0.15f, light = if (real.light == Light.Night) Light.Night else Light.Day)
                }
                Dimmed(prefs) { WeatherView(scene, seconds, it) }
            }
            is Back.Photo, is Back.Own, Back.Phone -> {
                val image = picture?.image
                Dimmed(prefs, blur = true) { m ->
                    if (image != null) Canvas(m) { fill(image, pan()) }
                    else if (now == Back.Phone) PhoneColorsView(picture, m)
                    else Box(m.background(MaterialTheme.colorScheme.surface))
                }
            }
        }
    }
}

@Composable
private fun Dimmed(prefs: Prefs, blur: Boolean = false, content: @Composable (Modifier) -> Unit) = Box(Modifier.fillMaxSize().clipToBounds()) {
    val much = if (blur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) prefs.backBlur * 40 else 0f
    content(Modifier.fillMaxSize().then(if (much >= 1f) Modifier.graphicsLayer { scaleX = 1.06f; scaleY = 1.06f }.blur(much.dp) else Modifier))
    val dim = prefs.backDim
    if (dim > 0.01f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
}

@Composable
fun ArtView(art: Drawn, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    // Kept as it's drawn: nothing in it moves.
    Canvas(modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.clipToBounds()) { art.draw(this, scheme) }
}

/** About the phone's wallpaper, for when only its colours are known. */
@Composable
private fun PhoneColorsView(picture: Picture?, modifier: Modifier) {
    val base = MaterialTheme.colorScheme.surface
    val colors = picture?.colors?.map(::Color) ?: listOf(base)
    Canvas(modifier) {
        drawRect(colors[0])
        val spots = listOf(Offset(0f, size.height * 0.25f), Offset(size.width, size.height * 0.8f))
        colors.drop(1).forEachIndexed { i, c -> drawRect(Brush.radialGradient(listOf(c, c.copy(alpha = 0f)), spots[i % 2], size.maxDimension * 0.5f)) }
    }
}

/** [image] all over, cut to fit. */
internal fun DrawScope.fill(image: ImageBitmap, pan: Float) {
    val scale = max(size.width / image.width, size.height / image.height)
    val w = size.width / scale
    val h = size.height / scale
    // Not all the way along: a wide picture would fly by.
    val room = (image.width - w).coerceAtMost(w * 0.5f)
    val x = (image.width - w) / 2 + room * (pan.coerceIn(0f, 1f) - 0.5f)
    drawImage(
        image, IntOffset(x.roundToInt().coerceIn(0, image.width - 1), ((image.height - h) / 2).roundToInt().coerceAtLeast(0)), IntSize(w.roundToInt().coerceIn(1, image.width), h.roundToInt().coerceIn(1, image.height)),
        IntOffset.Zero, IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Medium,
    )
}

/** Lets the phone's own wallpaper through this window while [on]. */
@Composable
fun SeeThrough(on: Boolean) {
    val activity: Activity = LocalActivity.current ?: return
    DisposableEffect(on) {
        val window = activity.window
        if (on) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            window.setBackgroundDrawable(ColorDrawable(0))
        }
        onDispose { if (on) window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER) }
    }
}

/** The wallpaper as it is now, smaller: for what shows how something looks on it. */
@Composable
fun BackPreview(modifier: Modifier = Modifier) {
    val prefs = LocalContext.current.hearth.prefs
    val back = prefs.back
    BackView(back, rememberPicture(back, small = true), modifier) {
        BouncingShapes(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerLowest), motion = prefs.wallpaper, config = prefs.tuning(prefs.wallpaper), sizeScale = 0.5f)
    }
}

/** For pictures that could move, but don't here. */
val StandsStill: FloatState = mutableFloatStateOf(40f)
