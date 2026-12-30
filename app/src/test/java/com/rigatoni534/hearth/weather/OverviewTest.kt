package com.rigatoni534.hearth.weather

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class OverviewTest {
    private val day = LocalDate.of(2026, 12, 29)
    private fun at(hour: Int, ahead: Long = 0) = LocalDateTime.of(day.plusDays(ahead), java.time.LocalTime.of(hour, 0)).toEpochSecond(ZoneOffset.UTC)

    /** Dry and the same all the time, except for what a test changes. */
    private fun weather(
        hour: Int = 9, now: Sky = Sky.FewClouds, temp: Double = 10.0,
        tomorrow: Double = 12.0, yesterday: Double = 12.0, quarters: (Int) -> Sky = { now }, sky: (Int) -> Sky = { now },
    ): Weather {
        val time = at(hour)
        return Weather(
            Place("Test", 50.0, 0.0), ZoneOffset.UTC, time,
            Weather.Now(time, temp, temp, 50, now, hour in 8..16, 5.0, 10.0, 0.0),
            (0 until 16).map { i -> quarters(i).let { Weather.Quarter(time + i * 900, if (it.wet) 0.5 else 0.0, it) } },
            // i is how many hours from now.
            (-24..72).map { i -> sky(i).let { Weather.Hour(time + i * 3600, temp, temp, 50, it, if (it.wet) 90 else 0, if (it.wet) 1.0 else 0.0, 5.0, 10.0, 0.0, true) } },
            listOf(-1L to yesterday, 0L to 12.0, 1L to tomorrow, 2L to 12.0).map { (d, high) -> Weather.Day(day.plusDays(d), now, high, 5.0, at(8, d), at(16, d), 1.0, 0, 0.0) },
        )
    }

    private fun says(what: String, w: Weather, hour: Int = 9) = assertEquals(what, w.overview(at(hour)))

    @Test
    fun whatStarts() {
        says("Snow to begin soon", weather(now = Sky.Cloudy, quarters = { if (it >= 2) Sky.Snow else Sky.Cloudy }, sky = { if (it >= 1) Sky.Snow else Sky.Cloudy }))
        says("Rain around 2 PM", weather(sky = { if (it >= 5) Sky.Rain else Sky.FewClouds }))
        says("Storms around noon", weather(sky = { if (it == 3) Sky.Thunder else Sky.FewClouds }))
        says("Rain tomorrow morning", weather(hour = 15, sky = { if (it in 18..20) Sky.Rain else Sky.FewClouds }), 15)
    }

    @Test
    fun whatStops() {
        says("Rain to end soon", weather(now = Sky.Rain, quarters = { if (it < 2) Sky.Rain else Sky.Cloudy }, sky = { if (it < 1) Sky.Rain else Sky.Cloudy }))
        says("Rain until 1 PM", weather(now = Sky.Rain, sky = { if (it < 4) Sky.Rain else Sky.Cloudy }))
        says("Snow into tomorrow", weather(now = Sky.Snow, sky = { if (it < 20) Sky.Snow else Sky.Cloudy }))
        says("Snow to get heavier", weather(now = Sky.Snow, sky = { if (it in 2..6) Sky.Blizzard else if (it < 8) Sky.Snow else Sky.Cloudy }))
        says("Light rain to end soon", weather(now = Sky.Drizzle, quarters = { if (it < 2) Sky.Drizzle else Sky.Cloudy }, sky = { if (it < 1) Sky.Drizzle else Sky.Cloudy }))
        says("Storms until midnight", weather(hour = 19, now = Sky.Thunder, sky = { if (it < 5) Sky.Thunder else Sky.Cloudy }), 19)
        says("Rain has moved out", weather(sky = { if (it in -4..-1) Sky.Rain else Sky.FewClouds }))
    }

    @Test
    fun howWarm() {
        says("Temps to rise tomorrow", weather(hour = 15, tomorrow = 17.0), 15)
        says("Much colder tomorrow", weather(hour = 15, tomorrow = 2.0), 15)
        says("Warmer than yesterday", weather(yesterday = 7.0))
        says("Sunny the rest of the day", weather(now = Sky.Clear))
    }

    @Test
    fun seasons() {
        assertEquals(Season.Winter, Season.at(day, 50.0))
        assertEquals(Season.Summer, Season.at(day, -33.0))
        assertEquals(Season.Summer, Season.at(day, 1.3))
        assertEquals(Season.Spring, Season.at(LocalDate.of(2026, 10, 1), -33.0))
    }
}
