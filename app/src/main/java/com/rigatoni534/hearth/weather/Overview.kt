package com.rigatoni534.hearth.weather

import java.time.format.DateTimeFormatter
import java.util.Locale

/** What the thing that's falling is called in a sentence. */
private val Sky.said
    get() = when (this) {
        Sky.Thunder -> "Storms"
        Sky.Snow, Sky.Blizzard -> "Snow"
        Sky.Sleet -> "Sleet"
        Sky.Drizzle -> "Light rain"
        else -> "Rain"
    }

private const val Hour = 3600L
private const val Quarter = 900L

/**
 * The one thing worth knowing about the weather at [time], in a few words: what's about to change,
 * from the hours and days to come, or what's different from the ones before.
 */
fun Weather.overview(time: Long, clock24: Boolean = false): String {
    val now = at(time)
    val here = clock(time)
    val ahead = hours.filter { it.time > time }
    val next = quarters.filter { it.time + Quarter > time }.take(8)
    val style = DateTimeFormatter.ofPattern(if (clock24) "HH:mm" else "h a", Locale.US)
    fun hour(t: Long) = when (if (clock24) -1 else clock(t).hour) {
        0 -> "midnight"
        12 -> "noon"
        else -> clock(t).format(style)
    }
    val fresh = next.size >= 4

    val storm = ahead.firstOrNull { it.sky == Sky.Thunder && it.wet && it.time - time <= 4 * Hour }
    if (storm != null && now.sky != Sky.Thunder) return if (storm.time - time <= Hour) "Storms to begin soon" else "Storms around ${hour(storm.time)}"

    if (now.sky.wet) {
        val name = now.sky.said
        // Two dry ones: a gap of 15 minutes isn't the end of it.
        val dry = next.indices.firstOrNull { i -> next[i].falling < 0.05 && next.getOrNull(i + 1).let { it != null && it.falling < 0.05 } }
        if (fresh && dry != null && dry in 1..4) return "$name to end soon"
        val end = ahead.indices.firstOrNull { i -> !ahead[i].wet && ahead.getOrNull(i + 1)?.wet != true }?.let { ahead[it] }
        val heavier = ahead.take(4).firstOrNull { (it.sky == Sky.Blizzard || it.sky == Sky.Downpour) && it.wet }
        if (heavier != null && now.sky != heavier.sky && now.sky != Sky.Thunder) return "$name to get heavier"
        return when {
            end == null -> "$name for days"
            end.time - time <= Hour -> "$name to end soon"
            end.time - time <= 10 * Hour -> "$name until ${hour(end.time)}"
            clock(end.time).toLocalDate() == here.toLocalDate() || here.hour >= 18 -> if (now.day) "$name all day" else "$name all night"
            else -> "$name into tomorrow"
        }
    }

    val soon = next.take(5).firstOrNull { it.falling >= 0.1 && it.sky.wet }
    if (soon != null) return "${soon.sky.said} to begin soon"
    val start = ahead.firstOrNull { it.wet }
    if (start != null && start.time - time <= Hour) return "${start.sky.said} to begin soon"
    if (start != null && start.time - time <= 12 * Hour) return "${start.sky.said} around ${hour(start.time)}"

    val before = hours.filter { it.time <= time && time - it.time in 0..3 * Hour }.lastOrNull { it.sky.wet && it.falling >= 0.2 }
    if (before != null) return if (before.sky.snowy) "Snow has stopped" else "${before.sky.said} ${if (before.sky == Sky.Thunder) "have" else "has"} moved out"

    val today = day(time)
    val tomorrow = day(time, 1)
    val yesterday = day(time, -1)
    val windy = ahead.take(8).firstOrNull { it.gusts >= 60 }
    if (now.gusts >= 60) return "Strong winds right now"
    if (windy != null) return "Windy around ${hour(windy.time)}"
    if (now.sky == Sky.Fog) {
        val clears = ahead.firstOrNull { it.sky != Sky.Fog }
        return if (clears == null || clears.time - time > 12 * Hour) "Fog all day" else if (clears.time - time <= Hour) "Fog to lift soon" else "Fog until ${hour(clears.time)}"
    }
    if (now.temp > 1 && ahead.take(12).any { it.temp <= 0 }) return "Freezing ${if (here.hour in 4..14) "later today" else "tonight"}"

    if (start != null && tomorrow != null && clock(start.time).toLocalDate() == tomorrow.date) {
        val part = when (clock(start.time).hour) {
            in 0..11 -> " morning"
            in 12..16 -> " afternoon"
            else -> " evening"
        }
        return "${start.sky.said} tomorrow$part"
    }
    if (here.hour >= 14 && today != null && tomorrow != null) {
        val change = tomorrow.high - today.high
        when {
            change <= -8 -> return "Much colder tomorrow"
            change <= -3.5 -> return "Temps to drop tomorrow"
            change >= 8 -> return "Much warmer tomorrow"
            change >= 3.5 -> return "Temps to rise tomorrow"
        }
    } else if (today != null && yesterday != null) {
        val change = today.high - yesterday.high
        when {
            change <= -8 -> return "Much colder than yesterday"
            change <= -3.5 -> return "Colder than yesterday"
            change >= 8 -> return "Much warmer than yesterday"
            change >= 3.5 -> return "Warmer than yesterday"
        }
    }
    if (now.day && now.temp >= 32) return "Hot out there. Drink water"

    val rest = ahead.takeWhile { it.time - time <= 8 * Hour }
    val clearing = rest.firstOrNull { it.sky == Sky.Clear }
    return when (now.sky) {
        Sky.Cloudy -> if (clearing != null) "Clearing up around ${hour(clearing.time)}" else if (now.day) "Cloudy the rest of the day" else "Cloudy all night"
        else -> {
            val clouds = rest.firstOrNull { it.sky == Sky.Cloudy }
            when {
                clouds != null -> "Clouds rolling in around ${hour(clouds.time)}"
                now.day -> if (now.sky == Sky.Clear) "Sunny the rest of the day" else "Some clouds, staying dry"
                else -> if (now.sky == Sky.Clear) "Clear skies tonight" else "Dry all night"
            }
        }
    }
}
