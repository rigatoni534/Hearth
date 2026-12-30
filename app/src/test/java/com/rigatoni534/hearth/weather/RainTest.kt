package com.rigatoni534.hearth.weather

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RainTest {
    /** Ten minutes of frames. */
    private fun frames(each: (Float, Float) -> Unit) {
        for (i in 0 until 36_000) each(40 + i / 60f, 40 + (i + 1) / 60f)
    }

    private fun dropsInASecond(sky: Sky): Float {
        var n = 0
        frames { a, b -> if (dropBetween(sky, a, b) > 0f) n++ }
        return n / 600f
    }

    @Test
    fun harderRainTapsMore() {
        val all = listOf(Sky.Drizzle, Sky.Rain, Sky.Downpour).map(::dropsInASecond)
        println("Drops in a second: $all")
        assertTrue(all[0] in 0.8f..2.5f && all[1] in 2.5f..5f && all[2] in 5f..9f)
        assertEquals(0f, dropsInASecond(Sky.Snow), 0f)
        assertEquals(0f, dropsInASecond(Sky.Clear), 0f)
    }

    @Test
    fun everyLightningThundersOnce() {
        val at = mutableListOf<Float>()
        frames { a, b -> if (strikeBetween(a, b) > 0f) at += b }
        assertTrue(at.size in 108..110)
        assertTrue(at.zipWithNext { a, b -> b - a }.min() > 2.9f)
    }

    @Test
    fun rainLoopsWithoutASeam() {
        for (sky in listOf(Sky.Drizzle, Sky.Rain, Sky.Downpour, Sky.Sleet, Sky.Thunder)) {
            val rain = rainSound(sky)
            val steps = rain.toList().zipWithNext { a, b -> abs(a - b) }.sorted()
            assertTrue(abs(rain.first() - rain.last()) <= steps[steps.size * 999 / 1000])
            assertTrue(rain.maxOf { abs(it.toInt()) } < 32_000)
        }
    }

    @Test
    fun thunderFadesOut() {
        for (sound in thunderSounds) {
            assertTrue(sound.maxOf { abs(it.toInt()) } in 20_000..30_000)
            assertTrue(sound.takeLast(200).all { abs(it.toInt()) < 600 })
        }
    }
}
