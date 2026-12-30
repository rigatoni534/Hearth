package com.rigatoni534.hearth.weather

import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/*
 * Rain and thunder, made from noise. Nothing's recorded, so rain can be as hard as it's raining.
 */

internal const val RainRate = 32_000
internal const val ThunderRate = 22_050

/** Lets the low part of a sound through, up to about [hz]. */
private class Low(hz: Float, rate: Int) {
    private val a = 1 - exp(-2 * PI.toFloat() * hz / rate)
    private var y = 0f
    operator fun invoke(x: Float): Float {
        y += a * (x - y)
        return y
    }
}

// The last rain that was made: coming home shouldn't make it again.
private var made: Pair<Sky, ShortArray>? = null

/** Six seconds of [sky]'s rain, that go on from the end to the start without a seam. */
@Synchronized
internal fun rainSound(sky: Sky): ShortArray {
    made?.let { (of, sound) -> if (of == sky) return sound }
    // How loud, how much of a rush there is next to the single drops, how bright, and drops in a second.
    val (loud, rush, bright, drops) = when (sky) {
        Sky.Drizzle -> listOf(0.045f, 0.24f, 3_000f, 110f)
        Sky.Sleet -> listOf(0.055f, 0.32f, 4_200f, 160f)
        Sky.Rain -> listOf(0.08f, 0.5f, 3_300f, 260f)
        Sky.Thunder -> listOf(0.095f, 0.65f, 3_000f, 320f)
        else -> listOf(0.11f, 0.75f, 3_600f, 380f)
    }
    val random = Random(sky.ordinal * 31L + 7)
    val n = RainRate * 6
    val fade = RainRate / 2
    val noise = FloatArray(n + fade)
    val top = Low(bright, RainRate)
    val top2 = Low(bright, RainRate)
    val floor = Low(420f, RainRate)
    val body = Low(900f, RainRate)
    for (i in noise.indices) {
        val x = random.nextFloat() * 2 - 1
        val y = top2(top(x))
        noise[i] = (y - floor(y) + body(x) * 0.5f) * rush
    }
    val out = FloatArray(n) { i ->
        if (i >= fade) noise[i] else {
            val p = i / fade.toFloat() * PI.toFloat() / 2
            noise[i] * sin(p) + noise[n + i] * cos(p)
        }
    }
    // Drops that land: soft little splashes of noise, never a tone. Most are far away and tiny; the few near
    // ones are longer and duller. They swell up, as a sharp start would crackle, and go around the end too.
    repeat((drops * 6).toInt()) {
        val at = random.nextInt(n)
        val near = random.nextFloat().let { it * it * it }
        val gone = 0.009f + 0.008f * random.nextFloat() + 0.016f * near
        val high = Low(2_600 - 1_300 * near + 900 * random.nextFloat(), RainRate)
        val high2 = Low(3_000 - 1_400 * near, RainRate)
        val low = Low(420 - 220 * near, RainRate)
        val much = 0.10f + 0.22f * near
        for (k in 0 until (gone * 5.5f * RainRate).toInt()) {
            val s = k / RainRate.toFloat()
            val x = high2(high(random.nextFloat() * 2 - 1))
            out[(at + k) % n] += (x - low(x)) * (1 - exp(-s / 0.004f)) * exp(-s / gone) * much * 2.4f
        }
    }
    val by = loud / sqrt(out.fold(0f) { sum, x -> sum + x * x } / n)
    return ShortArray(n) { (tanh(out[it] * by) * 32_000).toInt().toShort() }.also { made = sky to it }
}

/** A few different ones, so it isn't the same thunder every time. */
internal val thunderSounds: List<ShortArray> by lazy { List(3, ::thunderSound) }

/** A crack and then a long roll, that phone speakers can play too: those can't go as low as the real thing. */
private fun thunderSound(which: Int): ShortArray {
    val random = Random(which * 101L + 3)
    val n = (ThunderRate * 4.4f).toInt()
    // The roll comes in waves, each later and weaker.
    val waves = List(7) { i ->
        val at = if (i == 0) 0.03f else 0.25f + i * 0.38f + random.nextFloat() * 0.3f
        Triple(at, 0.10f + 0.22f * random.nextFloat() + i * 0.03f, (0.55f + 0.45f * random.nextFloat()) * exp(-at * 0.62f))
    }
    val deep = Low(95f, ThunderRate)
    val deep2 = Low(140f, ThunderRate)
    val middle = Low(480f, ThunderRate)
    val middle2 = Low(700f, ThunderRate)
    val hiss = Low(3_800f, ThunderRate)
    val out = FloatArray(n) { i ->
        val s = i / ThunderRate.toFloat()
        val x = random.nextFloat() * 2 - 1
        var roll = 0f
        for ((at, wide, high) in waves) {
            val d = s - at
            roll += high * if (d < 0) exp(-d * d / 0.0025f) else exp(-d / (wide * 2.2f))
        }
        val far = (1 - s / 4.4f).coerceAtLeast(0f)
        // It loses its brightness as it rolls away.
        val low = deep2(deep(x)) * 9f + middle2(middle(x)) * 3.2f * far * far
        val crack = (x - hiss(x) * 0.4f) * exp(-s / 0.045f) * 0.5f + hiss(x) * exp(-s / 0.16f) * 0.8f
        (low * roll + crack * (1 - exp(-s / 0.002f))) * minOf(1f, (4.4f - s) / 0.8f)
    }
    val by = 1.7f / out.maxOf { abs(it) }
    return ShortArray(n) { (tanh(out[it] * by) * 30_000).toInt().toShort() }
}
