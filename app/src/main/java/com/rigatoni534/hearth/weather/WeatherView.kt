package com.rigatoni534.hearth.weather

import com.rigatoni534.hearth.wallpaper.StandsStill
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rigatoni534.hearth.ui.keepMoving

/** Seconds going by while [running]. Everything that moves in the weather goes by this. */
@Composable
fun rememberSeconds(running: Boolean, from: Float = 40f): FloatState {
    val seconds = remember { mutableFloatStateOf(from) }
    LaunchedEffect(running) {
        var last = 0L
        if (running) keepMoving { t ->
            // After a pause it goes on where it was.
            if (last != 0L) seconds.floatValue += ((t - last) / 1e9f).coerceAtMost(0.1f)
            last = t
        }
    }
    return seconds
}

/** The picture of [scene], with its weather moving through it. [lift] stays free at the bottom, and [head] at the top. */
@Composable
fun WeatherView(scene: Scene, seconds: FloatState, modifier: Modifier = Modifier, lift: Dp = 0.dp, head: Dp = 0.dp) {
    // What stands still is kept as it's drawn, so only what moves is drawn again for every frame.
    // When nothing does, that isn't worth it.
    val kept = seconds !== StandsStill
    val still = Modifier.fillMaxSize().graphicsLayer { compositingStrategy = if (kept) CompositingStrategy.Offscreen else CompositingStrategy.Auto }
    val moving = Modifier.fillMaxSize().graphicsLayer()
    val fx = remember(scene) { Effects(scene.sky, scene.light, scene.season, scene.wind) }
    Box(modifier.clipToBounds()) {
        Canvas(still) { ScenePainter(this, scene, lift.toPx(), head.toPx()).sky() }
        Canvas(moving) { ScenePainter(this, scene, lift.toPx(), head.toPx()).air(seconds.floatValue) }
        Canvas(still) { ScenePainter(this, scene, lift.toPx(), head.toPx()).land() }
        Canvas(moving) {
            ScenePainter(this, scene, lift.toPx(), head.toPx()).life(seconds.floatValue)
            weatherEffects(fx, seconds.floatValue, density)
        }
    }
}
