package com.rigatoni534.hearth

import com.rigatoni534.hearth.shapes.Pool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PoolTest {
    private fun Pool.run(seconds: Float, pull: Float) = repeat((seconds * 120).toInt()) { step(1 / 120f, 1_080f, 4_000f, pull) }

    @Test
    fun waterStaysAsMuch() {
        val pool = Pool().apply { rain(200f) }
        for (pull in listOf(0.5f, -1.1f, 0f)) {
            pool.run(2f, pull)
            pool.splash(0.5f, 60f, 3)
            pool.splash(0f, 60f, 3)
            pool.shove(900f)
        }
        assertEquals(200f, pool.mean, 0.5f)
        assertTrue(pool.water.all { it >= 0f && it.isFinite() })
    }

    @Test
    fun leansAndSwishesBack() {
        val pool = Pool().apply { rain(200f) }
        pool.run(6f, 0.3f)
        assertTrue(pool.height(0.95f) - pool.height(0.05f) > 200f)
        // Let go, it goes past the middle before it's calm.
        var past = false
        repeat(80) {
            pool.run(0.1f, 0f)
            if (pool.height(0.05f) - pool.height(0.95f) > 30f) past = true
        }
        assertTrue(past)
        assertTrue(kotlin.math.abs(pool.height(0.05f) - pool.height(0.95f)) < 25f)
    }
}
