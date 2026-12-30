package com.rigatoni534.hearth.weather

import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import com.rigatoni534.hearth.ui.Feel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A light tap for raindrops that land, and a rumble with every lightning, while [on]. */
@Composable
fun WeatherHaptics(feel: Feel, sky: Sky?, seconds: FloatState, on: Boolean) {
    LaunchedEffect(sky, on) {
        if (!on || sky == null || !sky.rainy || !feel.can) return@LaunchedEffect
        // Asking for a vibration takes a moment, which the drawing shouldn't wait for.
        withContext(Dispatchers.Default) {
            var last = seconds.floatValue
            snapshotFlow { seconds.floatValue }.collect { t ->
                val strike = if (sky == Sky.Thunder) strikeBetween(last, t) else 0f
                val drop = dropBetween(sky, last, t)
                last = t
                if (strike > 0f) feel.thunder(strike) else if (drop > 0f) feel.drop(drop)
            }
        }
    }
}
