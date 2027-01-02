package com.rigatoni534.hearth.ui

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import com.rigatoni534.hearth.apps.GlassParts
import com.rigatoni534.hearth.hearth

/** What liquid glass icons look through to, or null where there's nothing to bend: then they only catch the light. */
val LocalUnderIcons = staticCompositionLocalOf<Backdrop?> { null }

private val IconEdge = Highlight(width = 1.dp, alpha = 0.9f)
private val IconShadow = Shadow(radius = 6.dp, color = Color.Black.copy(alpha = 0.18f))

/** An icon on a piece of liquid glass that bends what's behind it, live. */
@Composable
fun GlassIcon(parts: GlassParts, shape: CornerBasedShape, modifier: Modifier = Modifier) {
    val surface = MaterialTheme.colorScheme.surface
    val dark = surface.luminance() < 0.5f
    val tint = parts.plate?.copy(alpha = 0.46f) ?: surface.copy(alpha = 0.2f)
    Box(modifier.iconGlass(LocalUnderIcons.current, shape, tint)) {
        // Clear glass has no colours of its own, so the sign goes with the theme.
        val ink = if (parts.plate != null) null else ColorFilter.tint(if (dark) Color.White else MaterialTheme.colorScheme.onSurface)
        Image(parts.glyph, null, Modifier.matchParentSize(), colorFilter = ink)
        Image(parts.shine, null, Modifier.matchParentSize())
    }
}

@Composable
private fun Modifier.iconGlass(under: Backdrop?, shape: CornerBasedShape, tint: Color): Modifier {
    if (under == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return background(tint.copy(alpha = tint.alpha + 0.2f), shape).edgeLight(shape)
    val prefs = LocalContext.current.hearth.prefs
    val bend = prefs.glassBend
    val rainbow = prefs.glassRainbow
    return drawBackdrop(
        backdrop = under,
        shape = { shape },
        effects = {
            vibrancy()
            blur(1.5.dp.toPx())
            // The whole icon is a lens: small as it is, a thin edge wouldn't be seen.
            if (bend > 0.01f) lens(size.minDimension * 0.26f, size.minDimension * 0.42f * bend, depthEffect = true, chromaticAberration = rainbow)
        },
        highlight = { IconEdge },
        shadow = { IconShadow },
        onDrawSurface = {
            drawRect(tint)
            // Light falls in from above.
            drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent), endY = size.height * 0.55f))
        },
    )
}

/** Glass where nothing's to be seen through it: a gleam along the top, and light caught on its edge. */
private fun Modifier.edgeLight(shape: CornerBasedShape) = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val gleam = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.26f), Color.Transparent), endY = size.height * 0.55f)
    val edge = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.65f), Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.35f)), Offset.Zero, Offset(size.width, size.height))
    val line = Stroke(1.dp.toPx())
    onDrawBehind {
        drawOutline(outline, gleam)
        drawOutline(outline, edge, style = line)
    }
}
