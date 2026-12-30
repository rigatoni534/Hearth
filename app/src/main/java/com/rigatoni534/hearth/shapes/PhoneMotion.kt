package com.rigatoni534.hearth.shapes

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext

/** Tells [weather] how the phone's held and moved, while [on]. The homescreen's always upright, so x is always across. */
@Composable
fun PhoneMotion(weather: ShapeWeather, on: Boolean) {
    val context = LocalContext.current
    DisposableEffect(weather, on) {
        val sensors = if (on) context.getSystemService(SensorManager::class.java) else null
        val listener = object : SensorEventListener {
            private var turning = 0f
            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
            override fun onSensorChanged(event: SensorEvent) = when (event.sensor.type) {
                // What the water feels, from leaning and from shaking. It's less the flatter the phone lies.
                Sensor.TYPE_ACCELEROMETER -> {
                    val to = (-event.values[0] / event.values[1].coerceAtLeast(4f)).coerceIn(-1.1f, 1.1f)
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
