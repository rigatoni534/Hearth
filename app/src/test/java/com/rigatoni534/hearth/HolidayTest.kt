package com.rigatoni534.hearth

import com.rigatoni534.hearth.seasons.Holiday
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class HolidayTest {
    private fun on(date: String, country: String = "US") = Holiday.on(LocalDate.parse(date), country)

    @Test
    fun easterMoves() {
        assertEquals(LocalDate.of(2025, 4, 20), Holiday.easter(2025))
        assertEquals(LocalDate.of(2026, 4, 5), Holiday.easter(2026))
        assertEquals(LocalDate.of(2027, 3, 28), Holiday.easter(2027))
        assertEquals(LocalDate.of(2038, 4, 25), Holiday.easter(2038))
    }

    @Test
    fun eachOnItsDay() {
        assertEquals(Holiday.Christmas, on("2026-12-29"))
        assertEquals(Holiday.NewYear, on("2026-12-31"))
        assertEquals(Holiday.NewYear, on("2027-01-01"))
        assertEquals(null, on("2027-01-03"))
        assertEquals(Holiday.Valentines, on("2027-02-14"))
        assertEquals(Holiday.StPatricks, on("2027-03-17"))
        assertEquals(Holiday.Easter, on("2027-03-28"))
        assertEquals(Holiday.Independence, on("2027-07-04"))
        assertEquals(null, on("2027-07-04", "DE"))
        assertEquals(Holiday.Halloween, on("2027-10-31"))
        assertEquals(Holiday.Thanksgiving, on("2026-11-26"))
        assertEquals(null, on("2026-11-26", "FR"))
    }
}
