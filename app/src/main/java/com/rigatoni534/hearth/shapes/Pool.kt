package com.rigatoni534.hearth.shapes

import kotlin.math.abs
import kotlin.math.exp

/**
 * The water and the snow on the ground, in columns next to each other. Water flows to where it's lower,
 * and doesn't stop right away, so it swishes. All in pixels.
 */
class Pool(val columns: Int = 48) {
    val water = FloatArray(columns)
    val snow = FloatArray(columns)
    /** How fast it's going to the right between column i - 1 and i. */
    private val flow = FloatArray(columns + 1)

    val mean get() = water.sum() / columns
    val empty get() = water.all { it < 0.5f } && snow.all { it < 0.5f }

    /** How high it comes at [at], from 0 on the left to 1 on the right. */
    fun height(at: Float): Float = between(at) { water[it] + snow[it] }
    fun snowAt(at: Float): Float = between(at) { snow[it] }

    private inline fun between(at: Float, of: (Int) -> Float): Float {
        val x = (at * columns - 0.5f).coerceIn(0f, columns - 1f)
        val i = x.toInt().coerceAtMost(columns - 2)
        return of(i) + (of(i + 1) - of(i)) * (x - i)
    }

    /** Adds this much everywhere, or takes it away. */
    fun rain(amount: Float) {
        for (i in water.indices) water[i] = (water[i] + amount).coerceAtLeast(0f)
    }

    fun snow(amount: Float, most: Float) {
        // Never flat: it lies in soft hills.
        for (i in snow.indices) {
            val hill = 0.72f + 0.28f * kotlin.math.sin(i * 0.31f + 1.2f) * kotlin.math.cos(i * 0.13f)
            if (amount < 0 || snow[i] < most * hill) snow[i] = (snow[i] + amount * hill).coerceAtLeast(0f)
        }
    }

    /** Something falls in at [at]: the water makes way, and comes back as waves. */
    fun splash(at: Float, much: Float, wide: Int = 1) {
        val middle = (at * columns).toInt()
        if (middle !in 0 until columns) return
        for (d in -wide..wide) {
            val i = middle + d
            if (i !in 0 until columns) continue
            val take = minOf(water[i] * 0.5f, much * (1 - abs(d) / (wide + 1f)))
            water[i] -= take
            // It doesn't get lost.
            val left = middle - wide - 1
            val right = middle + wide + 1
            when {
                left < 0 -> water[minOf(right, columns - 1)] += take
                right >= columns -> water[left] += take
                else -> { water[left] += take / 2; water[right] += take / 2 }
            }
        }
    }

    /** Gives everything a push to the right, or to the left. */
    fun shove(speed: Float) {
        for (i in 1 until columns) flow[i] += speed
    }

    fun flowAt(at: Float) = flow[(at * columns).toInt().coerceIn(1, columns - 1)]

    /** [gravity] pulls down, and [pull] times that to the right. */
    fun step(dt: Float, width: Float, gravity: Float, pull: Float) {
        val dx = width / columns
        val most = 0.4f * dx / dt
        val calm = exp(-0.75f * dt)
        for (i in 1 until columns) {
            val slope = (water[i] + snow[i] - water[i - 1] - snow[i - 1]) / dx
            flow[i] = ((flow[i] + gravity * (pull - slope) * dt) * calm).coerceIn(-most, most)
        }
        for (i in 1 until columns) {
            val from = if (flow[i] > 0) i - 1 else i
            if (water[from] < 0.3f) { flow[i] = 0f; continue }
            val gone = (flow[i] * water[from] * dt / dx).coerceIn(-water[from] * 0.45f, water[from] * 0.45f)
            water[i - 1] -= gone
            water[i] += gone
        }
        // Takes the edge off the smallest waves.
        var before = water[0]
        for (i in 1 until columns) {
            val swap = (before - water[i]) * 0.03f
            before = water[i]
            water[i - 1] -= swap
            water[i] += swap
        }
    }
}
