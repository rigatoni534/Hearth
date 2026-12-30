package com.rigatoni534.hearth.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.vibrancy
import kotlin.random.Random

/*
 * Frosted glass, the same as PastaPlayer's: what floats over something shows it through, blurred.
 */

/** How much of its own colour a frosted surface keeps. */
private const val FrostTint = 0.58f

/** What's under something frosted, to be recorded with `layerBackdrop`, or null on phones before Android 12, which can't blur. */
@Composable
fun rememberFrost(): LayerBackdrop? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) rememberLayerBackdrop() else null

/** A surface of [color] in [shape], frosted over [under]. Without that it's just [color]. */
fun Modifier.frosted(under: Backdrop?, shape: Shape, color: Color, blur: Dp = 28.dp): Modifier {
    if (under == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return background(color, shape)
    val tint = color.copy(alpha = color.alpha * FrostTint)
    return drawBackdrop(
        backdrop = under,
        shape = { shape },
        effects = {
            vibrancy()
            blur(blur.toPx())
        },
        highlight = null,
        shadow = null,
        onDrawSurface = { drawRect(tint) },
    ).frostFinish(shape)
}

/** What makes a tinted blur read as frosted glass: its grain, and light caught along its edge. */
fun Modifier.frostFinish(shape: Shape): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val speckles = grainOf(density.toInt().coerceIn(1, 2))
    val light = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.11f)))
    val line = Stroke(1.dp.toPx())
    onDrawBehind {
        drawOutline(outline, speckles)
        // A bar has the screen's edges for most of its own: nothing to catch the light there.
        if (shape != RectangleShape) drawOutline(outline, light, style = line)
    }
}

private val grains = HashMap<Int, Brush>()

/** Specks of light and dark [speck] pixels across, too small to see as dots. */
private fun grainOf(speck: Int): Brush = grains.getOrPut(speck) {
    val side = 96
    val tile = ImageBitmap(side * speck, side * speck)
    val canvas = Canvas(tile)
    val paint = Paint()
    val random = Random(7)
    for (x in 0 until side) for (y in 0 until side) {
        paint.color = (if (random.nextBoolean()) Color.White else Color.Black).copy(alpha = random.nextFloat() * 0.07f)
        canvas.drawRect((x * speck).toFloat(), (y * speck).toFloat(), ((x + 1) * speck).toFloat(), ((y + 1) * speck).toFloat(), paint)
    }
    ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
}
