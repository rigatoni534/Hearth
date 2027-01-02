package com.rigatoni534.hearth.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.rigatoni534.hearth.Prefs
import com.rigatoni534.hearth.apps.IconKind
import com.rigatoni534.hearth.hearth
import kotlin.random.Random

/*
 * What floats over something shows it through. Frosted glass blurs it, the same as PastaPlayer's (since its 2.0.4):
 * airy, with a satin sheen, fine grain and a thin lit edge.
 * Liquid glass also bends it at the edges, the way RigaGlass does (github.com/rigatoni534/RigaGlass,
 * MIT). Both can be turned off, and both can be on. Drawn by Kyant's Backdrop (Apache 2.0).
 */

/** Lists and menus keep at least this much of their colour, so there's always something to read their text on. */
private const val PopupTint = 0.5f

/** The light liquid glass catches along its edge, from the top left. */
private val LiquidEdge = Highlight(width = 1.dp, alpha = 0.6f)

/** What's under the glass, to be recorded with `layerBackdrop`, or null when nothing's going to look through: glass is off, or this is a phone before Android 12, which can't blur. */
@Composable
fun rememberFrost(): LayerBackdrop? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val hearth = LocalContext.current.hearth
    val prefs = hearth.prefs
    val icons = prefs.glassIcons || hearth.looks.all.values.any { it.kind == IconKind.Glass }
    if (!prefs.frostedGlass && !prefs.liquidGlass && !icons) return null
    val under = rememberLayerBackdrop()
    // Each icon looks at it. As a picture it's drawn once for all of them, and not again for each.
    SideEffect { under.graphicsLayer.compositingStrategy = if (icons) CompositingStrategy.Offscreen else CompositingStrategy.Auto }
    return under
}

/**
 * A surface of [color] in [shape], of the glass that's picked in Hearth's settings, over [under]. Without that it's just [color].
 * A [popup] is full of text, and stays easy to read.
 */
@Composable
fun Modifier.frosted(under: Backdrop?, shape: Shape, color: Color, popup: Boolean = false): Modifier {
    if (under == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return background(color, shape)
    val prefs = LocalContext.current.hearth.prefs
    val tint = prefs.frostTint.coerceAtLeast(if (popup) PopupTint else 0f)
    return when {
        prefs.liquidGlass -> liquid(under, shape, color, prefs, tint)
        prefs.frostedGlass -> drawBackdrop(
            backdrop = under,
            shape = { shape },
            effects = {
                vibrancy()
                blur(frostBlur(prefs).toPx())
                // Nothing's past the edges of the screen: with that blurred in, a bar there would be see-through.
                padding = 0f
            },
            highlight = null,
            shadow = null,
            onDrawSurface = { drawRect(color.copy(alpha = color.alpha * tint)) },
        ).frostFinish(shape, prefs)
        else -> background(color, shape)
    }
}

@Composable
private fun Modifier.liquid(under: Backdrop, shape: Shape, color: Color, prefs: Prefs, frostTint: Float): Modifier {
    val frosted = prefs.frostedGlass
    val bend = prefs.glassBend
    val rainbow = prefs.glassRainbow
    val scheme = MaterialTheme.colorScheme
    // The plain greys become a thin smoke, so the glass looks clear and not dirty. Real colours stay.
    val plain = color == scheme.surfaceContainer || color == scheme.surfaceContainerHigh || color == scheme.surfaceContainerHighest
    val tint = when {
        frosted -> color.copy(alpha = color.alpha * frostTint)
        else -> (if (plain) scheme.surface else color).copy(alpha = (if (plain) 0.38f else 0.5f) * (1.35f - 0.7f * prefs.glassClarity))
    }
    // The lens only knows rounded corners.
    val bends = shape is CornerBasedShape && bend > 0.01f
    val glass = drawBackdrop(
        backdrop = under,
        shape = { shape },
        effects = {
            vibrancy()
            blur((if (frosted) frostBlur(prefs) * 0.55f else 3.dp).toPx())
            if (bends) lens(16.dp.toPx() * bend, 32.dp.toPx() * bend, chromaticAberration = rainbow)
        },
        highlight = { LiquidEdge },
        shadow = null,
        onDrawSurface = { drawRect(tint) },
    )
    return if (frosted) glass.frostFinish(shape, prefs, edge = false) else glass
}

/** Past 32 dp it takes a lot more work, so that's only for who asks for it. */
private fun frostBlur(prefs: Prefs): Dp = (36f * prefs.frostBlur).let { if (prefs.frostSmooth) it * 1.3f else it.coerceAtMost(32f) }.dp

/** What makes a tinted blur read as frosted glass: a satin sheen, fine grain, and light caught along its [edge]. */
fun Modifier.frostFinish(shape: Shape, prefs: Prefs, edge: Boolean = true): Modifier = drawWithCache {
    val matte = prefs.frostMatte
    val grain = prefs.frostGrain
    val lit = if (edge) prefs.frostEdge else 0f
    val outline = shape.createOutline(size, layoutDirection, this)
    val speckles = if (grain > 0.02f) grainOf(density.toInt().coerceIn(1, 2), (grain * 10f).toInt().coerceIn(1, 10)) else null
    val sheen = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.14f * matte), Color.White.copy(alpha = 0.025f * matte)))
    val light = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.42f * lit), Color.White.copy(alpha = 0.08f * lit), Color.White.copy(alpha = 0.18f * lit)))
    val line = Stroke((0.55f + 0.75f * lit).dp.toPx())
    onDrawBehind {
        if (matte > 0.02f) drawOutline(outline, sheen)
        if (speckles != null) drawOutline(outline, speckles)
        // A bar has the screen's edges for most of its own: nothing to catch the light there.
        if (lit > 0.02f && shape != RectangleShape) drawOutline(outline, light, style = line)
    }
}

private val grains = HashMap<Long, Brush>()

/** Fine specks of light and dark [speck] pixels across, stronger with a higher [level] (1 to 10). */
private fun grainOf(speck: Int, level: Int): Brush = grains.getOrPut((speck.toLong() shl 8) or level.toLong()) {
    val side = 96
    val tile = ImageBitmap(side * speck, side * speck)
    val canvas = Canvas(tile)
    val paint = Paint()
    val random = Random(7)
    for (x in 0 until side) for (y in 0 until side) {
        paint.color = (if (random.nextBoolean()) Color.White else Color.Black).copy(alpha = random.nextFloat() * 0.008f * level)
        canvas.drawRect((x * speck).toFloat(), (y * speck).toFloat(), ((x + 1) * speck).toFloat(), ((y + 1) * speck).toFloat(), paint)
    }
    ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
}
