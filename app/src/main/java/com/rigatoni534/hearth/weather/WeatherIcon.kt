@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.weather

import androidx.compose.foundation.Canvas
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.graphics.shapes.toPath
import kotlin.math.cos
import kotlin.math.sin

/*
 * The condition icons: soft, chunky shapes in Material 3 Expressive's style, drawn on a grid of
 * 100 by 100. The sun and the snowflakes turn when they're given the time.
 */

private val SunTop = Color(0xFFFFD75E)
private val SunBottom = Color(0xFFFF9D2E)
private val MoonTop = Color(0xFFFFF1C9)
private val MoonBottom = Color(0xFFE9C46A)
private val Water = Color(0xFF4FA8FF)
private val Ice = Color(0xFF9ADCFF)
private val BoltTop = Color(0xFFFFE066)
private val BoltBottom = Color(0xFFFFA51F)

/** [seconds] makes it move. Without it it stands still. On something [light], white clouds are a little darker, so they can be seen. */
@Composable
fun WeatherIcon(sky: Sky, day: Boolean, modifier: Modifier = Modifier, light: Boolean = MaterialTheme.colorScheme.surface.luminance() > 0.5f, seconds: () -> Float = { 0f }) {
    Canvas(modifier.semantics { contentDescription = sky.label }) {
        val s = size.minDimension / 100f
        translate((size.width - 100 * s) / 2, (size.height - 100 * s) / 2) { scale(s, Offset.Zero) { weatherIcon(sky, day, light, seconds()) } }
    }
}

private fun DrawScope.weatherIcon(sky: Sky, day: Boolean, light: Boolean, t: Float) {
    fun cloud(x: Float, y: Float, s: Float, dark: Boolean = false, darker: Boolean = false) = cloud(x, y, s, dark, darker, light)
    fun behind(x: Float, y: Float, r: Float) = if (day) sun(x, y, r, t) else moon(x, y, r * 0.86f)
    when (sky) {
        Sky.Clear -> if (day) sun(50f, 50f, 44f, t) else {
            moon(47f, 52f, 36f)
            star(78f, 24f, 10f)
            star(90f, 48f, 5.5f)
        }
        Sky.FewClouds -> {
            behind(63f, 38f, 31f)
            cloud(40f, 63f, 0.82f)
        }
        Sky.Cloudy -> {
            cloud(62f, 41f, 0.66f, dark = true)
            cloud(43f, 60f, 0.92f)
        }
        Sky.Fog -> {
            cloud(50f, 40f, 0.86f)
            for ((i, w) in listOf(62f, 78f, 50f).withIndex()) {
                val x = 50f + sin(t * 0.8f + i * 2) * 4 + if (i == 1) 5 else -3
                line(Offset(x - w / 2, 70f + i * 11), Offset(x + w / 2, 70f + i * 11), Color(0xFFB9C7D8), 6.5f)
            }
        }
        Sky.Drizzle -> {
            behind(66f, 30f, 24f)
            cloud(46f, 45f, 0.86f)
            drop(34f, 78f, 0.8f, Water)
            drop(56f, 82f, 0.8f, Water)
        }
        Sky.Rain -> {
            cloud(50f, 40f, 0.96f, dark = true)
            drop(27f, 77f, 0.95f, Water)
            drop(50f, 84f, 0.95f, Water)
            drop(73f, 77f, 0.95f, Water)
        }
        Sky.Downpour -> {
            cloud(50f, 36f, 0.98f, dark = true, darker = true)
            for ((i, x) in listOf(24f, 41f, 58f, 75f).withIndex()) {
                val y = if (i % 2 == 0) 66f else 72f
                line(Offset(x + 4, y), Offset(x - 4, y + 21), Water, 7f)
            }
        }
        Sky.Sleet -> {
            cloud(50f, 40f, 0.94f, dark = true)
            drop(32f, 80f, 0.9f, Water)
            flake(64f, 80f, 13f, t)
        }
        Sky.Snow -> {
            cloud(50f, 39f, 0.94f)
            flake(31f, 80f, 13f, t)
            flake(66f, 82f, 13f, -t)
        }
        Sky.Blizzard -> {
            cloud(50f, 34f, 0.98f, dark = true)
            flake(24f, 72f, 12f, t)
            flake(52f, 83f, 14f, -t)
            flake(79f, 71f, 12f, t)
        }
        Sky.Thunder -> {
            cloud(50f, 37f, 0.98f, dark = true, darker = true)
            drop(25f, 80f, 0.8f, Water)
            drop(78f, 80f, 0.8f, Water)
            bolt(52f, 74f, 1f)
        }
    }
}

private val SunShape by lazy { MaterialShapes.VerySunny.toPath().asComposePath() }

private fun DrawScope.sun(x: Float, y: Float, r: Float, t: Float) {
    val bounds = SunShape.getBounds()
    rotate(t * 12 % 360, Offset(x, y)) {
        translate(x, y) {
            scale(r * 2 / bounds.maxDimension, Offset.Zero) {
                translate(-bounds.center.x, -bounds.center.y) {
                    drawPath(SunShape, Brush.verticalGradient(listOf(SunTop, SunBottom), bounds.top, bounds.bottom))
                }
            }
        }
    }
    drawCircle(Color.White.copy(alpha = 0.28f), r * 0.5f, Offset(x, y))
}

private fun DrawScope.moon(x: Float, y: Float, r: Float) {
    val full = Path().apply { addOval(Rect(Offset(x, y), r)) }
    val shade = Path().apply { addOval(Rect(Offset(x + r * 0.52f, y - r * 0.36f), r * 0.84f)) }
    drawPath(Path.combine(PathOperation.Difference, full, shade), Brush.verticalGradient(listOf(MoonTop, MoonBottom), y - r, y + r))
}

private fun DrawScope.star(x: Float, y: Float, r: Float) {
    val p = Path()
    for (i in 0 until 4) {
        val a = Math.toRadians(i * 90.0 - 90).toFloat()
        val b = Math.toRadians(i * 90.0 - 45).toFloat()
        val tip = Offset(x + cos(a) * r, y + sin(a) * r)
        if (i == 0) p.moveTo(tip.x, tip.y)
        val c = Math.toRadians(i * 90.0).toFloat()
        p.quadraticTo(x + cos(b) * r * 0.2f, y + sin(b) * r * 0.2f, x + cos(c) * r, y + sin(c) * r)
    }
    drawPath(p, MoonTop)
}

/** The outline of a cloud around [x], [y], about 90 wide at [s] = 1. */
internal fun cloudPath(x: Float, y: Float, s: Float): Path {
    val parts = Path()
    fun puff(dx: Float, dy: Float, r: Float) = Path().apply { addOval(Rect(Offset(x + dx * s, y + dy * s), r * s)) }
    parts.addRoundRect(androidx.compose.ui.geometry.RoundRect(x - 44 * s, y - 6 * s, x + 44 * s, y + 25 * s, 15.5f * s, 15.5f * s))
    return listOf(puff(-20f, -4f, 17f), puff(5f, -11f, 24f), puff(27f, 3f, 14f)).fold(parts) { all, one -> Path.combine(PathOperation.Union, all, one) }
}

private fun DrawScope.cloud(x: Float, y: Float, s: Float, dark: Boolean, darker: Boolean, light: Boolean) {
    val (top, bottom) = when {
        darker -> Color(0xFF9FB0C8) to Color(0xFF64768F)
        dark -> Color(0xFFCBD7E6) to Color(0xFF8FA2BB)
        light -> Color(0xFFE3ECF7) to Color(0xFF9DB4D0)
        else -> Color(0xFFFFFFFF) to Color(0xFFC3D3E6)
    }
    drawPath(cloudPath(x, y, s), Brush.verticalGradient(listOf(top, bottom), y - 34 * s, y + 25 * s))
}

private fun DrawScope.drop(x: Float, y: Float, s: Float, color: Color) {
    val p = Path().apply {
        moveTo(x + 4 * s, y - 13 * s)
        cubicTo(x + 9 * s, y - 3 * s, x + 9 * s, y + 9 * s, x - 1 * s, y + 9 * s)
        cubicTo(x - 11 * s, y + 9 * s, x - 9 * s, y - 2 * s, x + 4 * s, y - 13 * s)
        close()
    }
    drawPath(p, color)
    drawPath(p, color, style = Stroke(2.5f * s, join = StrokeJoin.Round))
}

private fun DrawScope.flake(x: Float, y: Float, r: Float, t: Float) = rotate(t * 25 % 360, Offset(x, y)) {
    for (i in 0 until 3) {
        val a = Math.toRadians(i * 60.0 + 30).toFloat()
        val to = Offset(cos(a) * r, sin(a) * r)
        line(Offset(x, y) - to, Offset(x, y) + to, Ice, 5.5f)
    }
    drawCircle(Color.White, 2.6f, Offset(x, y))
}

private fun DrawScope.bolt(x: Float, y: Float, s: Float) {
    val p = Path().apply {
        moveTo(x + 6 * s, y - 25 * s)
        lineTo(x - 14 * s, y + 4 * s)
        lineTo(x - 1 * s, y + 4 * s)
        lineTo(x - 7 * s, y + 24 * s)
        lineTo(x + 15 * s, y - 5 * s)
        lineTo(x + 2 * s, y - 5 * s)
        close()
    }
    val fill = Brush.verticalGradient(listOf(BoltTop, BoltBottom), y - 25 * s, y + 24 * s)
    drawPath(p, fill)
    drawPath(p, fill, style = Stroke(5 * s, join = StrokeJoin.Round))
}

private fun DrawScope.line(from: Offset, to: Offset, color: Color, width: Float) = drawLine(color, from, to, width, StrokeCap.Round)
