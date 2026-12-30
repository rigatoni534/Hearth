package com.rigatoni534.hearth.ui

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** The phone's vibrator. All of this follows how strong the user wants touches to feel, or that they don't. */
@SuppressLint("MissingPermission") // The TV app has this code too, but never vibrates.
class Feel(context: Context) {
    // A new vibration ends the one before, so everything else waits for the thunder.
    @Volatile private var rumbling = 0L
    private val free get() = SystemClock.uptimeMillis() >= rumbling

    private val vibrator: Vibrator =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) context.getSystemService(VibratorManager::class.java).defaultVibrator
        else context.getSystemService(Vibrator::class.java)
    private val ticks = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && 
        vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_TICK, VibrationEffect.Composition.PRIMITIVE_CLICK)
    private val fine = vibrator.hasAmplitudeControl()
    val can = vibrator.hasVibrator()

    /** Two shapes bump into each other, or one into the edge. [strength] is how much they squish, up to 1. */
    fun bump(strength: Float) {
        if (free) play(
            when {
                ticks && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> VibrationEffect.startComposition().run {
                    if (strength < 0.45f) addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.25f + 1.3f * strength)
                    else addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.15f + 0.75f * strength)
                }.compose()
                fine -> VibrationEffect.createOneShot((8 + 14 * strength).toLong(), (25 + 190 * strength).toInt().coerceIn(1, 255))
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> VibrationEffect.createPredefined(if (strength < 0.5f) VibrationEffect.EFFECT_TICK else VibrationEffect.EFFECT_CLICK)
                else -> VibrationEffect.createOneShot((5 + 12 * strength).toLong(), VibrationEffect.DEFAULT_AMPLITUDE)
            },
        )
    }

    fun drop(strength: Float) {
        if (free) play(
            when {
                ticks && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
                    VibrationEffect.startComposition().addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.15f + 0.35f * strength).compose()
                fine -> VibrationEffect.createOneShot(8, (25 + 55 * strength).toInt())
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
                else -> VibrationEffect.createOneShot(6, VibrationEffect.DEFAULT_AMPLITUDE)
            },
        )
    }

    /** The crack, and then it rolls away. */
    fun thunder(strength: Float) {
        rumbling = SystemClock.uptimeMillis() + 780
        play(
            if (fine) VibrationEffect.createWaveform(
                longArrayOf(45, 50, 90, 110, 140, 160, 140),
                intArrayOf(255, 70, 180, 100, 60, 35, 15).map { (it * strength).toInt().coerceIn(1, 255) }.toIntArray(), -1,
            ) else VibrationEffect.createWaveform(longArrayOf(0, 60, 50, 140), -1),
        )
    }

    private fun play(effect: VibrationEffect) {
        if (!can) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
        else @Suppress("DEPRECATION") vibrator.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
    }
}
