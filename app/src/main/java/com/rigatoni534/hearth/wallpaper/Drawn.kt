@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.wallpaper

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Wallpapers that stand still: Material's shapes, in the theme's colours, for any size of screen. */
enum class Drawn(val label: String) {
    Bloom("Bloom"), Hills("Hills"), Rings("Rings"), Tiles("Tiles"), Ribbons("Ribbons"), Pebbles("Pebbles"), Glow("Glow"), Plain("Plain");

    internal fun draw(on: DrawScope, scheme: ColorScheme) = with(on) {
        val back = scheme.surfaceContainerLow
        // Soft enough to read names on.
        val one = lerp(back, scheme.primaryContainer, 0.62f)
        val two = lerp(back, scheme.tertiaryContainer, 0.62f)
        val three = lerp(back, scheme.secondaryContainer, 0.62f)
        val w = size.width
        val h = size.height
        val s = min(w, h)
        if (this@Drawn == Plain) return@with drawRect(scheme.surface)
        drawRect(back)
        when (this@Drawn) {
            Bloom -> {
                shape(MaterialShapes.Cookie12Sided, Offset(w * 0.86f, h * 0.12f), s * 1.15f, one, 12f)
                shape(MaterialShapes.Flower, Offset(w * 0.1f, h * 0.46f), s * 0.72f, three, 8f)
                shape(MaterialShapes.SoftBurst, Offset(w * 0.78f, h * 0.62f), s * 0.6f, two, 20f)
                shape(MaterialShapes.Cookie9Sided, Offset(w * 0.2f, h * 0.94f), s * 1.05f, lerp(one, two, 0.5f), 0f)
                shape(MaterialShapes.Clover4Leaf, Offset(w * 0.52f, h * 0.36f), s * 0.2f, lerp(one, scheme.primary, 0.25f), 15f)
            }
            Hills -> {
                val sun = Offset(w * 0.7f, h * 0.24f)
                shape(MaterialShapes.Sunny, sun, s * 0.42f, lerp(two, scheme.tertiary, 0.2f), 10f)
                val colors = listOf(three, lerp(three, one, 0.5f), one, lerp(one, two, 0.5f), two)
                colors.forEachIndexed { i, color ->
                    val top = h * (0.42f + i * 0.125f)
                    val path = Path().apply {
                        moveTo(0f, h)
                        for (x in 0..60) lineTo(w * x / 60f, top + sin(x / 60f * PI * (1.3 + i * 0.25) + i * 1.9).toFloat() * h * 0.045f + sin(x / 60f * PI * 3.1 + i).toFloat() * h * 0.012f)
                        lineTo(w, h)
                        close()
                    }
                    drawPath(path, lerp(color, back, 0.18f * (colors.lastIndex - i) / colors.size))
                }
            }
            Rings -> {
                val center = Offset(w * 0.78f, h * 0.26f)
                val colors = listOf(three, one, two)
                val n = (max(w, h) * 2.1f / (s * 0.3f)).toInt()
                for (i in n downTo 1) shape(MaterialShapes.Cookie9Sided, center, s * 0.3f * i, lerp(colors[i % 3], back, 0.35f * i / n), i * 7f)
            }
            Tiles -> {
                val across = if (w > h) 9 else 5
                val side = w / across
                val random = Random(7)
                val colors = listOf(one, two, three, lerp(one, three, 0.5f), back)
                for (y in 0..(h / side).toInt()) for (x in 0 until across) {
                    val at = Offset(x * side, y * side)
                    val under = colors[random.nextInt(colors.size)]
                    val over = colors.filter { it != under }[random.nextInt(colors.size - 1)]
                    drawRect(under, at, Size(side + 1, side + 1))
                    val middle = at + Offset(side / 2, side / 2)
                    when (random.nextInt(6)) {
                        0, 1 -> withTransform({ rotate(90f * random.nextInt(4), middle) }) { drawArc(over, 0f, 90f, true, at - Offset(side, side), Size(side * 2, side * 2)) }
                        2 -> withTransform({ rotate(90f * random.nextInt(4), middle) }) { drawArc(over, 0f, 180f, true, at - Offset(0f, side / 2), Size(side, side)) }
                        3 -> shape(MaterialShapes.Cookie4Sided, middle, side * 0.9f, over, 0f)
                        4 -> shape(MaterialShapes.Cookie9Sided, middle, side * 0.84f, over, 0f)
                        else -> shape(MaterialShapes.Clover4Leaf, middle, side * 0.84f, over, 0f)
                    }
                }
            }
            Ribbons -> {
                val colors = listOf(three, one, two, lerp(one, two, 0.5f))
                val wide = s * 0.2f
                withTransform({ rotate(-32f, center) }) {
                    for (i in -6..6) {
                        val y = center.y + i * wide * 1.28f
                        val off = (i * 0.37f).mod(1f) * s
                        val start = center.x - max(w, h) * 0.8f
                        val color = colors[Math.floorMod(i, 4)]
                        drawLine(color, Offset(start, y), Offset(center.x - s * 0.55f + off, y), wide, StrokeCap.Round)
                        drawLine(lerp(color, back, 0.45f), Offset(center.x - s * 0.55f + off + wide * 1.3f, y), Offset(center.x + max(w, h) * 0.8f, y), wide, StrokeCap.Round)
                    }
                }
            }
            Pebbles -> {
                val random = Random(21)
                val colors = listOf(one, two, three, lerp(two, three, 0.5f))
                val shapes = listOf(MaterialShapes.Pill, MaterialShapes.Oval, MaterialShapes.Cookie4Sided, MaterialShapes.Cookie6Sided, MaterialShapes.Circle, MaterialShapes.Square, MaterialShapes.Pentagon)
                val placed = ArrayList<Pair<Offset, Float>>()
                repeat(900) {
                    val r = s * (0.05f + 0.16f * (1f - it / 900f) * random.nextFloat() + 0.02f)
                    val at = Offset(random.nextFloat() * w, random.nextFloat() * h)
                    if (placed.all { (o, other) -> (o - at).getDistance() > r + other + s * 0.018f }) {
                        placed += at to r
                        shape(shapes[random.nextInt(shapes.size)], at, r * 2, colors[random.nextInt(colors.size)], random.nextFloat() * 360f)
                    }
                }
            }
            Glow -> {
                val r = max(w, h) * 0.62f
                for ((at, color) in listOf(Offset(w * 0.1f, h * 0.06f) to one, Offset(w, h * 0.34f) to two, Offset(w * 0.05f, h * 0.68f) to three, Offset(w * 0.9f, h) to one)) {
                    drawRect(Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), at, r))
                }
            }
            Plain -> Unit
        }
    }
}

private val Paths = HashMap<RoundedPolygon, Path>()

/** [shape] around [at], [wide] across. */
private fun DrawScope.shape(shape: RoundedPolygon, at: Offset, wide: Float, color: Color, turn: Float) {
    val path = Paths.getOrPut(shape) { shape.normalized().toPath().asComposePath() }
    withTransform({
        translate(at.x - wide / 2, at.y - wide / 2)
        rotate(turn, Offset(wide / 2, wide / 2))
        scale(wide, wide, Offset.Zero)
    }) { drawPath(path, color) }
}
