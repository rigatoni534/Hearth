package com.rigatoni534.hearth.weather

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Rain, and thunder with every lightning, while [on]. Quiet while music plays, in a call, or when the phone's on silent. */
@Composable
fun WeatherSounds(sky: Sky?, seconds: FloatState, on: Boolean, volume: Float) {
    val level by rememberUpdatedState(volume)
    val context = LocalContext.current
    LaunchedEffect(sky, on) {
        if (!on || sky == null || !sky.rainy) return@LaunchedEffect
        withContext(Dispatchers.Default) {
            val manager = context.getSystemService(AudioManager::class.java)
            // Where the volume's headed. Everything gets there gently.
            var quiet = manager.wantsQuiet()
            // The bar goes by how loud it seems.
            val loud = { if (quiet) 0f else level * level }
            launch { while (isActive) { delay(500); quiet = manager.wantsQuiet() } }
            launch { play(rainSound(sky), RainRate, loop = true, loud) }
            if (sky == Sky.Thunder) {
                val thunder = thunderSounds
                var last = seconds.floatValue
                var turn = 0
                snapshotFlow { seconds.floatValue }.collect { t ->
                    val strike = strikeBetween(last, t)
                    last = t
                    if (strike > 0f && loud() > 0f) {
                        val sound = thunder[turn++ % thunder.size]
                        launch { play(sound, ThunderRate, loop = false) { minOf(1f, 1.4f * loud() * strike * strike) } }
                    }
                }
            }
        }
    }
}

/** Hearth's own sounds are [AudioAttributes.USAGE_GAME], so what's [AudioAttributes.USAGE_MEDIA] is someone else's. */
private fun AudioManager.wantsQuiet() = ringerMode != AudioManager.RINGER_MODE_NORMAL || mode != AudioManager.MODE_NORMAL ||
    activePlaybackConfigurations.any { it.audioAttributes.usage == AudioAttributes.USAGE_MEDIA }

/** Plays [sound] until it's over, or until this is cancelled, and then it fades away. */
private suspend fun play(sound: ShortArray, rate: Int, loop: Boolean, volume: () -> Float) {
    val track = runCatching {
        AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(sound.size * 2)
            .build()
    }.getOrNull() ?: return
    // Rain comes up slowly, thunder doesn't.
    var now = if (loop) 0f else volume()
    var left = 0L
    try {
        if (track.write(sound, 0, sound.size) != sound.size) return
        if (loop) track.setLoopPoints(0, sound.size, -1)
        track.setVolume(now)
        track.play()
        left = sound.size * 1000L / rate + 200
        while (loop || left > 0) {
            val to = volume()
            val step = if (abs(to - now) > 0.01f) 25L else 200L
            now = if (step == 25L) now + (to - now).coerceIn(-0.05f, 0.03f) else to
            track.setVolume(now)
            delay(step)
            left -= step
        }
    } finally {
        withContext(NonCancellable) {
            // What's over has nothing left to fade.
            while (now > 0.01f && (loop || left > 200)) {
                now -= 0.06f
                track.setVolume(now.coerceAtLeast(0f))
                delay(20)
            }
            track.release()
        }
    }
}
