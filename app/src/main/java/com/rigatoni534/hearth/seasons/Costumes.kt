package com.rigatoni534.hearth.seasons

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import androidx.graphics.shapes.toPath
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** What a costume needs to know to draw itself. */
internal class Look(
    /** Which of its colours, when there are more. */
    val pick: Int,
    val alpha: Float,
    /** The light theme. */
    val light: Boolean,
    val holiday: Holiday?,
    val seconds: Float,
)

/** A shape for a season or a holiday, one by one in size. */
internal class Costume(
    /** It sways, instead of turning upside down. */
    val upright: Boolean,
    /** Where things bump into it. */
    val outline: Path,
    /** Something in it moves. */
    val alive: Boolean = false,
    val paint: DrawScope.(Look) -> Unit,
)

private fun shape(draw: Path.() -> Unit) = Path().apply(draw)
private fun Path.circle(x: Float, y: Float, r: Float) = addOval(Rect(x - r, y - r, x + r, y + r))
private fun Path.oval(x: Float, y: Float, w: Float, h: Float) = addOval(Rect(x, y, x + w, y + h))
private fun corners(vararg xy: Float) = shape {
    moveTo(xy[0], xy[1])
    for (i in 2 until xy.size step 2) lineTo(xy[i], xy[i + 1])
    close()
}

/** Points on the left half, from the top down: the right half's the same. */
private fun mirrored(vararg xy: Float) = shape {
    moveTo(xy[0], xy[1])
    for (i in 2 until xy.size step 2) lineTo(xy[i], xy[i + 1])
    for (i in xy.size - 2 downTo 0 step 2) lineTo(1 - xy[i], xy[i + 1])
    close()
}

private fun star(points: Int, outer: Float, inner: Float, round: Float, turn: Float = -90f) =
    RoundedPolygon.star(points, outer, inner, CornerRounding(round), CornerRounding(round * 0.6f), centerX = 0f, centerY = 0f).toPath()
        .apply { transform(android.graphics.Matrix().apply { setRotate(turn); postTranslate(0.5f, 0.5f) }) }.asComposePath()

private fun DrawScope.line(path: Path, color: Color, width: Float) = drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
private fun DrawScope.line(x1: Float, y1: Float, x2: Float, y2: Float, color: Color, width: Float) = drawLine(color, Offset(x1, y1), Offset(x2, y2), width, StrokeCap.Round)
private fun DrawScope.dot(x: Float, y: Float, r: Float, color: Color) = drawCircle(color, r, Offset(x, y))
private fun <T> List<T>.pick(i: Int) = this[Math.floorMod(i, size)]

internal object Costumes {
    private val middle = Offset(0.5f, 0.5f)

    // Winter

    val Ornament = Costume(true, shape { circle(0.5f, 0.56f, 0.40f); addRect(Rect(0.42f, 0.08f, 0.58f, 0.2f)) }) { look ->
        val color = listOf(Color(0xFFD63B45), Color(0xFFE2A72E), Color(0xFF2F9461), Color(0xFF4877DF)).pick(look.pick)
        val gold = Color(0xFFF0C75E).copy(alpha = look.alpha)
        drawCircle(gold, 0.045f, Offset(0.5f, 0.075f), style = Stroke(0.022f))
        drawRoundRect(gold, Offset(0.42f, 0.11f), Size(0.16f, 0.09f), CornerRadius(0.025f))
        dot(0.5f, 0.56f, 0.40f, color.copy(alpha = look.alpha))
        val shine = Color.White.copy(alpha = 0.75f * look.alpha)
        line(OrnamentZigzag, shine, 0.03f)
        for (i in 0..4) dot(0.22f + i * 0.14f, 0.74f - if (i == 0 || i == 4) 0.03f else 0f, 0.022f, shine)
        drawArc(Color.White.copy(alpha = 0.5f * look.alpha), 190f, 62f, false, Offset(0.19f, 0.25f), Size(0.62f, 0.62f), style = Stroke(0.045f, cap = StrokeCap.Round))
    }
    private val OrnamentZigzag = shape {
        moveTo(0.135f, 0.58f)
        for (i in 1..8) lineTo(0.135f + i * 0.09125f, if (i % 2 == 1) 0.49f else 0.58f)
    }

    val Tree = Costume(true, mirrored(0.5f, 0.03f, 0.06f, 0.87f), alive = true) { look ->
        val a = look.alpha
        drawRoundRect(Color(0xFF8A5A3B).copy(alpha = a), Offset(0.43f, 0.84f), Size(0.14f, 0.13f), CornerRadius(0.02f))
        drawPath(TreeLow, Color(0xFF23764A).copy(alpha = a))
        drawPath(TreeMiddle, Color(0xFF2C8A58).copy(alpha = a))
        drawPath(TreeTop, Color(0xFF389C67).copy(alpha = a))
        val lights = listOf(Color(0xFFFFD25E), Color(0xFFFF6B6B), Color(0xFF7FB2FF), Color(0xFFFF9CD2))
        val at = floatArrayOf(0.5f, 0.26f, 0.42f, 0.42f, 0.6f, 0.46f, 0.32f, 0.58f, 0.52f, 0.6f, 0.7f, 0.63f, 0.24f, 0.77f, 0.42f, 0.75f, 0.62f, 0.78f, 0.79f, 0.79f)
        for (i in 0 until at.size / 2) {
            val on = 0.55f + 0.45f * sin(look.seconds * 2.2f + i * 1.9f + look.pick)
            dot(at[i * 2], at[i * 2 + 1], 0.028f, lights.pick(i).copy(alpha = a * on.coerceIn(0.25f, 1f)))
        }
        drawPath(TreeStar, Color(0xFFFFD25E).copy(alpha = a))
    }
    private val TreeTop = mirrored(0.5f, 0.08f, 0.27f, 0.38f)
    private val TreeMiddle = mirrored(0.5f, 0.2f, 0.17f, 0.62f)
    private val TreeLow = mirrored(0.5f, 0.38f, 0.06f, 0.87f)
    private val TreeStar = shape { addPath(star(5, 0.10f, 0.045f, 0.01f), Offset(0f, -0.42f)) }

    val Gift = Costume(true, shape { addRoundRect(RoundRect(0.12f, 0.2f, 0.88f, 0.94f, CornerRadius(0.06f))) }) { look ->
        val (box, ribbon) = listOf(Color(0xFFD63B45) to Color(0xFFFFE3A1), Color(0xFF2F9461) to Color(0xFFFFF4E0), Color(0xFF4877DF) to Color(0xFFFFD25E)).pick(look.pick)
        val a = look.alpha
        drawRoundRect(box.copy(alpha = a), Offset(0.15f, 0.42f), Size(0.70f, 0.52f), CornerRadius(0.05f))
        drawRoundRect(lerp(box, Color.White, 0.16f).copy(alpha = a), Offset(0.10f, 0.28f), Size(0.80f, 0.16f), CornerRadius(0.04f))
        drawRect(ribbon.copy(alpha = a), Offset(0.44f, 0.28f), Size(0.12f, 0.66f))
        for (side in intArrayOf(-1, 1)) rotate(side * 28f, Offset(0.5f, 0.27f)) {
            drawOval(ribbon.copy(alpha = a), Offset(0.5f + (if (side < 0) -0.27f else 0.01f), 0.17f), Size(0.26f, 0.15f), style = Stroke(0.055f))
        }
        dot(0.5f, 0.26f, 0.05f, ribbon.copy(alpha = a))
    }

    val Snowflake = Costume(false, star(6, 0.48f, 0.19f, 0.03f)) { look ->
        val color = (if (look.light) Color(0xFF7FA6D8) else Color(0xFFE6F2FF)).copy(alpha = look.alpha)
        for (i in 0 until 6) rotate(i * 60f, middle) {
            line(0.5f, 0.5f, 0.5f, 0.05f, color, 0.05f)
            line(0.5f, 0.2f, 0.385f, 0.10f, color, 0.04f)
            line(0.5f, 0.2f, 0.615f, 0.10f, color, 0.04f)
            line(0.5f, 0.34f, 0.42f, 0.27f, color, 0.035f)
            line(0.5f, 0.34f, 0.58f, 0.27f, color, 0.035f)
        }
        dot(0.5f, 0.5f, 0.07f, color)
    }

    // Spring

    private val BlossomPetals = shape { for (i in 0 until 5) { val a = (i * 72 - 90) * PI.toFloat() / 180; circle(0.5f + cos(a) * 0.27f, 0.5f + sin(a) * 0.27f, 0.205f) } }
    val Blossom = Costume(false, BlossomPetals) { look ->
        drawPath(BlossomPetals, listOf(Color(0xFFFFB3D1), Color(0xFFD9B8FF), Color(0xFFFFD9A8)).pick(look.pick).copy(alpha = look.alpha))
        for (i in 0 until 5) rotate(i * 72f, middle) { line(0.5f, 0.36f, 0.5f, 0.24f, Color(0xFFD8669A).copy(alpha = 0.5f * look.alpha), 0.02f) }
        dot(0.5f, 0.5f, 0.12f, Color(0xFFFFC93C).copy(alpha = look.alpha))
    }

    private val LeafBody = shape {
        moveTo(0.5f, 0.03f)
        cubicTo(0.92f, 0.25f, 0.88f, 0.70f, 0.5f, 0.86f)
        cubicTo(0.12f, 0.70f, 0.08f, 0.25f, 0.5f, 0.03f)
        close()
    }
    val Leaf = Costume(false, LeafBody) { look ->
        val vein = Color(0xFF2F6B34).copy(alpha = 0.6f * look.alpha)
        line(0.5f, 0.84f, 0.5f, 0.98f, Color(0xFF4E8F45).copy(alpha = look.alpha), 0.04f)
        drawPath(LeafBody, listOf(Color(0xFF7BC26A), Color(0xFF5FAE5B), Color(0xFFA5D46A)).pick(look.pick).copy(alpha = look.alpha))
        line(0.5f, 0.16f, 0.5f, 0.84f, vein, 0.022f)
        for (y in floatArrayOf(0.36f, 0.5f, 0.64f)) { line(0.5f, y + 0.07f, 0.32f, y - 0.04f, vein, 0.016f); line(0.5f, y + 0.07f, 0.68f, y - 0.04f, vein, 0.016f) }
    }

    private val Wings = shape { oval(0.05f, 0.12f, 0.42f, 0.40f); oval(0.53f, 0.12f, 0.42f, 0.40f); oval(0.13f, 0.46f, 0.34f, 0.36f); oval(0.53f, 0.46f, 0.34f, 0.36f) }
    val Butterfly = Costume(true, Wings) { look ->
        val color = listOf(Color(0xFFFFA94D), Color(0xFF8FB8FF), Color(0xFFD59BFF)).pick(look.pick)
        drawPath(Wings, color.copy(alpha = look.alpha))
        val dots = lerp(color, Color.White, 0.6f).copy(alpha = look.alpha)
        dot(0.22f, 0.3f, 0.07f, dots); dot(0.78f, 0.3f, 0.07f, dots); dot(0.28f, 0.64f, 0.05f, dots); dot(0.72f, 0.64f, 0.05f, dots)
        val body = Color(0xFF4A3B47).copy(alpha = look.alpha)
        line(0.5f, 0.26f, 0.5f, 0.74f, body, 0.075f)
        line(0.49f, 0.24f, 0.40f, 0.09f, body, 0.02f)
        line(0.51f, 0.24f, 0.60f, 0.09f, body, 0.02f)
    }

    // Summer

    private val Rays = star(12, 0.49f, 0.34f, 0.03f)
    val Sun = Costume(false, Rays) { look ->
        drawPath(Rays, Color(0xFFFFB02E).copy(alpha = look.alpha))
        dot(0.5f, 0.5f, 0.29f, Color(0xFFFFD25E).copy(alpha = look.alpha))
    }

    private fun half(r: Float) = shape { arcTo(Rect(0.5f - r, 0.24f - r, 0.5f + r, 0.24f + r), 0f, 180f, true); close() }
    private val Rind = half(0.48f)
    private val Pith = half(0.425f)
    private val Melon = half(0.39f)
    val Watermelon = Costume(true, Rind) { look ->
        drawPath(Rind, Color(0xFF3F9B57).copy(alpha = look.alpha))
        drawPath(Pith, Color(0xFFE9F6D8).copy(alpha = look.alpha))
        drawPath(Melon, Color(0xFFF2596B).copy(alpha = look.alpha))
        for ((x, y) in listOf(0.3f to 0.32f, 0.5f to 0.32f, 0.7f to 0.32f, 0.4f to 0.45f, 0.6f to 0.45f, 0.5f to 0.55f)) drawOval(Color(0xFF3A2A2E).copy(alpha = look.alpha), Offset(x - 0.014f, y - 0.024f), Size(0.028f, 0.048f))
    }

    val BeachBall = Costume(false, shape { circle(0.5f, 0.5f, 0.46f) }) { look ->
        val colors = listOf(Color(0xFFF25F5C), Color(0xFFFDFDFD), Color(0xFF4DA3F5), Color(0xFFFDFDFD), Color(0xFFFFD25E), Color(0xFFFDFDFD))
        for (i in 0 until 6) drawArc(colors[i].copy(alpha = look.alpha), i * 60f, 60f, true, Offset(0.04f, 0.04f), Size(0.92f, 0.92f))
        dot(0.5f, 0.5f, 0.09f, Color(0xFFFDFDFD).copy(alpha = look.alpha))
    }

    // Autumn

    private val Maple = mirrored(
        0.5f, 0.03f, 0.42f, 0.19f, 0.31f, 0.13f, 0.34f, 0.38f, 0.20f, 0.24f, 0.17f, 0.33f, 0.03f, 0.31f, 0.09f, 0.45f, 0.03f, 0.50f,
        0.25f, 0.65f, 0.22f, 0.74f, 0.475f, 0.70f, 0.475f, 0.96f,
    )
    val MapleLeaf = Costume(false, Maple) { look ->
        val color = listOf(Color(0xFFE0592A), Color(0xFFF0A23A), Color(0xFFC23B2E)).pick(look.pick)
        drawPath(Maple, color.copy(alpha = look.alpha))
        line(Maple, color.copy(alpha = look.alpha), 0.025f)
        val vein = lerp(color, Color(0xFF5B1E12), 0.5f).copy(alpha = 0.7f * look.alpha)
        line(0.5f, 0.68f, 0.5f, 0.2f, vein, 0.018f)
        line(0.5f, 0.68f, 0.18f, 0.40f, vein, 0.016f); line(0.5f, 0.68f, 0.82f, 0.40f, vein, 0.016f)
    }

    private val Nut = shape { moveTo(0.22f, 0.42f); cubicTo(0.20f, 0.72f, 0.38f, 0.84f, 0.5f, 0.96f); cubicTo(0.62f, 0.84f, 0.80f, 0.72f, 0.78f, 0.42f); close() }
    private val Cap = shape { moveTo(0.13f, 0.44f); cubicTo(0.11f, 0.12f, 0.89f, 0.12f, 0.87f, 0.44f); cubicTo(0.70f, 0.50f, 0.30f, 0.50f, 0.13f, 0.44f); close() }
    val Acorn = Costume(true, shape { addPath(Nut); addPath(Cap) }) { look ->
        line(0.5f, 0.22f, 0.54f, 0.07f, Color(0xFF6B4630).copy(alpha = look.alpha), 0.06f)
        drawPath(Nut, Color(0xFFC98A4B).copy(alpha = look.alpha))
        line(0.36f, 0.54f, 0.41f, 0.72f, Color.White.copy(alpha = 0.35f * look.alpha), 0.04f)
        drawPath(Cap, Color(0xFF8A5A3B).copy(alpha = look.alpha))
        for (i in 0..3) line(0.26f + i * 0.15f, 0.40f, 0.33f + i * 0.12f, 0.28f, Color(0xFF6B4630).copy(alpha = 0.7f * look.alpha), 0.018f)
    }

    private val PumpkinSides = shape { oval(0.03f, 0.26f, 0.44f, 0.66f); oval(0.53f, 0.26f, 0.44f, 0.66f) }
    private val PumpkinInner = shape { oval(0.17f, 0.23f, 0.40f, 0.71f); oval(0.43f, 0.23f, 0.40f, 0.71f) }
    private fun DrawScope.pumpkin(look: Look) {
        line(0.5f, 0.26f, 0.55f, 0.09f, Color(0xFF5E8C3A).copy(alpha = look.alpha), 0.09f)
        drawPath(PumpkinSides, Color(0xFFDF7420).copy(alpha = look.alpha))
        drawPath(PumpkinInner, Color(0xFFF0862B).copy(alpha = look.alpha))
        drawOval(Color(0xFFF89A3F).copy(alpha = look.alpha), Offset(0.33f, 0.22f), Size(0.34f, 0.73f))
    }
    val Pumpkin = Costume(true, shape { addPath(PumpkinSides); addPath(PumpkinInner) }) { pumpkin(it) }

    // Halloween

    private val Face = shape {
        addPath(corners(0.22f, 0.54f, 0.32f, 0.38f, 0.42f, 0.54f))
        addPath(corners(0.58f, 0.54f, 0.68f, 0.38f, 0.78f, 0.54f))
        addPath(corners(0.46f, 0.62f, 0.5f, 0.55f, 0.54f, 0.62f))
        addPath(corners(0.17f, 0.64f, 0.30f, 0.69f, 0.36f, 0.69f, 0.36f, 0.75f, 0.44f, 0.75f, 0.44f, 0.70f, 0.56f, 0.70f, 0.56f, 0.75f, 0.64f, 0.75f, 0.64f, 0.69f, 0.70f, 0.69f, 0.83f, 0.64f, 0.72f, 0.80f, 0.60f, 0.86f, 0.55f, 0.86f, 0.55f, 0.81f, 0.45f, 0.81f, 0.45f, 0.86f, 0.40f, 0.86f, 0.28f, 0.80f))
    }
    val JackOLantern = Costume(true, Pumpkin.outline, alive = true) { look ->
        pumpkin(look)
        // A candle in there.
        val flame = 0.82f + 0.10f * sin(look.seconds * 7.3f + look.pick) + 0.08f * sin(look.seconds * 12.7f + look.pick * 2)
        line(Face, Color(0xFFFFB52E).copy(alpha = 0.35f * look.alpha * flame), 0.05f)
        drawPath(Face, lerp(Color(0xFFFF9E1F), Color(0xFFFFF0A0), flame).copy(alpha = look.alpha))
    }

    private val Sheet = shape {
        moveTo(0.12f, 0.92f)
        lineTo(0.12f, 0.44f)
        cubicTo(0.12f, -0.08f, 0.88f, -0.08f, 0.88f, 0.44f)
        lineTo(0.88f, 0.92f)
        quadraticTo(0.785f, 0.74f, 0.69f, 0.88f)
        quadraticTo(0.595f, 1.0f, 0.5f, 0.88f)
        quadraticTo(0.405f, 0.76f, 0.31f, 0.88f)
        quadraticTo(0.215f, 1.0f, 0.12f, 0.92f)
        close()
    }
    val Ghost = Costume(true, Sheet) { look ->
        drawPath(Sheet, (if (look.light) Color(0xFFB9BCD6) else Color(0xFFF4F2FF)).copy(alpha = look.alpha))
        val ink = Color(0xFF35304A).copy(alpha = look.alpha)
        drawOval(ink, Offset(0.31f, 0.32f), Size(0.11f, 0.16f))
        drawOval(ink, Offset(0.58f, 0.32f), Size(0.11f, 0.16f))
        drawOval(ink, Offset(0.44f, 0.54f), Size(0.12f, 0.14f))
        val blush = Color(0xFFFF9CB5).copy(alpha = 0.7f * look.alpha)
        dot(0.26f, 0.54f, 0.045f, blush); dot(0.74f, 0.54f, 0.045f, blush)
    }

    val CandyCorn = Costume(false, mirrored(0.5f, 0.05f, 0.38f, 0.12f, 0.08f, 0.82f, 0.14f, 0.93f)) { look ->
        drawPath(CornLow, Color(0xFFFFC93C).copy(alpha = look.alpha))
        drawPath(CornMiddle, Color(0xFFF58A2C).copy(alpha = look.alpha))
        drawPath(CornTop, (if (look.light) Color(0xFFEDE6DC) else Color(0xFFFFFBF2)).copy(alpha = look.alpha))
    }
    private val CornTop = mirrored(0.5f, 0.05f, 0.42f, 0.07f, 0.37f, 0.13f, 0.268f, 0.38f)
    private val CornMiddle = mirrored(0.268f, 0.38f, 0.165f, 0.63f)
    private val CornLow = mirrored(0.165f, 0.63f, 0.09f, 0.81f, 0.09f, 0.89f, 0.15f, 0.93f)

    // The rest of the year

    val Egg = Costume(true, shape { oval(0.14f, 0.05f, 0.72f, 0.90f) }) { look ->
        val (shell, paint) = listOf(Color(0xFFFFC2DB) to Color(0xFFFF7FAF), Color(0xFFBFE3FF) to Color(0xFF5BA8EE), Color(0xFFFFEBA6) to Color(0xFFF2B632), Color(0xFFCBF0C8) to Color(0xFF63B96A), Color(0xFFE0CCFF) to Color(0xFFA27BE8)).pick(look.pick)
        drawOval(shell.copy(alpha = look.alpha), Offset(0.14f, 0.05f), Size(0.72f, 0.90f))
        line(EggZigzag, paint.copy(alpha = look.alpha), 0.04f)
        for (i in 0..3) { dot(0.29f + i * 0.14f, 0.32f, 0.035f, paint.copy(alpha = look.alpha)); dot(0.29f + i * 0.14f, 0.72f, 0.035f, paint.copy(alpha = look.alpha)) }
        line(0.27f, 0.22f, 0.34f, 0.15f, Color.White.copy(alpha = 0.7f * look.alpha), 0.04f)
    }
    private val EggZigzag = shape { moveTo(0.17f, 0.56f); for (i in 1..6) lineTo(0.17f + i * 0.11f, if (i % 2 == 1) 0.46f else 0.56f) }

    val Bunny = Costume(true, shape { circle(0.5f, 0.67f, 0.30f); oval(0.24f, 0.02f, 0.18f, 0.46f); oval(0.58f, 0.02f, 0.18f, 0.46f) }, alive = true) { look ->
        val fur = listOf(if (look.light) Color(0xFFD8CFC8) else Color(0xFFFBF6F0), Color(0xFFD9B99B), Color(0xFFBFC4CF)).pick(look.pick).copy(alpha = look.alpha)
        val pink = Color(0xFFFF9CB5).copy(alpha = look.alpha)
        val ink = Color(0xFF453B42).copy(alpha = look.alpha)
        // One ear flops once in a while.
        val flop = maxOf(0f, sin(look.seconds * 0.9f + look.pick * 2) - 0.7f) * 90
        for (side in intArrayOf(-1, 1)) rotate(side * 13f + if (side > 0) flop else 0f, Offset(0.5f + side * 0.13f, 0.5f)) {
            drawOval(fur, Offset(0.41f + side * 0.15f, 0.0f), Size(0.18f, 0.5f))
            drawOval(pink, Offset(0.455f + side * 0.15f, 0.07f), Size(0.09f, 0.34f))
        }
        dot(0.5f, 0.67f, 0.30f, fur)
        dot(0.39f, 0.62f, 0.035f, ink); dot(0.61f, 0.62f, 0.035f, ink)
        dot(0.31f, 0.73f, 0.045f, pink); dot(0.69f, 0.73f, 0.045f, pink)
        drawOval(pink, Offset(0.462f, 0.69f), Size(0.076f, 0.055f))
        drawRoundRect(Color.White.copy(alpha = look.alpha), Offset(0.468f, 0.79f), Size(0.064f, 0.07f), CornerRadius(0.012f))
        drawArc(ink, 20f, 140f, false, Offset(0.42f, 0.72f), Size(0.08f, 0.07f), style = Stroke(0.016f, cap = StrokeCap.Round))
        drawArc(ink, 20f, 140f, false, Offset(0.50f, 0.72f), Size(0.08f, 0.07f), style = Stroke(0.016f, cap = StrokeCap.Round))
    }

    val HeartPath = shape {
        moveTo(0.5f, 0.92f)
        cubicTo(0.10f, 0.62f, 0.02f, 0.42f, 0.06f, 0.29f)
        cubicTo(0.12f, 0.06f, 0.40f, 0.04f, 0.5f, 0.27f)
        cubicTo(0.60f, 0.04f, 0.88f, 0.06f, 0.94f, 0.29f)
        cubicTo(0.98f, 0.42f, 0.90f, 0.62f, 0.5f, 0.92f)
        close()
    }
    val Heart = Costume(true, HeartPath) { look ->
        drawPath(HeartPath, listOf(Color(0xFFF0476B), Color(0xFFFF8FB0), Color(0xFFC9305B)).pick(look.pick).copy(alpha = look.alpha))
        line(0.19f, 0.35f, 0.27f, 0.23f, Color.White.copy(alpha = 0.55f * look.alpha), 0.055f)
    }

    val ShamrockPath = shape {
        for (turn in intArrayOf(0, 120, 240)) {
            val a = (turn - 90) * PI.toFloat() / 180
            val x = 0.5f + cos(a) * 0.25f
            val y = 0.46f + sin(a) * 0.25f
            circle(x - sin(a) * 0.105f, y + cos(a) * 0.105f, 0.135f)
            circle(x + sin(a) * 0.105f, y - cos(a) * 0.105f, 0.135f)
            circle(0.5f + cos(a) * 0.12f, 0.46f + sin(a) * 0.12f, 0.115f)
        }
    }
    val Shamrock = Costume(true, ShamrockPath) { look ->
        val green = listOf(Color(0xFF3FA35B), Color(0xFF2C8A4B), Color(0xFF6BBF6A)).pick(look.pick).copy(alpha = look.alpha)
        line(ShamrockStem, green, 0.055f)
        drawPath(ShamrockPath, green)
    }
    private val ShamrockStem = shape { moveTo(0.5f, 0.5f); quadraticTo(0.5f, 0.8f, 0.62f, 0.95f) }

    private val StarPath = star(5, 0.5f, 0.24f, 0.05f)
    val Star = Costume(false, StarPath) { look ->
        val color = if (look.holiday == Holiday.Independence) listOf(Color(0xFFE0394A), if (look.light) Color(0xFFC9D2E6) else Color(0xFFF7F8FF), Color(0xFF3E6BE0)).pick(look.pick)
        else listOf(Color(0xFFF6C445), Color(0xFFCBD3E6), Color(0xFFB08BF5)).pick(look.pick)
        drawPath(StarPath, color.copy(alpha = look.alpha))
    }

    val Clock = Costume(true, shape { circle(0.5f, 0.5f, 0.47f) }, alive = true) { look ->
        val ink = Color(0xFF2B2A3A).copy(alpha = look.alpha)
        dot(0.5f, 0.5f, 0.47f, Color(0xFFF6C445).copy(alpha = look.alpha))
        dot(0.5f, 0.5f, 0.40f, Color(0xFFFFFBF0).copy(alpha = look.alpha))
        for (i in 0 until 12) rotate(i * 30f, middle) { line(0.5f, 0.14f, 0.5f, if (i % 3 == 0) 0.20f else 0.165f, ink, 0.02f) }
        // It's right.
        val now = LocalTime.now()
        rotate((now.hour % 12 + now.minute / 60f) * 30, middle) { line(0.5f, 0.5f, 0.5f, 0.29f, ink, 0.045f) }
        rotate((now.minute + now.second / 60f) * 6, middle) { line(0.5f, 0.5f, 0.5f, 0.20f, ink, 0.03f) }
        dot(0.5f, 0.5f, 0.035f, Color(0xFFE0394A).copy(alpha = look.alpha))
    }
}
