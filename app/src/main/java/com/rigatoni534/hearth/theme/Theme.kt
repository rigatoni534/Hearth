@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.theme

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

/**
 * Material 3 Expressive in the wallpaper's colours. With a [songSeed] (the main colour of the
 * playing song's cover) the colours come from the song instead, and fade over as the songs change.
 */
@Composable
fun HearthTheme(songSeed: Color? = null, dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val context = LocalContext.current
    val seed = afterSongChange(songSeed)
    val target = remember(dark, seed) {
        if (seed == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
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
