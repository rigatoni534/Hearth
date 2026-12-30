package com.rigatoni534.hearth.seasons

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import com.rigatoni534.hearth.weather.chance
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin

/*
 * What's around the shapes on a holiday. Like the weather, it's all worked out from the time.
 */

/** Draws [holiday] at [t] seconds, between the status bar's end at [top] and the dock's [shelf]. [unit] is a dp. */
fun DrawScope.decorations(holiday: Holiday, t: Float, unit: Float, top: Float, shelf: Float, light: Boolean) {
    when (holiday) {
        Holiday.NewYear -> fireworks(t, unit, listOf(Color(0xFFFFD25E), Color(0xFFFF7FB0), Color(0xFF8FB8FF), Color(0xFFB08BF5), Color(0xFF7BE0B0)))
        Holiday.Independence -> fireworks(t, unit, listOf(Color(0xFFFF4B57), if (light) Color(0xFF8FA0C8) else Color(0xFFF7F8FF), Color(0xFF5C8BFF)))
        Holiday.Christmas -> stringLights(t, unit, top)
        Holiday.Halloween -> {
            bats(t, unit, light)
            for ((i, x) in floatArrayOf(0.09f, 0.90f).withIndex()) sitting(Costumes.JackOLantern, x * size.width, shelf, (46 - 8 * i) * unit, i, t, light)
        }
        Holiday.Easter -> {
            for ((i, x) in floatArrayOf(0.07f, 0.15f, 0.93f).withIndex()) sitting(Costumes.Egg, x * size.width, shelf, (24 + 4 * (i % 2)) * unit, i + 1, t, light)
            crossing(t, 15f, shelf, unit) { step -> hoppingBunny(step, light) }
        }
        Holiday.Thanksgiving -> {
            sitting(Costumes.Pumpkin, size.width * 0.92f, shelf, 40 * unit, 0, t, light)
            crossing(t, 22f, shelf, unit) { step -> turkey(step) }
        }
        Holiday.Valentines -> hearts(t, unit)
        Holiday.StPatricks -> {
            rainbow(unit, shelf)
            shamrocks(t, unit)
        }
    }
}

// Fireworks

private const val Apart = 1.9f
private const val Rise = 0.8f
private fun launch(k: Int) = k * Apart + chance(k, 71) * 1.1f
private fun burst(k: Int, w: Float, h: Float) = Offset(w * (0.12f + 0.76f * chance(k, 72)), h * (0.08f + 0.36f * chance(k, 73)))

/** Where fireworks went off after [from] and up to [to] seconds, for everything they push. */
internal fun burstBetween(holiday: Holiday, from: Float, to: Float, w: Float, h: Float): Offset? {
    if (holiday != Holiday.NewYear && holiday != Holiday.Independence) return null
    val now = floor(to / Apart).toInt()
    for (k in now - 1..now) if (launch(k) + Rise > from && launch(k) + Rise <= to) return burst(k, w, h)
    return null
}

private fun DrawScope.fireworks(t: Float, unit: Float, colors: List<Color>) {
    val now = floor(t / Apart).toInt()
    for (k in now - 2..now) {
        val since = t - launch(k)
        if (since < 0) continue
        val at = burst(k, size.width, size.height)
        val color = colors[Math.floorMod(k, colors.size)]
        if (since < Rise) {
            // On its way up, slower and slower.
            fun y(s: Float) = size.height * 0.8f + (at.y - size.height * 0.8f) * (1 - (1 - s / Rise) * (1 - s / Rise))
            val tail = y((since - 0.12f).coerceAtLeast(0f))
            drawLine(color.copy(alpha = 0.7f), Offset(at.x, tail), Offset(at.x, y(since)), 2.4f * unit, StrokeCap.Round)
            continue
        }
        val age = (since - Rise) / 1.9f
        if (age >= 1) continue
        val far = (78 + 70 * chance(k, 74)) * unit
        val gone = (1 - age) * (1 - age)
        if (age < 0.12f) drawCircle(color.copy(alpha = 0.5f * (1 - age / 0.12f)), far * 0.55f, at)
        fun spark(angle: Float, reach: Float, s: Float) = at + Offset(cos(angle), sin(angle)) * (reach * (1 - exp(-3.6f * s))) + Offset(0f, 70 * unit * s * s)
        val n = 26 + (12 * chance(k, 75)).toInt()
        for (ring in 0..1) for (i in 0 until n) {
            val angle = (i + ring * 0.5f) * 2 * PI.toFloat() / n
            val reach = far * (if (ring == 0) 1f else 0.58f) * (0.92f + 0.16f * chance(i + k * 40, 76))
            val twinkle = if (age > 0.45f) 0.55f + 0.45f * sin(t * 24 + i * 2.1f) else 1f
            val shown = if (ring == 0) color else colors[Math.floorMod(k + 1, colors.size)]
            drawLine(shown.copy(alpha = (gone * twinkle).coerceIn(0f, 1f)), spark(angle, reach, (age - 0.07f).coerceAtLeast(0f)), spark(angle, reach, age), (2.6f - 1.2f * age) * unit, StrokeCap.Round)
        }
    }
}

// Christmas

/** Stays the same, so it only has to be worked out once. */
private val wire = Path()
private var wireFor = Offset.Zero

private fun DrawScope.stringLights(t: Float, unit: Float, top: Float) {
    val colors = listOf(Color(0xFFFF5A5F), Color(0xFFFFD25E), Color(0xFF5BD08A), Color(0xFF6EA8FF), Color(0xFFFF9CD2))
    val parts = 4
    val wide = size.width / parts
    val high = top - 10 * unit
    if (wireFor != Offset(wide, high)) {
        wireFor = Offset(wide, high)
        wire.rewind()
        wire.moveTo(0f, high)
        for (i in 0 until parts) wire.quadraticTo((i + 0.5f) * wide, high + 36 * unit, (i + 1) * wide, high)
    }
    drawPath(wire, Color(0xFF3F6B4F), style = Stroke(1.8f * unit))
    val each = 4
    for (i in 0 until parts * each) {
        val p = (i % each + 0.5f) / each
        val x = (i / each + p) * wide
        val y = high + 2 * p * (1 - p) * 36 * unit
        val color = colors[i % colors.size]
        val on = (0.6f + 0.4f * sin(t * 1.9f + i * 2.4f)).coerceIn(0f, 1f)
        // They swing a little.
        val swing = sin(t * 1.1f + i) * unit
        drawCircle(color.copy(alpha = 0.22f * on), 13 * unit, Offset(x + swing, y + 9 * unit))
        drawRect(Color(0xFF3F6B4F), Offset(x - 2.2f * unit, y), Size(4.4f * unit, 4 * unit))
        drawOval(color.copy(alpha = 0.45f + 0.55f * on), Offset(x + swing - 4.2f * unit, y + 3.5f * unit), Size(8.4f * unit, 12 * unit))
    }
}

// What sits on the dock, or walks over it

private fun DrawScope.sitting(costume: Costume, x: Float, shelf: Float, big: Float, pick: Int, t: Float, light: Boolean) {
    translate(x - big / 2, shelf - big * 0.94f) { scale(big, big, Offset.Zero) { with(costume) { paint(Look(pick, 1f, light, null, t)) } } }
}

/** Something that comes by every [every] seconds, there and back. It gets how far it's come, in its own steps. */
private fun DrawScope.crossing(t: Float, every: Float, shelf: Float, unit: Float, draw: DrawScope.(Float) -> Unit) {
    val turn = floor(t / every).toInt()
    // It's away for a while in between.
    val p = (t / every - turn) / 0.7f
    if (p > 1) return
    val back = turn % 2 != 0
    val big = 46 * unit
    val x = -big + (if (back) 1 - p else p) * (size.width + 2 * big)
    val steps = p * (size.width + 2 * big) / (44 * unit)
    translate(x - big / 2, shelf - big) {
        scale(if (back) -big else big, big, Offset.Zero) { translate(if (back) -1f else 0f, 0f) { draw(steps) } }
    }
}

private fun DrawScope.hoppingBunny(steps: Float, light: Boolean) {
    val hop = abs(sin(steps * PI.toFloat()))
    val fur = if (light) Color(0xFFCDBFB4) else Color(0xFFFBF6F0)
    val shade = if (light) Color(0xFFB5A497) else Color(0xFFE4DACF)
    val pink = Color(0xFFFF9CB5)
    translate(0f, -0.42f * hop) {
        rotate(-16 * cos(steps * PI.toFloat()) * (if (sin(steps * PI.toFloat()) >= 0) 1 else -1), Offset(0.45f, 0.7f)) {
            drawCircle(Color.White, 0.09f, Offset(0.09f, 0.68f))
            // Its legs stretch in the air.
            drawLine(shade, Offset(0.27f, 0.88f), Offset(0.27f - 0.18f * hop, 0.95f), 0.1f, StrokeCap.Round)
            drawLine(shade, Offset(0.62f, 0.86f), Offset(0.62f + 0.14f * hop, 0.95f), 0.08f, StrokeCap.Round)
            drawOval(fur, Offset(0.08f, 0.48f), Size(0.62f, 0.44f))
            rotate(-24f - 22 * hop, Offset(0.70f, 0.38f)) {
                drawOval(shade, Offset(0.60f, 0.02f), Size(0.12f, 0.36f))
                drawOval(fur, Offset(0.67f, 0.0f), Size(0.13f, 0.38f))
                drawOval(pink, Offset(0.705f, 0.06f), Size(0.06f, 0.26f))
            }
            drawCircle(fur, 0.19f, Offset(0.75f, 0.50f))
            drawCircle(Color(0xFF453B42), 0.03f, Offset(0.81f, 0.46f))
            drawCircle(pink, 0.03f, Offset(0.93f, 0.51f))
        }
    }
}

private fun DrawScope.turkey(steps: Float) {
    val walk = sin(steps * PI.toFloat() * 2)
    val leg = Color(0xFFE0A03A)
    drawLine(leg, Offset(0.42f, 0.78f), Offset(0.42f + 0.09f * walk, 0.98f), 0.04f, StrokeCap.Round)
    drawLine(leg, Offset(0.52f, 0.78f), Offset(0.52f - 0.09f * walk, 0.98f), 0.04f, StrokeCap.Round)
    translate(0f, 0.02f * abs(walk)) {
        val feathers = listOf(Color(0xFFC23B2E), Color(0xFFF0A23A), Color(0xFF8A5A3B))
        for (i in 0 until 7) rotate(-100f + i * 22, Offset(0.40f, 0.62f)) { drawOval(feathers[i % 3], Offset(0.32f, 0.08f), Size(0.16f, 0.5f)) }
        drawOval(Color(0xFF7A4B30), Offset(0.22f, 0.42f), Size(0.48f, 0.42f))
        drawOval(Color(0xFF99633F), Offset(0.30f, 0.52f), Size(0.26f, 0.20f))
        drawLine(Color(0xFF7A4B30), Offset(0.62f, 0.56f), Offset(0.74f, 0.34f), 0.13f, StrokeCap.Round)
        drawCircle(Color(0xFF7A4B30), 0.095f, Offset(0.76f, 0.30f))
        drawLine(leg, Offset(0.84f, 0.30f), Offset(0.91f, 0.33f), 0.05f, StrokeCap.Round)
        drawLine(Color(0xFFE0394A), Offset(0.84f, 0.36f), Offset(0.83f, 0.45f), 0.045f, StrokeCap.Round)
        drawCircle(Color.White, 0.028f, Offset(0.78f, 0.28f))
        drawCircle(Color(0xFF2B2A3A), 0.016f, Offset(0.785f, 0.28f))
    }
}

// What flies, falls or floats

private fun DrawScope.bats(t: Float, unit: Float, light: Boolean) {
    val color = if (light) Color(0xFF3B3350) else Color(0xFF8D7BB8)
    for (i in 0 until 5) {
        val turn = t * (0.06f + 0.035f * chance(i, 81)) + chance(i, 82)
        val p = turn % 1f
        val right = (i + turn.toInt()) % 2 == 0
        val x = (if (right) p else 1 - p) * (size.width + 120 * unit) - 60 * unit
        val y = size.height * (0.08f + 0.34f * chance(i + 7 * turn.toInt(), 83)) + sin(t * 1.3f + i * 2) * 22 * unit
        val big = (15 + 9 * chance(i, 84)) * unit
        val flap = sin(t * (9 + 3 * chance(i, 85)) + i)
        val wings = Path().apply {
            for (side in intArrayOf(-1, 1)) {
                moveTo(x, y - 0.15f * big)
                quadraticTo(x + side * 0.7f * big, y - (0.5f + 0.7f * flap) * big, x + side * 1.55f * big, y - 0.75f * flap * big)
                quadraticTo(x + side * 1.15f * big, y + (0.1f - 0.4f * flap) * big, x + side * 0.95f * big, y + (0.42f - 0.3f * flap) * big)
                quadraticTo(x + side * 0.7f * big, y + 0.05f * big, x + side * 0.42f * big, y + 0.42f * big)
                quadraticTo(x + side * 0.25f * big, y + 0.2f * big, x, y + 0.45f * big)
                close()
            }
        }
        drawPath(wings, color)
        drawOval(color, Offset(x - 0.2f * big, y - 0.35f * big), Size(0.4f * big, 0.85f * big))
        for (side in intArrayOf(-1, 1)) {
            drawLine(color, Offset(x + side * 0.1f * big, y - 0.28f * big), Offset(x + side * 0.14f * big, y - 0.5f * big), 0.1f * big, StrokeCap.Round)
            drawCircle(Color(0xFFFFD25E), 0.05f * big, Offset(x + side * 0.08f * big, y - 0.14f * big))
        }
    }
}

private fun DrawScope.hearts(t: Float, unit: Float) {
    val colors = listOf(Color(0xFFF0476B), Color(0xFFFF8FB0), Color(0xFFFFC2DB))
    for (i in 0 until 16) {
        val turn = t * (0.05f + 0.05f * chance(i, 91)) + chance(i, 92)
        val p = turn % 1f
        val big = (12 + 20 * chance(i, 93)) * unit
        val x = size.width * chance(i + 19 * turn.toInt(), 94) + sin(t * 0.9f + i) * 16 * unit
        val y = size.height * (1.05f - 1.15f * p)
        translate(x - big / 2, y - big / 2) {
            rotate(sin(t * 0.8f + i * 2) * 14, Offset(big / 2, big / 2)) { scale(big, big, Offset.Zero) { drawPath(Costumes.HeartPath, colors[i % 3].copy(alpha = 0.75f * minOf(1f, (1 - p) * 3, p * 8))) } }
        }
    }
}

private fun DrawScope.shamrocks(t: Float, unit: Float) {
    for (i in 0 until 16) {
        val turn = t * (0.05f + 0.04f * chance(i, 95)) + chance(i, 96)
        val p = turn % 1f
        val big = (16 + 16 * chance(i, 97)) * unit
        val x = size.width * chance(i + 23 * turn.toInt(), 98) + sin(t * 0.8f + i) * 20 * unit
        translate(x - big / 2, size.height * (-0.05f + 1.1f * p) - big / 2) {
            rotate(t * 40 * (chance(i, 99) - 0.5f) + i * 40, Offset(big / 2, big / 2)) { scale(big, big, Offset.Zero) { drawPath(Costumes.ShamrockPath, (if (i % 5 == 0) Color(0xFFF2C14E) else Color(0xFF55B36B)).copy(alpha = 0.8f)) } }
        }
    }
}

private fun DrawScope.rainbow(unit: Float, shelf: Float) {
    val colors = listOf(Color(0xFFFF5A5F), Color(0xFFFF9F45), Color(0xFFFFD84D), Color(0xFF5BD08A), Color(0xFF5CA8FF), Color(0xFFA07BFF))
    for ((i, c) in colors.withIndex()) {
        val r = size.width * 0.78f - i * 11 * unit
        drawArc(c.copy(alpha = 0.30f), 180f, 180f, false, Offset(size.width / 2 - r, shelf - r), Size(r * 2, r * 2), style = Stroke(11 * unit))
    }
}
