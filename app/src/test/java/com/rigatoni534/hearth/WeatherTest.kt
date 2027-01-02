package com.rigatoni534.hearth

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ActivityScenario
import com.rigatoni534.hearth.home.HomeItem
import com.rigatoni534.hearth.theme.HearthTheme
import com.rigatoni534.hearth.weather.Air
import com.rigatoni534.hearth.weather.Alert
import com.rigatoni534.hearth.weather.News
import com.rigatoni534.hearth.weather.Place
import com.rigatoni534.hearth.weather.Sky
import com.rigatoni534.hearth.weather.TempUnit
import com.rigatoni534.hearth.weather.Weather
import com.rigatoni534.hearth.weather.WeatherApp
import com.rigatoni534.hearth.weather.WeatherPlace
import com.rigatoni534.hearth.weather.WeatherStore
import com.rigatoni534.hearth.weather.WeatherWidgets
import com.rigatoni534.hearth.weather.moonName
import com.rigatoni534.hearth.weather.moonOn
import com.rigatoni534.hearth.weather.news
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.math.abs
import kotlinx.coroutines.Job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** The weather as an app: its pages and places, its widgets, and what it tells. */
@Config(sdk = [35], qualifiers = PhoneSize, application = HearthApp::class)
class WeatherTest : Screens("weather") {
    private val afternoon = LocalDateTime.of(2026, 12, 29, 15, 0).toEpochSecond(ZoneOffset.UTC)
    private val springfield = WeatherPlace.At(Place("Springfield, Somewhere", 40.0, 0.0))
    private val north = WeatherPlace.At(Place("Northville, Elsewhere", 64.0, 20.0))
    private val beach = WeatherPlace.At(Place("Beach, Island", 10.0, 60.0))

    /** One with everything that only the full forecast has. */
    private fun full(sky: Sky, place: Place, warmer: Double = 0.0) = fakeWeather(sky, 15).let { w ->
        w.copy(
            place = place,
            hours = w.hours.mapIndexed { i, h -> h.copy(temp = h.temp + warmer, more = Weather.More(3.0, if (h.day) 4.0 + i % 3 else 0.0, 40 + i % 50, 14_000.0, 1012.0 + i / 10.0, 200 + i)) },
            days = w.days.map { it.copy(high = it.high + warmer, low = it.low + warmer, wind = 18.0, gusts = 44.0, from = 210) },
            air = Air(64, true, 17.0, 24.0, 61.0, 9.0, listOf("Birch" to 12.0)),
            alerts = if (sky == Sky.Rain) listOf(Alert("1", "Flood Watch", "Heavy rain can flood low places.", "Stay off flooded roads.", "NWS Springfield", true, afternoon + 9 * 3600)) else emptyList(),
        )
    }

    private fun places() {
        val store = app.weather
        for ((place, weather) in listOf(springfield to full(Sky.Rain, springfield.place), north to full(Sky.Snow, north.place, -14.0), beach to full(Sky.Clear, beach.place, 18.0))) {
            store.add(place)
            val at = store.of(place)
            // Nothing's really asked for in here.
            WeatherStore.PlaceWeather::class.java.getDeclaredField("asking").apply { isAccessible = true }.set(at, Job())
            put(at, "Weather", weather)
        }
    }

    private fun open() {
        places()
        rule.mainClock.autoAdvance = false
        ActivityScenario.launch(ComponentActivity::class.java).onActivity { a -> a.setContent { HearthTheme { WeatherApp(null) {} } } }
        go()
        put(app.weather, "Time", afternoon)
        go(1500)
    }

    private fun up(part: Float = 0.6f) {
        val s = screen()
        root().performTouchInput { swipe(Offset(s.width * 0.25f, s.height * 0.85f), Offset(s.width * 0.25f, s.height * (0.85f - part)), 400) }
        go(1500)
    }

    @Test fun page() {
        open()
        save("page")
        rule.onNodeWithText("Flood Watch").performClick()
        go(1200)
        save("warning")
        rule.onNodeWithText("Flood Watch").performClick()
        go(1200)
        for (i in 1..4) {
            up()
            save("down-$i")
        }
        swipe(left = true)
        save("next")
        swipe(left = true)
        save("last")
    }

    @Test fun placeList() {
        open()
        rule.onNodeWithContentDescription("Your places").performClick()
        go(1500)
        save("places")
        rule.onNodeWithContentDescription("More about Northville").performClick()
        until("the menu") { rule.onAllNodesWithText("Show on homescreen").fetchSemanticsNodes().isNotEmpty() }
        go(600)
        rule.onNodeWithText("Show on homescreen").performClick()
        go(1200)
        assertEquals(north, app.prefs.weatherPlace)
        rule.onNodeWithContentDescription("More about Springfield").performClick()
        until("the menu") { rule.onAllNodesWithText("Remove").fetchSemanticsNodes().isNotEmpty() }
        go(600)
        rule.onNodeWithText("Remove").performClick()
        go(1200)
        assertEquals(listOf(north, beach), app.prefs.weatherPlaces)
        rule.onNodeWithText("Add a place").performClick()
        go(1500)
        save("adding")
    }

    @Config(qualifiers = TabletSize)
    @Test fun tablet() {
        open()
        save("tablet")
        up()
        save("tablet-down")
    }

    @Config(qualifiers = "w384dp-h832dp-port-notnight-xhdpi")
    @Test fun light() {
        open()
        up(0.7f)
        save("light")
    }

    @Test fun widgets() {
        places()
        home()
        put(app.weather.home, "Weather", full(Sky.Rain, springfield.place))
        fun show(vararg kinds: WeatherWidgets) {
            layout.items.filter { it.place == HomeItem.Place.Grid }.forEach { layout.remove(it.id) }
            for (kind in kinds) layout.place(layout.spotFor(layout.better(kind.key), HomeItem.Place.Grid, 0, 0)!!)
            put(app.weather, "Time", afternoon)
            go(1500)
        }
        show(WeatherWidgets.Hours, WeatherWidgets.Days)
        save("widgets")
        show(WeatherWidgets.Sun, WeatherWidgets.Places)
        save("widgets-more")
        // One that's about another place says so.
        layout.items.filter { it.place == HomeItem.Place.Grid }.forEach { layout.remove(it.id) }
        layout.place(layout.spotFor(layout.better(WeatherWidgets.Now.key).copy(label = north.encode()), HomeItem.Place.Grid, 0, 0)!!)
        go(1500)
        rule.onNode(hasText("Northville")).assertIsDisplayed()
        save("widgets-other")
    }

    @Test fun telling() {
        val all = News.Kind.entries.toSet()
        fun at(h: Int, m: Int = 0) = LocalDateTime.of(2026, 12, 29, h, m).toEpochSecond(ZoneOffset.UTC)
        val calm = full(Sky.Clear, beach.place).let { w -> w.copy(hours = w.hours.map { it.copy(sky = Sky.Clear, chance = 0, falling = 0.0, temp = 12.0) }, quarters = w.quarters.map { it.copy(falling = 0.0, sky = Sky.Clear) }, days = w.days.map { it.copy(high = 14.0, low = 8.0) }) }
        fun kinds(w: Weather, t: Long, wanted: Set<News.Kind> = all) = w.news(t, TempUnit.Celsius, true, wanted, 7 * 60).map { it.kind }
        // A nice day has nothing but the morning.
        assertEquals(emptyList<News.Kind>(), kinds(calm, at(15)))
        assertEquals(listOf(News.Kind.Morning), kinds(calm, at(7, 5)))
        assertEquals(emptyList<News.Kind>(), kinds(calm, at(6, 55)))
        assertEquals(emptyList<News.Kind>(), kinds(calm, at(18)))
        // Rain in half an hour, but not when it already rains.
        val soon = calm.copy(quarters = calm.quarters.map { if (it.time >= at(15, 30)) it.copy(falling = 0.6, sky = Sky.Rain) else it })
        val rain = soon.news(at(15), TempUnit.Celsius, true, all, 420).single()
        assertEquals("Rain in about 30 minutes", rain.title)
        assertEquals(emptyList<News.Kind>(), kinds(soon, at(15), all - News.Kind.Rain))
        assertEquals(listOf(News.Kind.Alerts), kinds(full(Sky.Rain, springfield.place), at(15)))
        // A warning that's over isn't one.
        assertTrue(News.Kind.Alerts !in kinds(full(Sky.Rain, springfield.place), afternoon + 10 * 3600))
        val cold = calm.copy(hours = calm.hours.map { if (it.time >= at(22)) it.copy(temp = -2.0) else it })
        assertEquals("Freezing tonight", cold.news(at(18), TempUnit.Celsius, true, all, 420).single().title)
        val warm = calm.copy(days = calm.days.map { if (it.date == LocalDate.of(2026, 12, 30)) it.copy(high = 24.0) else it })
        assertEquals("Much warmer tomorrow", warm.news(at(18), TempUnit.Celsius, true, all, 420).single().title)
        // What was told once has the same id a little later.
        assertEquals(rain.id, soon.news(at(15, 10), TempUnit.Celsius, true, all, 420).single().id)
    }

    @Test fun moon() {
        assertEquals("Full moon", moonName(moonOn(LocalDate.of(2026, 12, 24))))
        assertEquals("New moon", moonName(moonOn(LocalDate.of(2026, 8, 12))))
        assertTrue(abs(moonOn(LocalDate.of(2026, 12, 31)) - 0.75f) < 0.06f)
    }
}
