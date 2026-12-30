package com.rigatoni534.hearth.weather

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Everything the picture behind the weather depends on. */
data class Scene(
    val sky: Sky,
    val light: Light,
    val season: Season,
    val snow: Boolean,
    /** From 0 to 1. */
    val wind: Float,
    /** How far the sun is on its way from sunrise to sunset, or the moon on its way back. */
    val along: Float,
    val date: LocalDate,
) {
    /** Where it plays. */
    enum class Spot { Beach, Puddles, Walk, Lighthouse, Meadow, Orchard, Snow, Frost, Mist }

    val spot
        get() = when {
            sky.snowy || snow -> Spot.Snow
            sky == Sky.Thunder -> Spot.Lighthouse
            sky == Sky.Fog -> Spot.Mist
            sky.wet && season == Season.Summer -> Spot.Puddles
            sky.wet -> Spot.Walk
            else -> when (season) {
                Season.Spring -> Spot.Meadow
                Season.Summer -> Spot.Beach
                Season.Autumn -> Spot.Orchard
                Season.Winter -> Spot.Frost
            }
        }

    val night get() = light == Light.Night

    /** 0 and 1 are a new moon, a half is a full one. */
    val moon: Float
        get() {
            val days = ChronoUnit.DAYS.between(LocalDate.of(2000, 1, 6), date) % 29.530588853
            return (days / 29.530588853).toFloat().let { if (it < 0) it + 1 else it }
        }

    /** The colours of the sky, from the top down. All dark enough at the top for white text. */
    val colors: List<Color>
        get() = when (light) {
            Light.Night -> when {
                sky == Sky.Clear || sky == Sky.FewClouds -> listOf(Color(0xFF0B1238), Color(0xFF26367A), Color(0xFF5561A8))
                sky.snowy -> listOf(Color(0xFF1B2547), Color(0xFF45557F), Color(0xFF7485AD))
                else -> listOf(Color(0xFF10162B), Color(0xFF2B3654), Color(0xFF4C5A7C))
            }
            Light.Golden -> when {
                sky == Sky.Clear || sky == Sky.FewClouds -> listOf(Color(0xFF45529E), Color(0xFFC96F8E), Color(0xFFFFB56B))
                else -> listOf(Color(0xFF454A70), Color(0xFF8A7490), Color(0xFFD9A08C))
            }
            Light.Day -> when (sky) {
                Sky.Clear -> if (season == Season.Winter) listOf(Color(0xFF3F7FC4), Color(0xFF80B4E4), Color(0xFFD3E8F7)) else listOf(Color(0xFF1F78D8), Color(0xFF58AEF2), Color(0xFFBFE6FF))
                Sky.FewClouds -> listOf(Color(0xFF3579C4), Color(0xFF6FAEE3), Color(0xFFC4E1F4))
                Sky.Cloudy -> listOf(Color(0xFF5B7089), Color(0xFF8DA0B5), Color(0xFFC3CFDA))
                Sky.Fog -> listOf(Color(0xFF74838F), Color(0xFFA0ACB5), Color(0xFFCDD4D8))
                Sky.Snow, Sky.Blizzard -> listOf(Color(0xFF6A7F9C), Color(0xFF9DB0C8), Color(0xFFD5E0EC))
                Sky.Thunder -> listOf(Color(0xFF262D42), Color(0xFF465069), Color(0xFF78839A))
                Sky.Downpour -> listOf(Color(0xFF3A4A60), Color(0xFF5F7289), Color(0xFF8FA0B2))
                else -> listOf(Color(0xFF4A5F78), Color(0xFF768BA2), Color(0xFFAFBECB))
            }
        }

    /** [color] in this light. */
    fun tone(color: Color) = when {
        light == Light.Night -> lerp(color, Color(0xFF141C44), 0.62f)
        light == Light.Golden -> lerp(color, Color(0xFFC4644E), 0.22f)
        sky == Sky.Thunder -> lerp(color, Color(0xFF353F58), 0.5f)
        sky.wet -> lerp(color, Color(0xFF6E8298), 0.26f)
        sky == Sky.Cloudy || sky == Sky.Fog -> lerp(color, Color(0xFF7E90A2), 0.16f)
        else -> color
    }
}

/** The scene for the weather at [time]. */
fun Weather.scene(time: Long): Scene {
    val now = at(time)
    val today = day(time)
    val along = if (today == null) 0.5f else {
        val length = (today.sunset - today.sunrise).coerceAtLeast(1)
        if (time in today.sunrise..today.sunset) (time - today.sunrise) / length.toFloat()
        else (if (time > today.sunset) time - today.sunset else time - today.sunset + 86_400) / (86_400f - length)
    }
    return Scene(now.sky, light(time), season(time), snowOnGround(time), (max(now.wind, now.gusts * 0.6) / 50).toFloat().coerceIn(0f, 1f), along.coerceIn(0f, 1f), clock(time).toLocalDate())
}

/** The scene to show. With an [effect] it's that weather, but still in the real light, and the real season without a [season] or the phone's own time while there's no weather. */
fun sceneFor(weather: Weather?, time: Long, effect: Sky?, season: Season? = null): Scene {
    val real = weather?.scene(time) ?: java.time.Instant.ofEpochSecond(time).atZone(java.time.ZoneId.systemDefault()).let {
        val day = it.hour in 7..18
        Scene(Sky.Clear, if (day) Light.Day else Light.Night, Season.at(it.toLocalDate(), 45.0), false, 0.2f, 0.5f, it.toLocalDate())
    }
    return real.copy(sky = effect ?: real.sky, season = season ?: real.season)
}

/**
 * Draws a [Scene]. Its things stand on a stage of 100 by 100 in the bottom right corner, and the
 * land and the sky go on to the edges, however wide or high it is. [lift] keeps room (in pixels)
 * free at the bottom, for what's shown there, and [head] at the top.
 *
 * What stands still and what moves are drawn apart, from the back to the front: [sky], [air],
 * [land], [life].
 */
class ScenePainter(private val d: DrawScope, private val sc: Scene, lift: Float = 0f, head: Float = 0f) {
    // Nothing on the stage is much higher than 60, so that's what has to fit under the head.
    private val s = (minOf(d.size.width, d.size.height - lift, if (head > 0) (d.size.height - lift - head) / 0.6f else Float.MAX_VALUE) / 100f).coerceAtLeast(0.1f)
    private val dx = d.size.width - 100 * s
    private val dy = d.size.height - lift - 100 * s
    private val left = -dx / s
    private val top = -dy / s
    private val bottom = 100 + lift / s
    private val wide = 100 - left

    private fun stage(draw: DrawScope.() -> Unit) = d.translate(dx, dy) { scale(s, Offset.Zero, draw) }
    private fun tone(argb: Long) = sc.tone(Color(argb))
    /** A shadow: the light doesn't change it. */
    private fun shade(argb: Long) = Color(argb)

    /** Where the sun or the moon is. On the right, so the text stays easy to read. */
    private val orb get() = Offset(left + wide * (0.5f + 0.38f * sc.along), 48 - 34 * sin(sc.along * PI.toFloat()) + if (sc.light == Light.Golden) 6 else 0)
    private val open get() = sc.sky == Sky.Clear || sc.sky == Sky.FewClouds

    fun sky() {
        d.drawRect(Brush.verticalGradient(sc.colors, 0f, dy + 78 * s))
        stage {
            if (open) if (sc.night) moon(orb, 8.5f) else {
                val warm = if (sc.light == Light.Golden) Color(0xFFFFE0A3) else Color(0xFFFFF3C2)
                drawCircle(Brush.radialGradient(listOf(warm.copy(alpha = 0.75f), warm.copy(alpha = 0.18f), warm.copy(alpha = 0f)), orb, 38f), 38f, orb)
                drawCircle(warm, 8.5f, orb)
            }
            // The sea's behind the boat, so it can't be with the rest of the land.
            if (sc.spot == Scene.Spot.Beach) sea(63f)
        }
    }

    private fun DrawScope.moon(at: Offset, r: Float) {
        drawCircle(Brush.radialGradient(listOf(Color(0x55DCE4FF), Color(0x00DCE4FF)), at, r * 3.4f), r * 3.4f, at)
        drawCircle(Color(0x33DCE4FF), r, at)
        // The lit part: half of the edge, and an ellipse for where the shadow starts.
        val phase = sc.moon
        val waxing = phase < 0.5f
        val bulge = cos(phase * 2 * PI.toFloat())
        val half = Path().apply { arcTo(Rect(at, r), -90f, if (waxing) 180f else -180f, true); close() }
        val oval = Path().apply { addOval(Rect(at.x - r * abs(bulge), at.y - r, at.x + r * abs(bulge), at.y + r)) }
        val lit = Path.combine(if (bulge > 0) PathOperation.Difference else PathOperation.Union, half, oval)
        drawPath(lit, Color(0xFFFFF6DA))
        for ((x, y, c) in listOf(Triple(-0.3f, -0.25f, 0.2f), Triple(0.32f, 0.15f, 0.26f), Triple(-0.15f, 0.42f, 0.15f))) {
            val crater = Path().apply { addOval(Rect(Offset(at.x + x * r, at.y + y * r), c * r)) }
            drawPath(Path.combine(PathOperation.Intersect, lit, crater), Color(0x22A08C50))
        }
    }

    /** Stars, clouds, and what's out at sea. */
    fun air(t: Float) {
        if (sc.night && open) d.stars(t, s * 0.45f, dy + 60 * s, 46)
        val many = when (sc.sky) {
            Sky.Clear -> if (sc.night) 0 else 1
            Sky.FewClouds -> 3
            Sky.Fog -> 2
            else -> 6
        }
        val (color, seen) = when {
            sc.night -> Color(0xFF8593BE) to 0.4f
            sc.light == Light.Golden -> Color(0xFFFFD3BE) to 0.7f
            sc.sky == Sky.Thunder -> Color(0xFF58637C) to 0.85f
            sc.sky.wet && !sc.sky.snowy -> Color(0xFFA9B8C8) to 0.6f
            else -> Color.White to if (sc.sky == Sky.Cloudy) 0.6f else 0.85f
        }
        stage {
            for (i in 0 until many) {
                val size = 0.32f + 0.3f * chance(i, 71)
                val room = wide + 110 * size
                val x = left - 55 * size + (chance(i, 72) * 0.4f * room + i * room / many + t * (0.5f + sc.wind * 2.2f) * (0.6f + size)) % room
                val y = top * 0.5f + 8 + 26 * chance(i, 73)
                translate(x, y) { scale(size, Offset.Zero) { drawPath(CloudShape, Brush.verticalGradient(listOf(color.copy(alpha = seen), color.copy(alpha = seen * 0.35f)), -34f, 25f)) } }
            }
            if (sc.spot == Scene.Spot.Beach) {
                boat(left + (t * 0.55f + wide * 0.3f) % (wide + 24) - 12, 65.5f + sin(t * 0.9f) * 0.5f, t)
                foam(t)
            }
        }
    }

    fun land() = stage {
        when (sc.spot) {
            Scene.Spot.Beach -> {
                fill(tone(0xFFE9CC92)) { x -> 79 + sin(x * 0.045f + 1) * 2.2f }
                fill(tone(0xFFF7DFAB)) { x -> 82.5f + sin(x * 0.045f + 1.2f) * 2.4f }
                for (i in 0 until (wide / 9).toInt()) dot(left + wide * chance(i, 81), 87 + 11 * chance(i, 82), 0.5f, tone(0xFFD9B878))
                if (sc.night) sunbrella(82f, 91f, folded = true) else {
                    towel()
                    sunbrella(70f, 92f)
                    ball(42f, 90f)
                }
                starfish(20f, 93f)
            }
            Scene.Spot.Puddles -> {
                fields(0xFF6FA86A, 0xFF5C9A55, 0xFF4C8A48)
                tree(94f, 76f, 0.8f, 0xFF3F7F45, 0xFF5D9F55)
                fence()
                puddle(60f, 92f, 24f)
                puddle(20f, 95f, 12f)
                grass(0xFF3F7A3E)
            }
            Scene.Spot.Walk -> {
                when (sc.season) {
                    Season.Autumn -> {
                        fields(0xFFB99B5C, 0xFFA98548, 0xFF8F7040)
                        tree(92f, 77f, 0.95f, 0xFFC9592E, 0xFFE58B3C)
                        tree(16f, 75f, 0.7f, 0xFFD88A2F, 0xFFF0B24B)
                    }
                    Season.Winter -> {
                        fields(0xFF8FA39A, 0xFF7C9188, 0xFF6B8078)
                        bareTree(92f, 78f, 0.95f)
                        pine(14f, 77f, 0.62f)
                    }
                    else -> {
                        fields(0xFF8CC07A, 0xFF73AE66, 0xFF5E9B56)
                        tree(92f, 77f, 0.95f, 0xFFE890B0, 0xFFFFBFD3)
                        tree(16f, 75f, 0.65f, 0xFF5B9C52, 0xFF7DB96A)
                    }
                }
                path()
                puddle(24f, 95f, 11f)
                lamp(76f, 86f)
            }
            Scene.Spot.Lighthouse -> {
                sea(60f)
                lighthouse()
            }
            Scene.Spot.Meadow -> {
                fields(0xFF9CD27F, 0xFF7FC268, 0xFF66AE55)
                tree(82f, 81f, 1.25f, 0xFFF08FB4, 0xFFFFC4D8)
                for (i in 0 until (wide / 6).toInt()) flower(left + wide * chance(i, 83), 84 + 13 * chance(i, 84), i)
                grass(0xFF4C9444)
                rabbit(46f, 90f)
            }
            Scene.Spot.Orchard -> {
                fields(0xFFDDB45E, 0xFFCB9847, 0xFFB07E3B)
                tree(12f, 74f, 0.62f, 0xFFD3692F, 0xFFEE9A44)
                cabin(48f, 77f, 0.72f)
                tree(86f, 82f, 1.2f, 0xFFC94F2B, 0xFFEE8A3C)
                for (i in 0 until 26) rotate(chance(i, 87) * 180, Offset(70 + 32 * chance(i, 85), 86 + 6 * chance(i, 86))) {
                    drawOval(tone(LeafColors[i % 3]), Offset(68.6f + 32 * chance(i, 85), 85.3f + 6 * chance(i, 86)), Size(3.2f, 1.7f))
                }
                pumpkin(30f, 92f, 1f)
                pumpkin(41f, 94.5f, 0.72f)
            }
            Scene.Spot.Snow -> {
                fields(0xFFD9E6F4, 0xFFE8F1FA, 0xFFF8FBFF)
                pine(6f, 77f, 0.62f, snowy = true)
                pine(92f, 80f, 1.02f, snowy = true)
                pine(77f, 77f, 0.72f, snowy = true)
                cabin(33f, 79f, 0.82f, snowy = true)
                drawOval(tone(0xFFD3E1F0), Offset(50f, 91.5f), Size(27f, 4.5f))
                snowman(63f, 93f)
            }
            Scene.Spot.Frost -> {
                fields(0xFFAEC6C6, 0xFF9AB5B2, 0xFF87A49F)
                pine(5f, 76f, 0.6f)
                pine(18f, 78f, 0.75f)
                cabin(47f, 79f, 0.85f)
                bareTree(86f, 85f, 1.2f)
                for (i in 0 until (wide / 3).toInt()) dot(left + wide * chance(i, 88), 82 + 16 * chance(i, 89), 0.35f, tone(0xFFF2FAFF))
            }
            Scene.Spot.Mist -> {
                val far = sc.colors.last()
                for (row in 0 until 3) {
                    val color = lerp(far, tone(0xFF3E5A5C), 0.22f + row * 0.3f)
                    val y = 64f + row * 9
                    for (i in 0 until (wide / 11).toInt()) {
                        val x = left + i * 11 + chance(i, 90 + row) * 9
                        shadePine(x, y + 3, 0.42f + row * 0.16f + 0.2f * chance(i, 93 + row), color)
                    }
                    fill(color) { x -> y + sin(x * 0.05f + row * 2) * 2 }
                }
                fill(tone(0xFF5F7F6A)) { x -> 88 + sin(x * 0.04f) * 1.5f }
                bench(38f, 92f)
                lamp(66f, 93f, 1.35f)
            }
        }
    }

    /** What moves in front. */
    fun life(t: Float) {
        stage {
            when (sc.spot) {
                Scene.Spot.Beach -> if (sc.night) campfire(48f, 91f, t) else gulls(t)
                Scene.Spot.Puddles -> puddleJumper(60f, 91.5f, t)
                Scene.Spot.Walk -> {
                    val step = t * 2.6f
                    dog(27f, 91f, step)
                    walker(48f, 91f, step)
                }
                Scene.Spot.Lighthouse -> {
                    beam(t)
                    for (row in 0 until 4) fill(tone(listOf(0xFF50708F, 0xFF436382, 0xFF365472, 0xFF2A4460)[row])) { x ->
                        80 + row * 5.5f + sin(x * 0.13f + t * (1.1f + row * 0.25f) + row * 2) * (1.1f + row * 0.4f) + sin(x * 0.05f - t * 0.6f) * 1.3f
                    }
                }
                Scene.Spot.Meadow -> if (sc.night) fireflies(t) else kite(t)
                Scene.Spot.Orchard -> smoke(48f, 77f, 0.72f, t)
                Scene.Spot.Snow -> {
                    smoke(33f, 79f, 0.82f, t)
                    fairyLights(33f, 79f, 0.82f, t)
                    scarf(63f, 93f, t)
                }
                Scene.Spot.Frost -> {
                    smoke(47f, 79f, 0.85f, t)
                    fairyLights(47f, 79f, 0.85f, t)
                }
                Scene.Spot.Mist -> {}
            }
        }
        if (sc.spot == Scene.Spot.Orchard) for (i in 0 until 5) d.leaf(Effects(sc.sky, sc.light, sc.season, sc.wind), t, s * 0.55f, i, LeafColors.map { sc.tone(Color(it)) })
        if (sc.spot == Scene.Spot.Meadow && !sc.night) for (i in 0 until 4) d.leaf(Effects(sc.sky, sc.light, sc.season, sc.wind), t * 0.8f, s * 0.4f, i, listOf(tone(0xFFFFC9DC)))
    }

    // Land and water.

    /** Everything under [y], from edge to edge. */
    private fun DrawScope.fill(color: Color, y: (Float) -> Float) {
        val p = Path()
        p.moveTo(left - 2, bottom + 2)
        var x = left - 2
        while (x < 104) {
            p.lineTo(x, y(x))
            x += 2.5f
        }
        p.lineTo(104f, bottom + 2)
        p.close()
        drawPath(p, color)
    }

    private fun DrawScope.fields(far: Long, middle: Long, near: Long) {
        fill(lerp(tone(far), sc.colors.last(), 0.45f)) { x -> 66 + sin(x * 0.035f + 2.2f) * 6 }
        fill(tone(far)) { x -> 74 + sin(x * 0.04f + 4.6f) * 3.5f }
        fill(tone(middle)) { x -> 79 + sin(x * 0.045f + 0.6f) * 2.5f }
        fill(tone(near)) { x -> 86.5f + sin(x * 0.04f + 3.2f) * 1.8f }
    }

    private fun DrawScope.sea(y: Float) {
        val (far, near) = if (sc.sky == Sky.Thunder) tone(0xFF5B7F9E) to tone(0xFF34546F) else tone(0xFF2F9BD6) to tone(0xFF6FD3E0)
        drawRect(Brush.verticalGradient(listOf(far, near), y, 84f), Offset(left - 2, y), Size(wide + 4, bottom - y + 2))
        if (!open) return
        // The sun or the moon on the water.
        val shine = if (sc.night) Color(0xFFE9EEFF) else Color(0xFFFFF1C0)
        for (i in 0 until 6) {
            val w = 9f - i + 5 * chance(i, 95)
            drawLine(shine.copy(alpha = 0.6f - i * 0.07f), Offset(orb.x - w / 2, y + 1.6f + i * 2.4f), Offset(orb.x + w / 2, y + 1.6f + i * 2.4f), 0.8f, StrokeCap.Round)
        }
    }

    private fun DrawScope.foam(t: Float) {
        val wash = sin(t * 0.7f) * 1.1f
        val p = Path()
        var x = left - 2
        p.moveTo(x, 78.4f)
        while (x < 104) {
            p.lineTo(x, 78.4f + wash + sin(x * 0.045f + 1) * 2.2f + sin(x * 0.35f + t * 0.5f) * 0.45f)
            x += 2.5f
        }
        drawPath(p, sc.tone(Color.White).copy(alpha = 0.85f), style = Stroke(1.3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }

    private fun DrawScope.path() {
        val p = Path().apply {
            moveTo(left - 2, 90f)
            cubicTo(left + wide * 0.3f, 86f, left + wide * 0.6f, 92f, 104f, 87.5f)
            lineTo(104f, 95.5f)
            cubicTo(left + wide * 0.6f, 99f, left + wide * 0.3f, 94f, left - 2, 98f)
            close()
        }
        drawPath(p, tone(0xFFC9BBA2))
    }

    private fun DrawScope.puddle(x: Float, y: Float, w: Float) {
        drawOval(sc.tone(Color(0xFF5F86A8)), Offset(x - w / 2, y - w * 0.11f), Size(w, w * 0.22f))
        drawOval(lerp(tone(0xFFA9CBE4), sc.colors.last(), 0.4f), Offset(x - w * 0.44f, y - w * 0.085f), Size(w * 0.88f, w * 0.16f))
    }

    private fun DrawScope.grass(color: Long) {
        for (i in 0 until (wide / 4.5f).toInt()) {
            val x = left + wide * chance(i, 96)
            val y = 88 + 11 * chance(i, 97)
            for (k in -1..1) line(x + k * 0.6f, y, x + k * 1.5f, y - 2.4f + abs(k) * 0.6f, 0.5f, tone(color))
        }
    }

    // Things that stand around.

    private fun DrawScope.tree(x: Float, y: Float, k: Float, dark: Long, light: Long) {
        line(x, y, x, y - 18 * k, 3.2f * k, tone(0xFF7A5540))
        line(x, y - 11 * k, x + 5 * k, y - 18 * k, 1.8f * k, tone(0xFF7A5540))
        for ((a, b, r) in listOf(Triple(-8f, -20f, 8f), Triple(8f, -21f, 8.5f), Triple(0f, -28f, 10.5f), Triple(0f, -19f, 8f))) dot(x + a * k, y + b * k, r * k, tone(dark))
        for ((a, b, r) in listOf(Triple(-8.5f, -22f, 5.6f), Triple(6f, -24f, 5.4f), Triple(-1.5f, -31f, 7f))) dot(x + a * k, y + b * k, r * k, tone(light))
    }

    private fun DrawScope.bareTree(x: Float, y: Float, k: Float) {
        val color = tone(0xFF6E5A50)
        line(x, y, x, y - 20 * k, 2.6f * k, color)
        for ((from, a, b, w) in listOf(floatArrayOf(-12f, -8f, -22f, 1.5f), floatArrayOf(-15f, 9f, -26f, 1.6f), floatArrayOf(-19f, -5f, -31f, 1.3f), floatArrayOf(-20f, 3f, -33f, 1.2f)).map { it.toList() }) {
            line(x, y + from * k, x + a * k, y + b * k, w * k, color)
            line(x + a * 0.55f * k, y + (from + (b - from) * 0.55f) * k, x + a * 1.25f * k, y + (from + (b - from) * 0.75f) * k, w * 0.6f * k, color)
            line(x + a * 0.7f * k, y + (from + (b - from) * 0.7f) * k, x + a * 0.6f * k, y + (b - 3) * k, w * 0.55f * k, color)
        }
    }

    private fun DrawScope.shadePine(x: Float, y: Float, k: Float, color: Color) {
        for (i in 0 until 3) triangle(x, y - (31 - i * 7.5f) * k, (5.5f + i * 2.4f) * k, 13f * k, color)
        line(x, y, x, y - 6 * k, 1.8f * k, color)
    }

    private fun DrawScope.pine(x: Float, y: Float, k: Float, snowy: Boolean = false) {
        line(x, y, x, y - 8 * k, 2.8f * k, tone(0xFF6B4A38))
        for (i in 2 downTo 0) {
            val tip = y - (36 - i * 9) * k
            val w = (7f + i * 3) * k
            triangle(x, tip, w, 15 * k, tone(if (i % 2 == 0) 0xFF2F6B55 else 0xFF37785F))
            if (snowy) {
                val cap = Path().apply {
                    moveTo(x, tip - 0.6f * k)
                    lineTo(x + w * 0.62f, tip + 8.6f * k)
                    quadraticTo(x + w * 0.36f, tip + 10.4f * k, x + w * 0.22f, tip + 7.6f * k)
                    quadraticTo(x, tip + 11f * k, x - w * 0.22f, tip + 7.6f * k)
                    quadraticTo(x - w * 0.36f, tip + 10.4f * k, x - w * 0.62f, tip + 8.6f * k)
                    close()
                }
                drawPath(cap, tone(0xFFF7FBFF))
                drawPath(cap, tone(0xFFF7FBFF), style = Stroke(1f * k, join = StrokeJoin.Round))
            }
        }
    }

    private fun DrawScope.triangle(x: Float, y: Float, half: Float, h: Float, color: Color) {
        val p = Path().apply {
            moveTo(x, y)
            lineTo(x + half, y + h)
            quadraticTo(x, y + h * 1.12f, x - half, y + h)
            close()
        }
        drawPath(p, color)
        drawPath(p, color, style = Stroke(half * 0.16f, join = StrokeJoin.Round))
    }

    /** Someone's home, with the lights on when it's dark. */
    private fun DrawScope.cabin(x: Float, y: Float, k: Float, snowy: Boolean = false) = at(x, y, k) {
        val wood = tone(0xFFA9694A)
        box(11f, -33f, 4.6f, 12f, 0.6f, tone(0xFF8C6A62))
        if (snowy) box(10.4f, -34.4f, 5.8f, 2.4f, 1.2f, tone(0xFFF7FBFF))
        box(-17f, -17f, 34f, 17.5f, 1f, wood)
        for (i in 1 until 4) line(-16.6f, -17f + i * 4.4f, 16.6f, -17f + i * 4.4f, 0.4f, tone(0xFF8D5439))
        val roof = Path().apply {
            moveTo(0f, -33f)
            lineTo(21f, -16f)
            lineTo(-21f, -16f)
            close()
        }
        val cover = if (snowy) tone(0xFFF7FBFF) else tone(0xFF7B4338)
        drawPath(roof, cover)
        drawPath(roof, cover, style = Stroke(2.4f, join = StrokeJoin.Round))
        val lit = sc.light != Light.Day || sc.sky.wet
        val glass = if (lit) Color(0xFFFFD27A) else tone(0xFFBFDDF0)
        if (lit) drawCircle(Brush.radialGradient(listOf(Color(0x66FFC45C), Color(0x00FFC45C)), Offset(-8.5f, -8.5f), 13f), 13f, Offset(-8.5f, -8.5f))
        box(-12.5f, -12.5f, 8f, 7.5f, 1f, tone(0xFFF3E4D0))
        box(-11.7f, -11.7f, 6.4f, 5.9f, 0.6f, glass)
        line(-8.5f, -11.7f, -8.5f, -5.8f, 0.6f, tone(0xFFF3E4D0))
        line(-11.7f, -8.8f, -5.3f, -8.8f, 0.6f, tone(0xFFF3E4D0))
        box(3.5f, -12.5f, 7.5f, 13f, 1.4f, tone(0xFF6A3B2E))
        dot(9.4f, -5.8f, 0.6f, Color(0xFFFFD27A))
        dot(0f, -23f, 2.6f, glass)
        if (sc.festive) {
            dot(7.2f, -8.6f, 2f, tone(0xFF3C8A56))
            dot(7.2f, -8.6f, 1f, tone(0xFF6A3B2E))
            dot(7.2f, -6.8f, 0.7f, Color(0xFFE5484D))
        }
    }

    private fun DrawScope.smoke(x: Float, y: Float, k: Float, t: Float) = at(x, y, k) {
        for (i in 0 until 5) {
            val p = (t * 0.13f + i / 5f) % 1f
            dot(13.3f - p * p * (6 + sc.wind * 34) + sin(p * 7 + i) * 1.2f, -35 - p * 24, 1.4f + p * 4, tone(0xFFF2F4F8).copy(alpha = 0.55f * (1 - p) * minOf(1f, p * 6)))
        }
    }

    /** Only around the holidays. */
    private fun DrawScope.fairyLights(x: Float, y: Float, k: Float, t: Float) {
        if (!sc.festive) return
        at(x, y, k) {
            for (i in 0..12) {
                val u = i / 12f * 2 - 1
                val on = 0.5f + 0.5f * sin(t * 2.2f + i * 2.1f)
                val color = Color(listOf(0xFFFF5A5F, 0xFFFFD24D, 0xFF5BD67F, 0xFF5BB8FF)[i % 4])
                val spot = Offset(u * 20.5f, -32f + abs(u) * 17 + 1.6f * abs(sin(i * 1.57f)))
                drawCircle(color.copy(alpha = 0.35f * on), 2.2f, spot)
                drawCircle(lerp(sc.tone(color), color, on), 0.95f, spot)
            }
        }
    }

    private fun DrawScope.snowman(x: Float, y: Float) = at(x, y, 1f) {
        val snow = tone(0xFFFFFFFF)
        val shade = tone(0xFFD5E3F2)
        for ((dy, r) in listOf(-7.5f to 8.6f, -20.5f to 6.4f, -31f to 5f)) {
            dot(0.7f, dy + 0.5f, r, shade)
            dot(-0.4f, dy, r - 0.5f, snow)
        }
        line(-5.5f, -21f, -13f, -27f, 0.9f, tone(0xFF6B4A38))
        line(-11f, -25.4f, -14f, -24.6f, 0.7f, tone(0xFF6B4A38))
        line(5.5f, -21f, 13f, -25f, 0.9f, tone(0xFF6B4A38))
        line(11f, -24f, 13f, -28f, 0.7f, tone(0xFF6B4A38))
        val coal = Color(0xFF2B3040)
        dot(-1.9f, -32.2f, 0.7f, coal)
        dot(1.9f, -32.2f, 0.7f, coal)
        for (i in -2..2) dot(i * 1.05f, -28.5f - abs(i) * 0.35f, 0.33f, coal)
        for (i in 0 until 3) dot(0f, -23f + i * 3.2f, 0.65f, coal)
        val nose = Path().apply {
            moveTo(0f, -31.6f)
            lineTo(5.4f, -30.2f)
            lineTo(0f, -29.7f)
            close()
        }
        drawPath(nose, tone(0xFFFF8B3D))
        val hat = tone(0xFF35405E)
        box(-6f, -36.4f, 12f, 1.8f, 0.9f, hat)
        box(-3.7f, -43f, 7.4f, 7.4f, 1f, hat)
        box(-3.7f, -38.2f, 7.4f, 1.7f, 0f, tone(0xFFE5484D))
    }

    private fun DrawScope.scarf(x: Float, y: Float, t: Float) = at(x, y, 1f) {
        val red = tone(0xFFE5484D)
        val end = Path().apply {
            moveTo(3f, -25.6f)
            val lift = 2 + sc.wind * 5
            for (i in 1..6) lineTo(3 + i * (1f + sc.wind * 0.8f), -25.6f + i * (1.7f - lift * 0.22f) + sin(t * (2 + sc.wind * 5) - i * 0.8f) * i * 0.14f)
        }
        drawPath(end, red, style = Stroke(2.5f, cap = StrokeCap.Butt, join = StrokeJoin.Round))
        line(-3.9f, -26.4f, 3.9f, -26.4f, 2.6f, red)
        for (i in -1..1) line(i * 2.4f, -27.6f, i * 2.4f, -25.2f, 0.6f, tone(0xFFFFC9C9))
    }

    /** With a face in October. */
    private fun DrawScope.pumpkin(x: Float, y: Float, k: Float) = at(x, y, k) {
        drawOval(shade(0x55000000), Offset(-6.6f, -0.7f), Size(13.2f, 1.8f))
        line(0.2f, -7.6f, 1.1f, -10.2f, 1.4f, tone(0xFF5E7B3A))
        for ((dx, c) in listOf(-3.3f to 0xFFE2701F, 3.3f to 0xFFE2701F, 0f to 0xFFF58A32)) drawOval(tone(c), Offset(dx - 3.5f, -8.4f), Size(7f, 8.6f))
        if (sc.date.monthValue == 10) {
            val glow = if (sc.night) Color(0xFFFFD75E) else Color(0xFF5B2A10)
            for (side in listOf(-1, 1)) triangle(side * 2.4f, -6.4f, 1f, 1.7f, glow)
            drawArc(glow, 10f, 160f, true, Offset(-3.2f, -5.4f), Size(6.4f, 4f))
        }
    }

    private fun DrawScope.lamp(x: Float, y: Float, k: Float = 1f) = at(x, y, k) {
        val iron = tone(0xFF39445A)
        val lit = sc.light != Light.Day || sc.sky.wet || sc.sky == Sky.Fog
        line(0f, 0f, 0f, -31f, 1.3f, iron)
        box(-2.2f, -1.6f, 4.4f, 2f, 0.7f, iron)
        if (lit) drawCircle(Brush.radialGradient(listOf(Color(0x99FFD98A), Color(0x33FFD98A), Color(0x00FFD98A)), Offset(0f, -34.5f), 17f), 17f, Offset(0f, -34.5f))
        box(-2.4f, -37.5f, 4.8f, 6f, 1.3f, if (lit) Color(0xFFFFE9B0) else tone(0xFFDCE8F0))
        box(-3.3f, -38.8f, 6.6f, 1.8f, 0.9f, iron)
        box(-2.8f, -32f, 5.6f, 1.2f, 0.5f, iron)
    }

    private fun DrawScope.bench(x: Float, y: Float) = at(x, y, 1f) {
        val wood = tone(0xFF9A6B4B)
        for (dx in listOf(-8f, 8f)) line(dx, 0f, dx, -9.5f, 1.1f, tone(0xFF39445A))
        for (dy in listOf(-10.5f, -8f, -4.6f)) line(-10.5f, dy, 10.5f, dy, 1.6f, wood)
    }

    private fun DrawScope.fence() {
        val wood = tone(0xFFF1E6D2)
        for (y in listOf(76.5f, 80f)) line(left - 2, y, 104f, y - 1, 0.9f, wood)
        var x = 97f
        while (x > left) {
            line(x, 74.5f, x, 83.5f, 1.5f, wood)
            x -= 11
        }
    }

    // The beach.

    private fun DrawScope.sunbrella(x: Float, y: Float, folded: Boolean = false) = rotate(if (folded) 0f else -11f, Offset(x, y)) {
        at(x, y, 1f) {
            line(0f, 0f, 0f, -41f, 1.2f, tone(0xFFFDF6E8))
            if (folded) {
                val shut = Path().apply {
                    moveTo(0f, -42f)
                    quadraticTo(4.6f, -26f, 1.6f, -19f)
                    lineTo(-1.6f, -19f)
                    quadraticTo(-4.6f, -26f, 0f, -42f)
                    close()
                }
                drawPath(shut, tone(0xFFFF6B5E))
                line(-2.6f, -26f, 2.6f, -26f, 0.8f, tone(0xFFFFF4E4))
                return@at
            }
            // Six panels, each a slice between two curves.
            for (i in 0 until 6) {
                val a = -24f + i * 8
                val b = a + 8
                val panel = Path().apply {
                    moveTo(0f, -44f)
                    cubicTo(a * 0.62f, -43.6f, a * 0.96f, -36f, a, -27f)
                    quadraticTo((a + b) / 2, -24.4f, b, -27f)
                    cubicTo(b * 0.96f, -36f, b * 0.62f, -43.6f, 0f, -44f)
                    close()
                }
                drawPath(panel, tone(if (i % 2 == 0) 0xFFFF6B5E else 0xFFFFF4E4))
            }
            dot(0f, -44.4f, 1.1f, tone(0xFFFDF6E8))
        }
        drawOval(shade(0x33805A20), Offset(x - 5, y - 1), Size(10f, 2.2f))
    }

    private fun DrawScope.towel() {
        val p = Path().apply {
            moveTo(72f, 88f)
            lineTo(91f, 88f)
            lineTo(96f, 95.5f)
            lineTo(74f, 95.5f)
            close()
        }
        drawPath(p, tone(0xFF2FA7A0))
        drawPath(p, tone(0xFF2FA7A0), style = Stroke(1.2f, join = StrokeJoin.Round))
        for (i in 0 until 3) line(76f + i * 6.4f, 88.4f, 78.6f + i * 7f, 95.1f, 1.4f, tone(0xFFE9FBF8))
        // A book, left open.
        box(80f, 89.4f, 4.4f, 2.5f, 0.4f, tone(0xFFFFFFFF))
        line(82.2f, 89.5f, 82.2f, 91.8f, 0.35f, tone(0xFF9AA9B8))
    }

    private fun DrawScope.ball(x: Float, y: Float) {
        drawOval(shade(0x33805A20), Offset(x - 5, y + 3.2f), Size(10f, 2f))
        dot(x, y, 4.4f, tone(0xFFFFFFFF))
        for ((i, c) in listOf(0xFFFF6B5E, 0xFF3AA0F0, 0xFFFFC83D).withIndex()) drawArc(tone(c), i * 120f - 20, 60f, true, Offset(x - 4.4f, y - 4.4f), Size(8.8f, 8.8f))
        dot(x, y, 1f, tone(0xFFFFFFFF))
    }

    private fun DrawScope.starfish(x: Float, y: Float) {
        for (i in 0 until 5) {
            val a = Math.toRadians(i * 72.0 - 80).toFloat()
            line(x, y, x + cos(a) * 2.6f, y + sin(a) * 1.9f, 1.6f, tone(0xFFFF9466))
        }
    }

    private fun DrawScope.boat(x: Float, y: Float, t: Float) = rotate(sin(t * 0.8f) * 2.5f, Offset(x, y)) {
        at(x, y, 1f) {
            fun sail(tip: Float, side: Float, color: Color) = drawPath(
                Path().apply {
                    moveTo(tip, -13f)
                    quadraticTo(tip + side * 1.3f, -5f, tip + side, -1.8f)
                    lineTo(tip, -1.8f)
                    close()
                },
                color,
            )
            sail(0.5f, 6f, tone(0xFFFFFFFF))
            sail(-0.4f, -4.4f, tone(0xFFFFB36B))
            drawPath(
                Path().apply {
                    moveTo(-6.4f, -1f)
                    lineTo(7.4f, -1f)
                    quadraticTo(5.4f, 2.2f, 3.6f, 2.2f)
                    lineTo(-3.8f, 2.2f)
                    close()
                },
                tone(0xFFD9534A),
            )
        }
    }

    private fun DrawScope.gulls(t: Float) {
        for (i in 0 until 3) {
            val x = left + (wide * 0.45f + i * 9 + t * 1.4f) % (wide + 20) - 10
            val y = 34f + i * 4.5f + sin(t * 0.5f + i) * 2
            val flap = 1.4f * sin(t * 4 + i * 2)
            val p = Path().apply {
                moveTo(x - 3.4f, y - flap)
                quadraticTo(x - 1.5f, y - 1.6f, x, y)
                quadraticTo(x + 1.5f, y - 1.6f, x + 3.4f, y - flap)
            }
            drawPath(p, tone(0xFF4C5C70), style = Stroke(0.75f, cap = StrokeCap.Round))
        }
    }

    private fun DrawScope.campfire(x: Float, y: Float, t: Float) {
        val flicker = 0.9f + 0.1f * sin(t * 9) * sin(t * 5.3f)
        drawCircle(Brush.radialGradient(listOf(Color(0x99FF9A3D), Color(0x33FF9A3D), Color(0x00FF9A3D)), Offset(x, y - 4), 28 * flicker), 28 * flicker, Offset(x, y - 4))
        line(x - 6.5f, y + 1.5f, x + 6.5f, y - 1, 2f, Color(0xFF6B4028))
        line(x - 6.5f, y - 1, x + 6.5f, y + 1.5f, 2f, Color(0xFF7D4C30))
        for ((k, c) in listOf(1f to 0xFFFF7A2E, 0.68f to 0xFFFFB13D, 0.36f to 0xFFFFE9A0)) {
            val lean = sin(t * 5 + k * 4) * 1.4f
            val h = 13 * k * (0.9f + 0.14f * sin(t * 7.3f + k * 9))
            drawPath(
                Path().apply {
                    moveTo(x + lean, y - h - 1)
                    cubicTo(x + 1.5f * k, y - h * 0.6f, x + 5.4f * k, y - h * 0.4f, x + 4 * k, y - 1)
                    quadraticTo(x, y + 1.4f, x - 4 * k, y - 1)
                    cubicTo(x - 5.4f * k, y - h * 0.4f, x - 1.8f * k, y - h * 0.5f, x + lean, y - h - 1)
                    close()
                },
                Color(c),
            )
        }
        for (i in 0 until 5) {
            val p = (t * 0.45f + i * 0.2f) % 1f
            dot(x + sin(p * 6 + i * 2) * 3 - p * sc.wind * 12, y - 9 - p * 20, 0.5f, Color(0xFFFFC46B).copy(alpha = 1 - p))
        }
    }

    // The storm.

    private val beacon = Offset(76f, 24.5f)

    private fun DrawScope.lighthouse() {
        val rock = tone(0xFF56606E)
        drawPath(
            Path().apply {
                moveTo(46f, 90f)
                lineTo(54f, 76f)
                lineTo(63f, 70.5f)
                lineTo(86f, 69.5f)
                lineTo(95f, 73f)
                lineTo(104f, 82f)
                lineTo(104f, 96f)
                lineTo(46f, 96f)
                close()
            },
            rock,
        )
        drawPath(
            Path().apply {
                moveTo(54f, 76f)
                lineTo(63f, 70.5f)
                lineTo(74f, 70f)
                lineTo(66f, 78f)
                lineTo(60f, 92f)
                lineTo(48f, 92f)
                close()
            },
            tone(0xFF6D7886),
        )
        fun edge(y: Float) = 5f + (y - 29f) / 41f * 3.6f
        for (i in 0 until 5) {
            val a = 29f + i * 8.3f
            val b = a + 8.4f
            drawPath(
                Path().apply {
                    moveTo(76 - edge(a), a)
                    lineTo(76 + edge(a), a)
                    lineTo(76 + edge(b), b)
                    lineTo(76 - edge(b), b)
                    close()
                },
                tone(if (i % 2 == 0) 0xFFF6F1EA else 0xFFE0524C),
            )
        }
        box(69.2f, 27.2f, 13.6f, 2.2f, 0.8f, tone(0xFF39445A))
        box(72f, 20.6f, 8f, 7f, 0.8f, Color(0xFFFFEDB3))
        line(76f, 20.6f, 76f, 27.4f, 0.6f, tone(0xFF39445A))
        triangle(76f, 14.6f, 5.6f, 5.8f, tone(0xFFE0524C))
        box(74.4f, 63f, 4f, 7.4f, 1.8f, tone(0xFF39445A))
        box(74.9f, 45f, 2.4f, 4f, 1.1f, Color(0xFFFFD98A))
        // The keeper's house.
        box(85.5f, 63f, 11f, 8f, 0.6f, tone(0xFFE9E1D6))
        triangle(91f, 57f, 7f, 6f, tone(0xFF7B4338))
        box(89f, 65f, 3.6f, 3.4f, 0.5f, Color(0xFFFFD27A))
    }

    private fun DrawScope.beam(t: Float) {
        val turn = t * 0.75f
        for (side in 0..1) {
            val a = turn + side * PI.toFloat()
            // Seen from the side: long when it points along the coast, and gone when it points away.
            val reach = cos(a) * 130
            val toward = 0.35f + 0.25f * sin(a)
            if (abs(reach) < 12) continue
            val spread = 5 + 9 * abs(cos(a))
            drawPath(
                Path().apply {
                    moveTo(beacon.x, beacon.y - 1.4f)
                    lineTo(beacon.x + reach, beacon.y - spread + 4)
                    lineTo(beacon.x + reach, beacon.y + spread + 4)
                    lineTo(beacon.x, beacon.y + 1.4f)
                    close()
                },
                Brush.horizontalGradient(listOf(Color(0xFFFFEDB3).copy(alpha = toward), Color(0x00FFEDB3)), beacon.x, beacon.x + reach),
            )
        }
        drawCircle(Brush.radialGradient(listOf(Color(0xCCFFF3CC), Color(0x00FFEDB3)), beacon, 12f), 12f, beacon)
    }

    // The meadow.

    private fun DrawScope.flower(x: Float, y: Float, i: Int) {
        line(x, y, x, y - 2.6f, 0.45f, tone(0xFF4C9444))
        val color = tone(listOf(0xFFFFFFFF, 0xFFFFD84D, 0xFFFF8FB3, 0xFFB79CFF)[i % 4])
        for (k in 0 until 5) {
            val a = Math.toRadians(k * 72.0).toFloat()
            dot(x + cos(a) * 0.95f, y - 3 + sin(a) * 0.95f, 0.75f, color)
        }
        dot(x, y - 3, 0.65f, tone(if (i % 4 == 1) 0xFFE58A2F else 0xFFFFC83D))
    }

    private fun DrawScope.rabbit(x: Float, y: Float) = at(x, y, 1f) {
        val fur = tone(0xFFF3E6DA)
        drawOval(shade(0x33305020), Offset(-6.5f, -1f), Size(14f, 2f))
        for (dx in listOf(-5.2f, -3f)) {
            line(dx, -8f, dx - 0.7f, -13.4f, 1.9f, fur)
            line(dx, -8.6f, dx - 0.6f, -12.8f, 0.7f, tone(0xFFF5B5B8))
        }
        drawOval(fur, Offset(-4f, -7f), Size(10.5f, 7.4f))
        dot(-4.2f, -6.8f, 3f, fur)
        dot(6.4f, -3.2f, 1.6f, tone(0xFFFFFFFF))
        dot(-5.2f, -7.3f, 0.5f, Color(0xFF3A2B2B))
        dot(-7f, -6.2f, 0.45f, tone(0xFFE98A94))
    }

    private fun DrawScope.kite(t: Float) {
        val pull = 0.5f + sc.wind
        val x = 42f + sin(t * 0.7f) * 4 * pull
        val y = 28f + sin(t * 1.1f + 1) * 3 * pull
        drawPath(Path().apply { moveTo(x, y + 6); quadraticTo(x - 2, 66f, left + wide * 0.36f, 79f) }, sc.tone(Color.White).copy(alpha = 0.7f), style = Stroke(0.35f))
        rotate(16 + sin(t * 1.4f) * 7, Offset(x, y)) {
            fun part(color: Long, vararg at: Pair<Float, Float>) = drawPath(Path().apply { at.forEachIndexed { i, (a, b) -> if (i == 0) moveTo(x + a, y + b) else lineTo(x + a, y + b) }; close() }, tone(color))
            part(0xFFFF6B5E, 0f to -8f, 5.4f to -1.5f, 0f to -1.5f)
            part(0xFFFFC83D, 0f to -8f, -5.4f to -1.5f, 0f to -1.5f)
            part(0xFF3AA0F0, 0f to 8f, 5.4f to -1.5f, 0f to -1.5f)
            part(0xFF5BC98A, 0f to 8f, -5.4f to -1.5f, 0f to -1.5f)
        }
        val tail = Path().apply {
            moveTo(x - 2, y + 7.6f)
            for (i in 1..9) lineTo(x - 2 - i * 0.9f, y + 7.6f + i * 1.7f + sin(t * 4 - i * 0.9f) * 0.2f * i)
        }
        drawPath(tail, tone(0xFFFF6B5E), style = Stroke(0.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }

    private fun DrawScope.fireflies(t: Float) {
        for (i in 0 until (wide / 9).toInt()) {
            val x = left + wide * chance(i, 101) + sin(t * 0.4f + i) * 4
            val y = 68 + 26 * chance(i, 102) + sin(t * 0.6f + i * 2) * 3
            val on = (sin(t * (0.9f + chance(i, 103)) + i * 1.7f)).coerceAtLeast(0f)
            drawCircle(Brush.radialGradient(listOf(Color(0xFFE9FF8A).copy(alpha = 0.55f * on), Color(0x00E9FF8A)), Offset(x, y), 2.8f), 2.8f, Offset(x, y))
            dot(x, y, 0.55f, Color(0xFFF6FFC4).copy(alpha = on))
        }
    }

    // People, and a dog.

    /** Someone in a yellow raincoat, who can't leave a puddle alone. */
    private fun DrawScope.puddleJumper(x: Float, y: Float, t: Float) {
        val round = 1.5f
        val p = (t % round) / round
        val air = 0.62f
        val up = if (p < air) sin(p / air * PI.toFloat()) else 0f
        val squash = if (p >= air) sin((p - air) / (1 - air) * PI.toFloat()) else 0f
        // The splash starts as the boots land.
        val splash = ((p - air + 1) % 1f) * round / 0.75f
        if (splash < 1f) for (i in 0 until 12) {
            val a = -PI.toFloat() * (0.12f + 0.76f * i / 11f)
            val far = (9 + 7 * chance(i, 111)) * splash
            dot(x + cos(a) * far * 1.25f, y + sin(a) * far * 1.5f + 17 * splash * splash, 1.15f * (1 - splash * 0.6f), lerp(tone(0xFFA9CBE4), Color.White, 0.35f).copy(alpha = 1 - splash))
        }
        val ring = ((t * 0.9f) % 1f)
        drawOval(Color.White.copy(alpha = 0.4f * (1 - ring)), Offset(x - 12 * ring, y - 2.4f * ring + 0.5f), Size(24 * ring, 4.8f * ring), style = Stroke(0.5f))
        drawOval(Color(0x33203040), Offset(x - 6 + up * 2, y - 0.8f), Size(12 - up * 4, 2.2f))

        at(x, y - up * 13, 1f) {
            scale(1 + squash * 0.07f, 1 - squash * 0.09f, Offset.Zero) {
                val coat = tone(0xFFFFC93C)
                val fold = tone(0xFFE9A92A)
                val boots = tone(0xFFE5484D)
                val skin = tone(0xFFE0A47E)
                val tuck = up * 2.4f
                for (side in listOf(-1f, 1f)) {
                    line(side * 2.6f, -9f, side * (3f + up), -4.5f - tuck, 2.6f, tone(0xFF3D5A8A))
                    line(side * (3f + up), -4.8f - tuck, side * (3f + up), -1.4f - tuck, 3f, boots)
                    line(side * (3f + up), -1.2f - tuck, side * (4.3f + up), -1.2f - tuck, 2.3f, boots)
                    // The arms go up with the jump.
                    val hand = Offset(side * (11f - up * 1.5f), -17f - up * 11)
                    line(side * 4.4f, -20.5f, hand.x, hand.y, 3.3f, fold)
                    dot(hand.x + side * 0.8f, hand.y - 0.8f * up, 1.45f, skin)
                }
                val body = Path().apply {
                    moveTo(-4.6f, -23f)
                    lineTo(4.6f, -23f)
                    quadraticTo(7f, -14f, 8.6f, -8.4f)
                    quadraticTo(0f, -6f, -8.6f, -8.4f)
                    quadraticTo(-7f, -14f, -4.6f, -23f)
                    close()
                }
                drawPath(body, coat)
                drawPath(body, coat, style = Stroke(1.2f, join = StrokeJoin.Round))
                line(0f, -21f, 0f, -7.6f, 0.5f, fold)
                for (i in 0 until 3) dot(1.5f, -19f + i * 4, 0.6f, tone(0xFFFFFFFF))
                val hood = Path().apply {
                    moveTo(0f, -38.4f)
                    cubicTo(7f, -37f, 8.6f, -29.5f, 6.4f, -24f)
                    quadraticTo(0f, -20.6f, -6.4f, -24f)
                    cubicTo(-8.6f, -29.5f, -7f, -37f, 0f, -38.4f)
                    close()
                }
                drawPath(hood, coat)
                drawCircle(fold, 5.4f, Offset(0f, -28.4f))
                drawCircle(skin, 4.7f, Offset(0f, -28.1f))
                val dark = Color(0xFF3A2B2B)
                drawArc(tone(0xFF5A3A2A), 200f, 140f, false, Offset(-3.6f, -32.2f), Size(7.2f, 5f), style = Stroke(1.5f, cap = StrokeCap.Round))
                dot(-1.8f, -28.4f, 0.6f, dark)
                dot(1.8f, -28.4f, 0.6f, dark)
                for (side in listOf(-1, 1)) dot(side * 3f, -26.8f, 0.85f, tone(0xFFF08A7A).copy(alpha = 0.7f))
                drawArc(dark, 15f, 150f, up > 0.4f, Offset(-1.6f, -27.9f), Size(3.2f, 2.4f + up), style = if (up > 0.4f) androidx.compose.ui.graphics.drawscope.Fill else Stroke(0.55f, cap = StrokeCap.Round))
            }
        }
    }

    /** Someone out for a walk with an umbrella. */
    private fun DrawScope.walker(x: Float, y: Float, step: Float) {
        drawOval(Color(0x33203040), Offset(x - 6, y - 0.8f), Size(13f, 2.2f))
        at(x, y - abs(sin(step)) * 0.7f, 1f) {
            val (brolly, light, coat) = when (sc.season) {
                Season.Spring -> Triple(0xFF3AA0C8, 0xFF7CC9E4, 0xFFF2B63C)
                Season.Summer -> Triple(0xFFFF6B5E, 0xFFFF9A8C, 0xFF3D8A8A)
                Season.Autumn -> Triple(0xFF3E6FB5, 0xFF7BA2DB, 0xFF7E4A5C)
                Season.Winter -> Triple(0xFFD8455A, 0xFFF08593, 0xFF3F5B86)
            }
            for (side in listOf(-1f, 1f)) {
                val swing = sin(step) * side * 3.4f
                val foot = Offset(swing, -1.2f - max(0f, cos(step) * side) * 1.3f)
                line(0f, -11f, foot.x, foot.y - 1.2f, 2.5f, tone(0xFF38435C))
                line(foot.x, foot.y, foot.x + 1.7f, foot.y, 2.2f, tone(0xFF5B3A2E))
            }
            val body = Path().apply {
                moveTo(-3.4f, -24f)
                lineTo(3.4f, -24f)
                quadraticTo(5.2f, -16f, 5.4f, -8.8f)
                lineTo(-5.4f, -8.8f)
                quadraticTo(-5.2f, -16f, -3.4f, -24f)
                close()
            }
            drawPath(body, tone(coat))
            drawPath(body, tone(coat), style = Stroke(1.4f, join = StrokeJoin.Round))
            dot(0.3f, -29.4f, 4.3f, tone(0xFF4A2F26))
            dot(1.1f, -28.6f, 3.5f, tone(0xFFC98F6B))
            dot(2.6f, -29f, 0.5f, Color(0xFF33261F))
            line(-3f, -24.4f, 3.2f, -24.4f, 2.2f, tone(brolly))
            line(5f, -17f, 5f, -44f, 0.7f, tone(0xFF5B4636))
            line(1.4f, -21f, 5f, -18f, 2.6f, sc.tone(lerp(Color(coat), Color.Black, 0.14f)))
            dot(5.1f, -18.4f, 1.3f, tone(0xFFC98F6B))
            for (i in 0 until 5) {
                val a = -17.5f + i * 7
                val b = a + 7
                drawPath(
                    Path().apply {
                        moveTo(5f, -48f)
                        cubicTo(5 + a * 0.6f, -47.6f, 5 + a * 0.95f, -42f, 5 + a, -35.5f)
                        quadraticTo(5 + (a + b) / 2, -33.4f - 1.4f, 5 + b, -35.5f)
                        cubicTo(5 + b * 0.95f, -42f, 5 + b * 0.6f, -47.6f, 5f, -48f)
                        close()
                    },
                    tone(if (i % 2 == 0) brolly else light),
                )
            }
            line(5f, -48f, 5f, -50f, 0.9f, tone(0xFF5B4636))
        }
    }

    /** It has a raincoat too. */
    private fun DrawScope.dog(x: Float, y: Float, step: Float) {
        drawOval(Color(0x33203040), Offset(x - 7, y - 0.8f), Size(15f, 2f))
        val fur = tone(0xFFC98A4E)
        at(x, y - abs(sin(step * 1.5f)) * 0.5f, 1f) {
            for ((i, dx) in listOf(-4.6f, -3f, 3f, 4.6f).withIndex()) line(dx, -4.5f, dx + sin(step * 1.5f + i * 1.6f) * 1.5f, -0.8f, 1.5f, if (i % 2 == 0) fur else tone(0xFFB1753E))
            line(-6f, -7.6f, -9f, -11f + sin(step * 4) * 1.2f, 1.4f, fur)
            box(-6.4f, -9f, 12.8f, 5.4f, 2.6f, fur)
            box(-4.8f, -9.6f, 8.6f, 5.2f, 1.8f, tone(0xFFFFC93C))
            dot(7.4f, -10.6f, 3.1f, fur)
            box(8.4f, -10.6f, 4.2f, 2.8f, 1.3f, tone(0xFFDDA468))
            dot(12.4f, -10.2f, 0.75f, Color(0xFF33261F))
            dot(8.4f, -11.4f, 0.5f, Color(0xFF33261F))
            line(5.8f, -12.2f, 4.8f, -9f, 1.8f, tone(0xFF9A6232))
        }
        // The lead.
        drawPath(Path().apply { moveTo(x + 5, y - 9); quadraticTo(x + 13, y - 7, x + 24.5f, y - 18) }, tone(0xFFD8455A), style = Stroke(0.5f, cap = StrokeCap.Round))
    }

    // The basics.

    private fun DrawScope.at(x: Float, y: Float, k: Float, draw: DrawScope.() -> Unit) = translate(x, y) { scale(k, Offset.Zero, draw) }
    private fun DrawScope.dot(x: Float, y: Float, r: Float, color: Color) = drawCircle(color, r, Offset(x, y))
    private fun DrawScope.line(x1: Float, y1: Float, x2: Float, y2: Float, w: Float, color: Color) = drawLine(color, Offset(x1, y1), Offset(x2, y2), w, StrokeCap.Round)
    private fun DrawScope.box(x: Float, y: Float, w: Float, h: Float, r: Float, color: Color) = drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(r))

    private companion object {
        val CloudShape by lazy { cloudPath(0f, 0f, 1f) }
        val LeafColors = listOf(0xFFE8863A, 0xFFD3542E, 0xFFF0B63C)
    }
}

/** From December until a week into January. */
private val Scene.festive get() = date.monthValue == 12 || date.monthValue == 1 && date.dayOfMonth <= 6
