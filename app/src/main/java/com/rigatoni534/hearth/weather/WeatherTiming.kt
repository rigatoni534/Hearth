package com.rigatoni534.hearth.weather

import androidx.compose.ui.graphics.Path
import kotlin.math.floor

/*
 * When drops land and lightning strikes. What's seen, felt and heard all goes by this.
 */

/** How often drop [i] has landed at [t] seconds. It lands whenever this reaches the next whole number. */
internal fun landings(i: Int, t: Float) = t * (1.6f + chance(i, 5)) + chance(i, 6)

/** How hard a drop landed after [from] and up to [to], or 0. Only some of them count, more the harder it rains. */
internal fun dropBetween(sky: Sky, from: Float, to: Float): Float {
    val (drops, share) = when (sky) {
        Sky.Drizzle -> 3 to 0.25f
        Sky.Rain -> 4 to 0.45f
        Sky.Downpour -> 5 to 0.65f
        Sky.Thunder -> 5 to 0.5f
        Sky.Sleet -> 3 to 0.35f
        else -> return 0f
    }
    var hardest = 0f
    for (i in 0 until drops) {
        val which = landings(i, to).toInt()
        if (which == landings(i, from).toInt() || chance(i + 57 * which, 9) >= share) continue
        hardest = maxOf(hardest, 0.2f + 0.8f * chance(i + 57 * which, 10))
    }
    return hardest
}

private const val Every = 5.5f

/** Which lightning it is at [t] seconds, that last came or is about to. */
internal fun strikeNear(t: Float) = floor(t / Every).toInt()

/** When it strikes: now and then, never quickly after each other. */
internal fun strikeTime(which: Int) = which * Every + chance(which, 21) * 2.5f

/** How close lightning struck after [from] and up to [to], where 1 is right here, or 0 when there was none. */
internal fun strikeBetween(from: Float, to: Float): Float {
    val which = strikeNear(to)
    val at = strikeTime(which)
    return if (at > from && at <= to) 0.55f + 0.45f * chance(which, 26) else 0f
}

private const val BoltSteps = 16

/** How far sideways lightning goes: the whole width of a phone, but on a wide screen no more than goes with how [high] it is. */
private fun boltSpan(wide: Float, high: Float) = minOf(wide, high * 0.62f)

/** Where lightning [which] is at step [i] of [BoltSteps] on its way down a whole homescreen that's [wide] and [high]. */
private fun boltStep(which: Int, i: Int, wide: Float, high: Float, unit: Float): Float {
    val from = 0.2f + 0.6f * chance(which, 22)
    val lean = (chance(which, 24) - 0.5f) * 0.55f * i / BoltSteps
    val jag = if (i == 0) 0f else (chance(which * 17 + i, 23) - 0.5f) * minOf(58 * unit, high / BoltSteps * 1.2f)
    return (from * wide + lean * boltSpan(wide, high) + jag).coerceIn(wide * 0.04f, wide * 0.96f)
}

/** Where it is [down] the homescreen, from 0 at the top to 1 on the ground. */
internal fun boltAt(which: Int, down: Float, wide: Float, high: Float, unit: Float): Float {
    val at = down.coerceIn(0f, 1f) * BoltSteps
    val i = at.toInt().coerceAtMost(BoltSteps - 1)
    val a = boltStep(which, i, wide, high, unit)
    return a + (boltStep(which, i + 1, wide, high, unit) - a) * (at - i)
}

/** The whole lightning, from the sky to the [ground], with arms that reach for both sides. */
internal fun boltPath(which: Int, wide: Float, high: Float, ground: Float, unit: Float, main: Path, arms: Path) {
    main.moveTo(boltStep(which, 0, wide, high, unit), -4 * unit)
    for (i in 1..BoltSteps) main.lineTo(boltStep(which, i, wide, high, unit), ground * i / BoltSteps)
    val first = if (chance(which, 27) > 0.5f) 1 else 0
    for ((n, i) in intArrayOf(2, 4, 6, 9, 11, 13).withIndex()) {
        val right = (n + first) % 2 == 0
        var x = boltStep(which, i, wide, high, unit)
        var y = ground * i / BoltSteps
        // The upper ones go all the way.
        val reach = minOf(if (right) wide - x else x, high * 0.45f) * (1.1f - 0.11f * n) * (0.75f + 0.25f * chance(which * 5 + n, 28))
        val steps = 7
        arms.moveTo(x, y)
        for (k in 1..steps) {
            x += (if (right) 1 else -1) * reach / steps * (0.6f + 0.8f * chance(which * 41 + n * 9 + k, 29))
            y += ground * 0.021f * (0.2f + 1.9f * chance(which * 43 + n * 9 + k, 30))
            arms.lineTo(x, y)
            if (k == 3) {
                arms.lineTo(x + (if (right) 12 else -12) * unit, y + 40 * unit)
                arms.moveTo(x, y)
            }
        }
    }
}
