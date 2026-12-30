package com.rigatoni534.hearth.weather

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.rigatoni534.hearth.ui.Mesh
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin

/*
 * What falls, flashes and drifts. Everything's worked out from the time alone, so there's nothing to
 * keep track of: the same moment always looks the same.
 */

/** A number from 0 to 1 that belongs to [i], always the same one. */
internal fun chance(i: Int, salt: Int = 0): Float {
    var h = i * 374_761_393 + salt * 668_265_263
    h = (h xor (h ushr 13)) * 1_274_126_177
    return ((h xor (h ushr 16)) and 0xFFFFFF) / 16_777_216f
}

private const val Turn = (2 * PI).toFloat()

/** What the effects need to know. */
data class Effects(
    val sky: Sky,
    val light: Light,
    val season: Season,
    /** How hard it's blowing, from 0 to 1. */
    val wind: Float,
    /** What falls is drawn in this: white over a picture, something darker over a light homescreen. */
    val color: Color = Color.White,
    /** Only over the homescreen: that has no sun, stars or fog of its own. */
    val alone: Boolean = false,
    /** How thick fog is. Less where there's text right on it. */
    val haze: Float = 1f,
)

/**
 * Draws [fx] at [t] seconds. [unit] is how big a dp is: the drops are the same size on a small widget.
 * [ground] says how high the water or snow on the ground comes at an x, when there's some.
 */
fun DrawScope.weatherEffects(fx: Effects, t: Float, unit: Float, ground: ((Float) -> Float)? = null) {
    if (fx.alone) skyGlow(fx, t, unit)
    when (fx.sky) {
        Sky.Drizzle -> rain(fx, t, unit, 0.35f, 0.75f, ground)
        Sky.Rain -> rain(fx, t, unit, 0.8f, 1f, ground)
        Sky.Downpour -> rain(fx, t, unit, 1.6f, 1.25f, ground)
        Sky.Thunder -> {
            lightning(fx, t, unit, ground)
            rain(fx, t, unit, 1.3f, 1.2f, ground)
        }
        Sky.Sleet -> {
            rain(fx, t, unit, 0.45f, 0.9f, ground)
            snow(fx, t, unit, 0.4f, 1.6f)
        }
        Sky.Snow -> snow(fx, t, unit, 0.9f, 1f)
        Sky.Blizzard -> snow(fx, t, unit, 2.2f, 1.9f)
        Sky.Fog -> fog(fx, t)
        else -> {}
    }
    if (!fx.sky.wet && fx.wind > 0.55f) gusts(fx, t, unit)
}

/** How many there are in this much room, for [each] in a square of 100 dp. */
private fun DrawScope.count(each: Float, unit: Float) = (size.width * size.height / (10_000 * unit * unit) * each).toInt().coerceIn(3, 420)

private val drops by lazy { Mesh() }

private fun DrawScope.rain(fx: Effects, t: Float, unit: Float, much: Float, speed: Float, ground: ((Float) -> Float)?) {
    val lean = 0.06f + fx.wind * 0.45f
    val n = count(9f * much, unit)
    val canvas = drawContext.canvas.nativeCanvas
    for (i in 0 until n) {
        // The near ones are longer, faster and easier to see.
        val near = 0.45f + 0.55f * chance(i, 1)
        val length = (15 + 11 * near) * unit * speed
        val fall = 620 * unit * near * speed
        val high = size.height + length
        val y = (chance(i, 2) * high + t * fall) % high
        val wide = size.width + size.height * lean
        val x = chance(i + 31 * floor((chance(i, 2) * high + t * fall) / high).toInt(), 3) * wide - y * lean + 0f
        if (ground != null && y - length > ground(x)) continue
        drops.line(canvas, x, y - length, x - length * lean, y, 1.5f * unit * near, fx.color.copy(alpha = 0.16f + 0.34f * near).toArgb())
    }
    drops.draw(canvas)
    // Where they land.
    for (i in 0 until (size.width / unit / 16 * much).toInt().coerceIn(2, 60)) {
        val turn = landings(i, t)
        val age = turn % 1f
        val x = chance(i + 57 * turn.toInt(), 7) * size.width
        val deep = chance(i + 57 * turn.toInt(), 8) * 9 * unit
        val floor = ground?.invoke(x) ?: size.height
        // On the floor they're spread out towards you, and on water too.
        val at = Offset(x, if (floor < size.height - 12 * unit) floor + deep else size.height - deep - 2 * unit)
        val r = (2 + 7 * age) * unit
        drawOval(fx.color.copy(alpha = 0.4f * (1 - age)), at - Offset(r, r * 0.3f), Size(r * 2, r * 0.6f), style = Stroke(1.1f * unit))
    }
}

private fun DrawScope.snow(fx: Effects, t: Float, unit: Float, much: Float, speed: Float) {
    val n = count(7.5f * much, unit)
    val drift = fx.wind * 90 * unit * speed
    for (i in 0 until n) {
        val near = 0.35f + 0.65f * chance(i, 11)
        val r = (0.9f + 2.5f * near * near) * unit
        val high = size.height + r * 4
        val y = (chance(i, 12) * high + t * 46 * unit * near * speed) % high - r * 2
        val wide = size.width + r * 8
        val sway = sin(t * (0.6f + chance(i, 14)) + i) * 9 * unit * near
        val x = ((chance(i, 13) * wide + sway - t * drift * near) % wide + wide) % wide - r * 4
        drawCircle(fx.color.copy(alpha = 0.4f + 0.55f * near), r, Offset(x, y))
    }
}

/** More of a glow than a flash. */
private fun DrawScope.lightning(fx: Effects, t: Float, unit: Float, ground: ((Float) -> Float)?) {
    val which = strikeNear(t)
    val since = t - strikeTime(which)
    if (since !in 0f..0.9f) return
    val bright = (1 - since / 0.9f).pow(2)
    // In a picture it stays away from the text.
    val from = if (fx.alone) boltAt(which, 0f, size.width, size.height, unit) else size.width * (0.55f + 0.3f * chance(which, 22))
    // Pale light can't be seen on a light homescreen.
    val dark = fx.color == Color.White
    drawRect(Brush.radialGradient(listOf(Color(0xFFDDE6FF).copy(alpha = 0.34f * bright), Color(0xFFDDE6FF).copy(alpha = 0.06f * bright)), Offset(from, 0f), size.maxDimension))
    if (fx.alone) {
        // The whole homescreen lights up, and it comes all the way down.
        drawRect(Color(0xFFDDE6FF).copy(alpha = 0.16f * bright))
        if (since > 0.6f) return
        val main = Path()
        val arms = Path()
        boltPath(which, size.width, size.height, ground?.invoke(boltAt(which, 1f, size.width, size.height, unit)) ?: size.height, unit, main, arms)
        val flicker = if (since in 0.10f..0.16f) 0.35f else 1f
        val seen = (1 - since / 0.6f).coerceIn(0f, 1f) * flicker
        val glow = if (dark) Color(0xFFBFD0FF) else Color(0xFFFFB020)
        val core = if (dark) Color(0xFFFFFBEA) else Color(0xFFFFA000)
        fun line(path: Path, width: Float, color: Color) = drawPath(path, color, style = Stroke(width * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
        line(arms, 6f, glow.copy(alpha = seen * 0.16f))
        line(main, 20f, glow.copy(alpha = seen * 0.14f))
        line(main, 10f, glow.copy(alpha = seen * 0.28f))
        line(arms, 1.6f, core.copy(alpha = seen * 0.8f))
        line(main, 3.6f, core.copy(alpha = seen))
        return
    }
    if (since > 0.45f) return
    val bolt = Path()
    val deep = size.height * 0.62f
    val steps = 7
    bolt.moveTo(from, -4 * unit)
    for (i in 1..steps) {
        val to = Offset(from + (chance(which * 13 + i, 23) - 0.5f) * 44 * unit + i * 5 * unit * (chance(which, 24) - 0.5f), deep * i / steps)
        bolt.lineTo(to.x, to.y)
        if (i == 3 || i == 5) {
            val side = if (chance(which * 7 + i, 25) > 0.5f) 1 else -1
            bolt.moveTo(to.x, to.y)
            bolt.lineTo(to.x + side * 16 * unit, to.y + deep * 0.12f)
            bolt.lineTo(to.x + side * 21 * unit, to.y + deep * 0.22f)
            bolt.moveTo(to.x, to.y)
        }
    }
    val seen = (1 - since / 0.45f).coerceIn(0f, 1f)
    drawPath(bolt, (if (dark) Color(0xFFFFF3C4) else Color(0xFFFFB020)).copy(alpha = seen * 0.25f), style = Stroke(7 * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(bolt, (if (dark) Color(0xFFFFFBEA) else Color(0xFFFFA000)).copy(alpha = seen), style = Stroke(2.2f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.fog(fx: Effects, t: Float) {
    for (i in 0 until 4) {
        val w = size.width * (1.1f + 0.5f * chance(i, 31))
        val h = size.height * 0.30f
        val x = size.width / 2 + sin(t * 0.09f * (1 + chance(i, 32)) + i * 1.9f) * size.width * 0.35f
        val y = size.height * (0.34f + 0.19f * i)
        // A round glow, pressed flat, so it's soft all around.
        scale(1f, h / w * 1.6f, Offset(x, y)) {
            drawCircle(Brush.radialGradient(listOf(fx.color.copy(alpha = (if (fx.alone) 0.16f else 0.42f) * fx.haze), fx.color.copy(alpha = 0f)), Offset(x, y), w / 2), w / 2, Offset(x, y))
        }
    }
}

/** Lines of wind, and what it takes along in this season. */
private fun DrawScope.gusts(fx: Effects, t: Float, unit: Float) {
    for (i in 0 until 4) {
        val turn = t * 0.22f + chance(i, 41)
        val p = turn % 1f
        val y = size.height * (0.15f + 0.7f * chance(i + 9 * turn.toInt(), 42))
        // Where the rain and the leaves go too.
        val x = size.width + 120 * unit - p * (size.width + 240 * unit)
        val path = Path().apply {
            moveTo(x + 70 * unit, y)
            cubicTo(x + 40 * unit, y - 9 * unit, x + 20 * unit, y + 9 * unit, x, y)
        }
        drawPath(path, fx.color.copy(alpha = 0.34f * sin(p * PI.toFloat())), style = Stroke(1.8f * unit, cap = StrokeCap.Round))
    }
    val colors = when (fx.season) {
        Season.Autumn -> listOf(Color(0xFFE8863A), Color(0xFFD3542E), Color(0xFFF0B63C))
        Season.Spring -> listOf(Color(0xFFFFC4DC), Color(0xFFFFE3EE))
        Season.Summer -> listOf(Color(0xFF8CC63F), Color(0xFF6BAA35))
        Season.Winter -> return
    }
    for (i in 0 until 7) leaf(fx, t * 1.6f, unit, i, colors)
}

/** One leaf or petal on its way through the air. */
internal fun DrawScope.leaf(fx: Effects, t: Float, unit: Float, i: Int, colors: List<Color>) {
    val turn = t * (0.055f + 0.04f * chance(i, 51)) + chance(i, 52)
    val p = turn % 1f
    val x = size.width * (1.1f - 1.2f * p) + sin(t * 0.9f + i) * 14 * unit
    val y = size.height * (0.08f + 0.35f * chance(i + 5 * turn.toInt(), 53)) + p * size.height * 0.55f + sin(t * 1.7f + i * 2) * 7 * unit
    rotate(t * 70 * (chance(i, 54) - 0.5f) * 2 + i * 50, Offset(x, y)) {
        val squeeze = 0.35f + 0.65f * abs(sin(t * 1.3f + i))
        drawOval(colors[i % colors.size], Offset(x - 4.2f * unit, y - 2.3f * unit * squeeze), Size(8.4f * unit, 4.6f * unit * squeeze))
    }
}

/** For the homescreen: warmth in the corner on a clear day, stars at night, passing clouds. */
private fun DrawScope.skyGlow(fx: Effects, t: Float, unit: Float) {
    val open = fx.sky == Sky.Clear || fx.sky == Sky.FewClouds
    if (!open) return
    if (fx.light == Light.Night) stars(t, unit, size.height * 0.7f, 34, fx.color)
    else {
        val warm = if (fx.light == Light.Golden) Color(0xFFFF8A4C) else Color(0xFFFFC94D)
        val at = Offset(size.width, 0f)
        val breathe = 1 + 0.04f * sin(t * 0.5f)
        drawCircle(Brush.radialGradient(listOf(warm.copy(alpha = 0.42f), warm.copy(alpha = 0.12f), warm.copy(alpha = 0f)), at, 330 * unit * breathe), 330 * unit * breathe, at)
        for (i in 0 until 5) rotate(100f + i * 16 + sin(t * 0.12f + i) * 4, at) {
            drawPath(
                Path().apply {
                    moveTo(at.x, at.y)
                    lineTo(at.x + 620 * unit, at.y - 24 * unit)
                    lineTo(at.x + 620 * unit, at.y + 24 * unit)
                    close()
                },
                Brush.radialGradient(listOf(warm.copy(alpha = 0.08f), warm.copy(alpha = 0f)), at, 560 * unit),
            )
        }
    }
}

/** Stars that twinkle down to [low], and once in a while one that falls. */
internal fun DrawScope.stars(t: Float, unit: Float, low: Float, n: Int, color: Color = Color.White) {
    for (i in 0 until n) {
        val twinkle = 0.45f + 0.55f * abs(sin(t * (0.4f + chance(i, 61)) + i * Turn * 0.3f))
        // Fewer near the ground.
        val y = low * chance(i, 63).pow(1.5f)
        drawCircle(color.copy(alpha = 0.85f * twinkle), (0.6f + 1.1f * chance(i, 62)) * unit, Offset(size.width * chance(i, 64), y))
    }
    val every = 11f
    val which = floor(t / every).toInt()
    val since = (t - which * every) / 0.9f
    if (since < 1f) {
        val from = Offset(size.width * (0.25f + 0.6f * chance(which, 65)), low * 0.3f * chance(which, 66))
        val head = from + Offset(-110 * unit * since, 44 * unit * since)
        val tail = head + Offset(38 * unit, -15 * unit)
        drawLine(Brush.linearGradient(listOf(color.copy(alpha = 1 - since), color.copy(alpha = 0f)), head, tail), head, tail, 1.6f * unit, StrokeCap.Round)
    }
}
