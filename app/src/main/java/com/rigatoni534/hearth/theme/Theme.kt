@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.theme

import com.rigatoni534.hearth.hearth
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.material3.ColorScheme
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import com.materialkolor.dynamiccolor.ColorSpec

/** Hearth's own colour, for phones without Material You: embers. */
private val Ember = Color(0xFF9C4323)

/** Where Hearth's own colours are from, when it's not the song. */
enum class ColorsFrom(val label: String) {
    Phone("Phone"), Back("Wallpaper"), Own("Your own")
}

/** How a colour becomes all of them. */
enum class ColorStyle(val label: String, internal val style: PaletteStyle) {
    Tonal("Calm", PaletteStyle.TonalSpot), Vibrant("Vibrant", PaletteStyle.Vibrant), Expressive("Expressive", PaletteStyle.Expressive),
    Faithful("True to it", PaletteStyle.Content), Rainbow("Rainbow", PaletteStyle.Rainbow), Fruits("Fruit salad", PaletteStyle.FruitSalad),
    Neutral("Neutral", PaletteStyle.Neutral), Mono("Gray", PaletteStyle.Monochrome),
}

/** The colours made of [seed]. */
fun schemeOf(seed: Color, dark: Boolean, style: ColorStyle): ColorScheme =
    dynamicColorScheme(seedColor = seed, isDark = dark, style = style.style, specVersion = specFor(style.style))

/** The newest way of making colours only knows some of the styles. */
private fun specFor(style: PaletteStyle) =
    if (style in setOf(PaletteStyle.TonalSpot, PaletteStyle.Vibrant, PaletteStyle.Expressive, PaletteStyle.Neutral)) ColorSpec.SpecVersion.SPEC_2025 else ColorSpec.SpecVersion.SPEC_2021

/**
 * Material 3 Expressive in the colours of the phone, the wallpaper or the user's own. With a [songSeed] (the main colour of the
 * playing song's cover) the colours come from the song instead, and fade over as the songs change.
 */
@Composable
fun HearthTheme(songSeed: Color? = null, dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val context = LocalContext.current
    val seed = afterSongChange(songSeed)
    val prefs = context.hearth.prefs
    val own = when (prefs.colors) {
        ColorsFrom.Phone -> null
        ColorsFrom.Back -> prefs.backSeed.takeIf { it != 0 && prefs.back.pictured }?.let { Color(it) }
        ColorsFrom.Own -> Color(prefs.ownColor)
    }
    val style = prefs.colorStyle
    // The phone's own colours can change while Hearth runs.
    val configuration = LocalConfiguration.current
    val target = remember(dark, seed, own, style, configuration) {
        if (seed == null && own != null) schemeOf(own, dark, style)
        else if (seed == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            dynamicColorScheme(
                seedColor = seed ?: Ember,
                isDark = dark,
                style = if (seed != null) PaletteStyle.Content else PaletteStyle.Expressive,
                specVersion = ColorSpec.SpecVersion.SPEC_2025,
            )
        }
    }
    MaterialExpressiveTheme(
        colorScheme = blendInto(target),
        motionScheme = MotionScheme.expressive(),
        typography = FlexTypography,
        content = content,
    )
}
