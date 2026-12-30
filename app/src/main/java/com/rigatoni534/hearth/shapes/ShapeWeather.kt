package com.rigatoni534.hearth.shapes

import android.os.SystemClock
import androidx.compose.runtime.FloatState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.rigatoni534.hearth.seasons.Holiday
import com.rigatoni534.hearth.seasons.burstBetween
import com.rigatoni534.hearth.ui.Mesh
import com.rigatoni534.hearth.weather.Effects
import com.rigatoni534.hearth.weather.Light
import com.rigatoni534.hearth.weather.Sky
import com.rigatoni534.hearth.weather.boltAt
import com.rigatoni534.hearth.weather.strikeBetween
import com.rigatoni534.hearth.weather.strikeNear
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * What the weather does to the shapes. Rain fills the grooves between their points and pours out when those
 * tip, and stays on the ground, where it swishes when the phone moves. Snow lies on them until it slides off, wind blows them
 * along, and lightning throws them around. [seconds] is the time the weather's drawn by.
 */
class ShapeWeather(private val seconds: FloatState) {
    /** The weather, or null when it leaves the shapes alone. */
    var fx: Effects? = null
    /** Fireworks give them a push as well. */
    var holiday: Holiday? = null
    /** How much stronger than down the pull to the right is. The phone's sensors say so. */
    var pull = 0f

    internal val pool = Pool()
    private val random = Random(5)
    private var density = 1f
    private var wide = 1f
    private var high = 1f
    private var last = Float.NaN
    private var awaySince = 0L
    private var over = 0f

    /** Whether shapes blow out on the left and come back on the right. */
    internal var through = false
        private set

    val wantsSensors get() = fx?.sky?.rainy == true

    private val wet get() = when (fx?.sky) {
        Sky.Drizzle -> 0.35f
        Sky.Rain -> 0.7f
        Sky.Downpour -> 1.25f
        Sky.Thunder -> 1.1f
        Sky.Sleet -> 0.35f
        else -> 0f
    }
    private val snowing get() = when (fx?.sky) {
        Sky.Snow -> 0.6f
        Sky.Blizzard -> 1.4f
        Sky.Sleet -> 0.3f
        else -> 0f
    }

    /** How high the ground is at [x], for the rain to land on. */
    fun ground(x: Float): Float = high - pool.height(x / wide)

    /** The phone was turned quickly, or shaken: the water stays behind. */
    fun jolt(speed: Float) = pool.shove(speed * density)

    /** The homescreen went away. It keeps raining there. */
    fun leave() {
        awaySince = SystemClock.elapsedRealtime()
        last = Float.NaN
    }

    // Drops and clumps on their way down.
    private val most = 280
    private val px = FloatArray(most)
    private val py = FloatArray(most)
    private val pvx = FloatArray(most)
    private val pvy = FloatArray(most)
    private val left = FloatArray(most)
    private val snowy = BooleanArray(most)
    private val from = arrayOfNulls<Floater>(most)
    private var next = 0

    private fun spawn(x: Float, y: Float, vx: Float, vy: Float, life: Float, snow: Boolean, source: Floater?) {
        px[next] = x; py[next] = y; pvx[next] = vx; pvy[next] = vy; left[next] = life; snowy[next] = snow; from[next] = source
        next = (next + 1) % most
    }

    private val deepest get() = high * 0.2f

    /** The water and the snow on the ground come and go. */
    private fun grow(dt: Float) {
        if (wet > 0) {
            val mean = pool.mean
            if (mean < deepest) pool.rain(minOf(deepest - mean, wet * deepest / 100f * dt))
        } else if (pool.mean > 0) pool.rain(-deepest / (if (fx?.sky == Sky.Clear) 70f else 130f) * dt)
        if (snowing > 0) pool.snow(snowing * deepest / 130f * dt, deepest * 0.6f)
        else if (!pool.snow.all { it == 0f }) {
            val melts = deepest / (if (wet > 0) 40f else 120f) * dt
            pool.snow(-melts, 0f)
            pool.rain(melts * 0.4f)
        }
    }

    internal fun step(floaters: List<Floater>, w: Float, h: Float, dt: Float, unit: Float, bounce: Boolean) {
        density = unit
        wide = w
        high = h
        if (awaySince != 0L) {
            val away = ((SystemClock.elapsedRealtime() - awaySince) / 1000f).coerceIn(0f, 600f)
            awaySince = 0
            // In steps, as it stops when it's full.
            repeat(60) { grow(away / 60) }
        }
        val t = seconds.floatValue
        val before = if (last.isNaN()) t else last
        last = t
        holiday?.let { day -> burstBetween(day, before, t, w, h)?.let { at -> blast(floaters, at) } }
        val fx = fx
        if (fx == null) {
            through = false
            if (!pool.empty) { pool.water.fill(0f); pool.snow.fill(0f) }
            for (f in floaters) { f.filled.fill(0f); f.snow = 0f; f.charge = 0f }
            left.fill(0f)
            return
        }
        if (dt <= 0f) return
        grow(dt)
        if (fx.sky == Sky.Thunder) strikeBetween(before, t).let { if (it > 0f) strike(floaters, strikeNear(t), it) }

        // Gusts come and go.
        val wind = if (fx.sky == Sky.Blizzard) maxOf(fx.wind, 0.6f) else fx.wind
        val gust = 0.35f + 0.65f * maxOf(0f, 0.6f * sin(t * 0.45f) + 0.5f * sin(t * 1.27f + 1))
        through = wind > 0.5f
        val blow = wind.pow(1.5f) * gust * 330 * density
        for (f in floaters) affect(f, t, dt, blow, bounce)
        fall(floaters, dt, blow)

        over = minOf(over + dt, 0.05f)
        while (over >= 1 / 120f) {
            over -= 1 / 120f
            pool.step(1 / 120f, w, 1_500 * density, pull - blow / (1_500 * density) * 0.25f)
        }
    }

    private fun affect(f: Floater, t: Float, dt: Float, blow: Float, bounce: Boolean) {
        f.vx -= blow * dt * (if (f.fast) 1.6f else 1f)
        f.spin -= blow / density * dt * 0.12f
        if (fx?.sky == Sky.Fog) { f.vx *= exp(-0.5f * dt); f.vy *= exp(-0.5f * dt) }
        f.charge = maxOf(0f, f.charge - dt / 0.9f)

        val reach = f.extent(Down)
        // Swimming: up as far as it's under, slowed down, and carried along. It makes waves itself.
        val at = f.x / wide
        if (at in 0f..1f) {
            val under = ((f.y + reach - (high - pool.height(at))) / (reach * 2)).coerceIn(0f, 1f)
            val soft = pool.water[(at * pool.columns).toInt().coerceIn(0, pool.columns - 1)]
            if (under > 0f && soft > 4 * density) {
                val lift = if (bounce) high * 2.2f * 2.1f else 620 * density
                f.vy -= lift * under * dt
                val drag = exp(-(if (bounce) 3.2f else 1.3f) * under * dt)
                f.vy *= drag
                f.vx = f.vx * drag + pool.flowAt(at) * (1 - drag) * 0.8f
                f.spin *= exp(-0.8f * under * dt)
                if (!f.under && f.vy > 90 * density) {
                    pool.splash(at, minOf(f.vy * 0.05f, 26 * density), 2)
                    repeat(7) { spawn(f.x + (random.nextFloat() - 0.5f) * f.sizePx * 0.8f, ground(f.x) - 2 * density, (random.nextFloat() - 0.5f) * 260 * density, -(90 + 220 * random.nextFloat()) * density, 1.2f, false, f) }
                }
                pool.splash(at, abs(f.vy) * under * dt * 0.10f, (f.sizePx / wide * pool.columns / 3).toInt().coerceIn(1, 6))
            }
            f.under = under > 0f
        }

        // The water on it leans with the phone, and swings when the shape's hit or turns around.
        val turned = ((f.vx - f.lastVx) / (420 * density)).coerceIn(-1f, 1f)
        f.lastVx = f.vx
        f.leanVel += turned * 5f + (-70f * (f.lean + pull.coerceIn(-0.8f, 0.8f)) - 2.6f * f.leanVel) * dt
        f.lean = (f.lean + f.leanVel * dt).coerceIn(-1.1f, 1.1f)

        if (f.grooves.isNotEmpty() && (wet > 0 || f.filled.any { it > 0f })) hold(f, dt)

        // Rain that bounces off the top.
        if (wet > 0 && random.nextFloat() < wet * f.sizePx / density / 100 * 5 * dt) {
            val dir = -Down + (random.nextFloat() - 0.5f) * 1.9f
            val e = f.extent(dir)
            repeat(2) { spawn(f.x + cos(dir) * e, f.y + sin(dir) * e, (random.nextFloat() - 0.5f) * 110 * density, -(50 + 80 * random.nextFloat()) * density, 0.35f, false, f) }
        }

        if (snowing > 0) f.snow = minOf(1f, f.snow + snowing * dt / 12f)
        else f.snow = maxOf(0f, f.snow - dt / (if (wet > 0) 5f else 25f))
        // It slides off when it turns, and falls off when it's hit.
        f.snow = maxOf(0f, f.snow - abs(f.spin) * 0.0009f * dt)
        if (f.snow > 0.2f && f.squash > 0.42f) {
            shed(f, (4 + 8 * f.snow).toInt())
            f.snow *= 0.45f
        }
    }

    /** Rain gets into the grooves that are open to the sky, and out of the ones that are full or tip over. */
    private fun hold(f: Floater, dt: Float) {
        outline(f)
        for ((k, groove) in f.grooves.withIndex()) {
            val rim = rims(f, groove)
            val a = rimLeft % ProfileBins
            val b = rimRight % ProfileBins
            val room = area(f, rim)
            if (wet > 0 && room > 0) f.filled[k] += wet * abs(edgeX[b] - edgeX[a]) * 2.2f * density * dt
            val much = f.filled[k]
            if (much <= 0f) continue
            if (wet == 0f) f.filled[k] = maxOf(0f, much - 4 * density * density * dt)
            val over = f.filled[k] - room
            if (over <= 0f) continue
            val out = minOf(over, over * 7 * dt + 18 * density * density * dt)
            f.filled[k] -= out
            f.drips[k] += out / (11 * density * density)
            // Over the lower side.
            val side = if (depth(f, a) > depth(f, b)) a else b
            val dir = if (edgeX[side] < (edgeX[a] + edgeX[b]) / 2) -1 else 1
            while (f.drips[k] >= 1f) {
                f.drips[k] -= 1f
                spawn(
                    edgeX[side] + dir * density, edgeY[side] - density, f.vx * 0.6f + dir * (16 + 22 * random.nextFloat()) * density,
                    f.vy * 0.6f + 14 * random.nextFloat() * density, 3f, false, f,
                )
            }
        }
    }

    /** How low point [i] of the outline is, when down is where the water on [f] goes. */
    private fun depth(f: Floater, i: Int) = edgeY[i] - f.lean * (edgeX[i] - f.x)

    private var rimLeft = 0
    private var rimRight = 0

    /** Finds what's highest on both sides of [groove], the way it's turned now. Says how low the lower one is: more water runs out there. */
    private fun rims(f: Floater, groove: IntArray): Float {
        rimLeft = groove[2]
        rimRight = groove[2]
        for (j in groove[0]..groove[2]) if (depth(f, j % ProfileBins) < depth(f, rimLeft % ProfileBins)) rimLeft = j
        for (j in groove[2]..groove[1]) if (depth(f, j % ProfileBins) < depth(f, rimRight % ProfileBins)) rimRight = j
        return maxOf(depth(f, rimLeft % ProfileBins), depth(f, rimRight % ProfileBins))
    }

    /** How much water fits between the last [rims] when its surface is at [level]. */
    private fun area(f: Floater, level: Float): Float {
        var sum = 0f
        var before = (depth(f, rimLeft % ProfileBins) - level).coerceAtLeast(0f)
        for (j in rimLeft + 1..rimRight) {
            val i = j % ProfileBins
            val deep = (depth(f, i) - level).coerceAtLeast(0f)
            sum += (before + deep) / 2 * (edgeX[i] - edgeX[(j - 1) % ProfileBins])
            before = deep
        }
        // The outline goes around to the right along the top. Under the shape there's nothing to hold water.
        return sum.coerceAtLeast(0f)
    }

    private fun shed(f: Floater, n: Int) = repeat(n) {
        val dir = -Down + (random.nextFloat() - 0.5f) * 2f
        val e = f.extent(dir)
        spawn(f.x + cos(dir) * e, f.y + sin(dir) * e, f.vx * 0.4f + cos(dir) * 90 * density, f.vy * 0.4f - 40 * density * random.nextFloat(), 4f, true, f)
    }

    /** Lightning comes down right here: what's close gets thrown away from it, and everything jumps. */
    private fun strike(floaters: List<Floater>, which: Int, strength: Float) {
        for (f in floaters) {
            val x = boltAt(which, f.y / high, wide, high, density)
            val side = if (f.x >= x) 1 else -1
            val near = exp(-abs(f.x - x) / (95 * density)) * strength
            f.vx += side * near * 1_150 * density * (if (f.fast) 1.4f else 1f)
            f.vy -= near * 320 * density
            f.spin += side * near * 260
            f.hit(if (side > 0) 0f else PI.toFloat(), 0.3f * strength + 0.7f * near)
            f.charge = maxOf(f.charge, near * 1.5f).coerceAtMost(1f)
            if (f.snow > 0.1f) { shed(f, 6); f.snow *= 0.3f }
        }
        val at = boltAt(which, 1f, wide, high, density)
        if (pool.mean > 6 * density) {
            pool.splash(at / wide, 34 * density * strength, 3)
            repeat(16) { spawn(at, ground(at), (random.nextFloat() - 0.5f) * 520 * density, -(140 + 330 * random.nextFloat()) * density, 2f, false, null) }
        }
    }

    /** Fireworks went off at [at]. */
    private fun blast(floaters: List<Floater>, at: Offset) {
        for (f in floaters) {
            val dx = f.x - at.x
            val dy = f.y - at.y
            val d = hypot(dx, dy).coerceAtLeast(1f)
            val near = exp(-d / (120 * density))
            if (near < 0.03f) continue
            f.vx += dx / d * near * 520 * density
            f.vy += dy / d * near * 520 * density
            f.hit(kotlin.math.atan2(dy, dx), near)
            f.charge = maxOf(f.charge, near)
        }
    }

    private fun fall(floaters: List<Floater>, dt: Float, blow: Float) {
        for (i in 0 until most) {
            if (left[i] <= 0f) continue
            left[i] -= dt
            val g = (if (snowy[i]) 420 else 1_350) * density
            pvy[i] += g * dt
            pvx[i] += (g * pull.coerceIn(-1f, 1f) - blow * (if (snowy[i]) 2f else 0.8f)) * dt
            if (snowy[i]) { pvy[i] *= exp(-1.5f * dt); pvx[i] *= exp(-1.5f * dt) }
            px[i] += pvx[i] * dt
            py[i] += pvy[i] * dt
            if (px[i] < -20 * density || px[i] > wide + 20 * density) { left[i] = 0f; continue }
            if (pvy[i] > 0 && py[i] >= ground(px[i])) {
                left[i] = 0f
                if (!snowy[i]) pool.splash(px[i] / wide, minOf(pvy[i] * 0.0035f, 3 * density))
                continue
            }
            // One shape's water runs into the next.
            for (f in floaters) {
                if (f === from[i]) continue
                val dx = px[i] - f.x
                val dy = py[i] - f.y
                val d = hypot(dx, dy)
                if (d > f.radius || d > f.extent(kotlin.math.atan2(dy, dx))) continue
                left[i] = 0f
                if (snowy[i]) f.snow = minOf(1f, f.snow + 0.03f) else catch(f, dx, dy)
                break
            }
        }
    }

    /** A drop lands on [f], on this side of its middle. */
    private fun catch(f: Floater, dx: Float, dy: Float) {
        val turn = (kotlin.math.atan2(dy, dx) - f.facing) / (2 * PI.toFloat())
        val bin = ((turn - kotlin.math.floor(turn)) * ProfileBins).toInt()
        val k = f.grooves.indexOfFirst { bin in it[0]..it[1] || bin + ProfileBins in it[0]..it[1] }
        if (k >= 0) f.filled[k] += 9 * density * density
    }

    // Drawing.

    private val path = Path()
    private val edgeX = FloatArray(ProfileBins)
    private val edgeY = FloatArray(ProfileBins)
    private val mesh = Mesh()
    private val topX = FloatArray(pool.columns + 1)
    private val topY = FloatArray(pool.columns + 1)
    private val lowY = FloatArray(pool.columns + 1)

    /** What's in and on [f], right after it's drawn itself. [seen] is how much of it is seen. */
    internal fun DrawScope.dress(f: Floater, water: Color, snow: Color, seen: Float) {
        if (fx?.sky == Sky.Clear && fx?.light != Light.Night) {
            // Sunlight from the corner.
            val lit = (1 - hypot(f.x - size.width, f.y) / (size.width * 1.25f)).coerceIn(0f, 1f)
            if (lit > 0.02f) outline(f).let { drawPath(trace(), (if (fx?.light == Light.Golden) Color(0xFFFF9A5C) else Color(0xFFFFD25E)).copy(alpha = 0.34f * lit * seen)) }
        }
        if (f.filled.any { it > 2 * density * density }) {
            outline(f)
            for ((k, groove) in f.grooves.withIndex()) if (f.filled[k] > 2 * density * density) water(f, groove, f.filled[k], water, seen)
        }
        if (f.snow > 0.04f) {
            // Thick where it's flat, and none where it's steep.
            val half = 1.2f
            val n = 40
            val thick = minOf(f.sizePx * 0.17f, 15 * density) * f.snow
            for (i in 0..n) {
                val rel = -half + 2 * half * i / n
                val e = f.extent(-Down + rel)
                snowX[i] = f.x + sin(rel) * e
                snowY[i] = f.y - cos(rel) * e
            }
            for (i in 0..n) {
                // Between two far apart there's a gap to look over, as between ears.
                fun flat(a: Int): Float {
                    val long = hypot(snowX[a + 1] - snowX[a], snowY[a + 1] - snowY[a])
                    return if (long > f.radius * 0.17f) 0f else ((abs(snowX[a + 1] - snowX[a]) / maxOf(long, 0.01f) - 0.55f) / 0.45f).coerceAtLeast(0f)
                }
                snowHigh[i] = minOf(flat(maxOf(0, i - 1)), flat(minOf(n - 1, i))) * sin(PI.toFloat() * i / n).coerceAtLeast(0f).pow(0.5f)
            }
            path.rewind()
            path.moveTo(snowX[0], snowY[0])
            for (i in 1..n) path.lineTo(snowX[i], snowY[i] - thick * snowHigh[i])
            for (i in n downTo 0) path.lineTo(snowX[i], snowY[i] + minOf(thick, 6 * density) * snowHigh[i])
            path.close()
            drawPath(path, snow.copy(alpha = 0.95f * seen))
        }
        if (f.charge > 0.02f) {
            outline(f)
            trace()
            drawPath(path, Color(0xFFE7EDFF).copy(alpha = 0.55f * f.charge * seen))
            drawPath(path, Color(0xFFFFF3C4).copy(alpha = f.charge * seen), style = Stroke((1 + 2.5f * f.charge) * density, join = StrokeJoin.Round))
        }
    }

    private val snowX = FloatArray(41)
    private val snowY = FloatArray(41)
    private val snowHigh = FloatArray(41)

    /** [much] water in [groove], as high as it comes. */
    private fun DrawScope.water(f: Floater, groove: IntArray, much: Float, color: Color, seen: Float) {
        val rim = rims(f, groove)
        val room = area(f, rim)
        // It's on its way out.
        if (room <= 0f) return
        var bottom = rim
        for (j in rimLeft..rimRight) bottom = maxOf(bottom, depth(f, j % ProfileBins))
        // Finds the level that fits.
        var high = rim
        var low = bottom
        if (room > much) repeat(9) {
            val middle = (high + low) / 2
            if (area(f, middle) > much) high = middle else low = middle
        }
        val level = high
        if (bottom - level < 0.6f * density) return
        path.rewind()
        var started = false
        var firstX = 0f
        var firstY = 0f
        var lastX = 0f
        var lastY = 0f
        fun to(x: Float, y: Float) {
            if (started) path.lineTo(x, y) else { path.moveTo(x, y); firstX = x; firstY = y; started = true }
            lastX = x
            lastY = y
        }
        // A bit into the shape, so there's no gap.
        fun x(i: Int) = f.x + (edgeX[i] - f.x) * 0.95f
        fun y(i: Int) = f.y + (edgeY[i] - f.y) * 0.95f
        for (j in rimLeft..rimRight) {
            val i = j % ProfileBins
            val d = depth(f, i) - level
            if (j > rimLeft) {
                val p = (j - 1) % ProfileBins
                val before = depth(f, p) - level
                if ((before > 0) != (d > 0)) {
                    val k = before / (before - d)
                    val out = d > 0
                    val rimX = edgeX[p] + (edgeX[i] - edgeX[p]) * k
                    // Sideways into the shape, so the surface stays flat.
                    val into = (if (out) -1 else 1) * minOf(1.5f * density, f.sizePx * 0.012f)
                    to(rimX + into, edgeY[p] + (edgeY[i] - edgeY[p]) * k + into * f.lean)
                }
            }
            if (d > 0) to(x(i), y(i))
        }
        if (!started) return
        path.close()
        drawPath(path, color.copy(alpha = 0.82f * seen))
        drawLine(Color.White.copy(alpha = 0.55f * seen), Offset(firstX, firstY), Offset(lastX, lastY), 1.5f * density, StrokeCap.Round)
    }

    /** Finds the outline of [f], each point at its place in the profile. */
    private fun outline(f: Floater) {
        // The same as asking [Floater.extent] everywhere, without working out all the angles.
        val turnC = cos(f.facing)
        val turnS = sin(f.facing)
        val hitC = cos(f.squashDir)
        val hitS = sin(f.squashDir)
        val along = 1f - f.squash * f.jellyAmt
        val across = 1f + f.squash * f.jellyAmt
        for (i in 0 until ProfileBins) {
            val c = Around[2 * i] * turnC - Around[2 * i + 1] * turnS
            val s = Around[2 * i + 1] * turnC + Around[2 * i] * turnS
            val a = (c * hitC + s * hitS) * along
            val b = (s * hitC - c * hitS) * across
            val e = f.profile[i] * f.sizePx * sqrt(a * a + b * b)
            edgeX[i] = f.x + c * e
            edgeY[i] = f.y + s * e
        }
    }

    /** The last [outline] as a path. */
    private fun trace(): Path {
        path.rewind()
        for (i in 0 until ProfileBins) if (i == 0) path.moveTo(edgeX[i], edgeY[i]) else path.lineTo(edgeX[i], edgeY[i])
        path.close()
        return path
    }

    /** What's falling, and what's on the ground. */
    internal fun DrawScope.inFront(water: Color, snow: Color) {
        val canvas = drawContext.canvas.nativeCanvas
        // Drawn as long as they're fast, so a row of them is a stream.
        val color = water.copy(alpha = 0.8f).toArgb()
        for (i in 0 until most) if (left[i] > 0f) {
            if (snowy[i]) drawCircle(snow.copy(alpha = 0.95f), 3 * density, Offset(px[i], py[i]))
            else mesh.line(canvas, px[i], py[i], px[i] - pvx[i] * 0.026f, py[i] - pvy[i] * 0.026f - 0.1f, 2.8f * density, color)
        }
        if (!pool.empty) {
            val t = seconds.floatValue
            val count = pool.columns + 1
            fun find(more: Float, wave: Float, snowOnly: Boolean) {
                for (i in 0 until count) {
                    val at = i / pool.columns.toFloat()
                    val deep = if (snowOnly) pool.snowAt(at) else pool.height(at)
                    topX[i] = at * size.width
                    topY[i] = size.height - deep - (more + sin(t * 1.4f + i * 0.42f + wave) * 2.2f * density) * (deep / (12 * density)).coerceIn(0f, 1f)
                    lowY[i] = size.height + 1
                }
            }
            if (pool.snow.any { it > 0.5f }) {
                find(0f, 0f, true)
                mesh.surface(canvas, count, topX, topY, lowY, snow.copy(alpha = 0.9f).toArgb())
            }
            if (pool.mean > 0.5f) {
                find(5 * density, 2f, false)
                mesh.surface(canvas, count, topX, topY, lowY, water.copy(alpha = 0.22f).toArgb())
                find(0f, 0f, false)
                mesh.surface(canvas, count, topX, topY, lowY, water.copy(alpha = 0.40f).toArgb())
                for (i in 0 until count) { topY[i] -= 0.9f * density; lowY[i] = topY[i] + 1.8f * density }
                mesh.surface(canvas, count, topX, topY, lowY, Color.White.copy(alpha = 0.45f * (pool.mean / (10 * density)).coerceAtMost(1f)).toArgb())
            }
        }
        mesh.draw(canvas)
    }

    private companion object {
        const val Down = (PI / 2).toFloat()
        /** Which way each part of a profile is: its cosine and its sine. */
        val Around = FloatArray(2 * ProfileBins) { val dir = (it / 2 + 0.5f) * 2 * PI.toFloat() / ProfileBins; if (it % 2 == 0) cos(dir) else sin(dir) }
    }
}
