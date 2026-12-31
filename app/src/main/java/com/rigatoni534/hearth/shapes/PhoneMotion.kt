package com.rigatoni534.hearth.shapes

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView

/** Tells [weather] how the phone's held and moved, while [on]. A tablet can be held any way up, so what's across is worked out from how the screen's turned. */
@Composable
fun PhoneMotion(weather: ShapeWeather, on: Boolean) {
    val context = LocalContext.current
    val view = LocalView.current
    // Turning the screen changes this.
    val shape = LocalConfiguration.current.orientation
    DisposableEffect(weather, on, shape) {
        val sensors = if (on) context.getSystemService(SensorManager::class.java) else null
        val listener = object : SensorEventListener {
            private var turning = 0f
            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
            override fun onSensorChanged(event: SensorEvent) = when (event.sensor.type) {
                // What the water feels, from leaning and from shaking. It's less the flatter the phone lies.
                Sensor.TYPE_ACCELEROMETER -> {
                    val x = event.values[0]
                    val y = event.values[1]
                    // Half a turn doesn't change the orientation, so it's looked up every time.
                    val (across, down) = when (view.display?.rotation) {
                        Surface.ROTATION_90 -> -y to x
                        Surface.ROTATION_180 -> -x to -y
                        Surface.ROTATION_270 -> y to -x
                        else -> x to y
                    }
                    val to = (-across / down.coerceAtLeast(4f)).coerceIn(-1.1f, 1.1f)
                    weather.pull += (to - weather.pull) * 0.3f
                }
                // The phone turns, and the water isn't that quick.
                else -> {
                    weather.jolt((turning - event.values[2]) * 110)
                    turning = event.values[2]
                }
            }
        }
        for (type in intArrayOf(Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_GYROSCOPE)) {
            sensors?.getDefaultSensor(type)?.let { sensors.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
        }
        onDispose {
            sensors?.unregisterListener(listener)
            weather.pull = 0f
        }
    }
}
