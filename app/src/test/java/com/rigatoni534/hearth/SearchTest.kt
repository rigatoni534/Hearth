package com.rigatoni534.hearth

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.rigatoni534.hearth.search.WebEngine
import com.rigatoni534.hearth.search.alarmIn
import com.rigatoni534.hearth.search.answerTo
import com.rigatoni534.hearth.search.closeTo
import com.rigatoni534.hearth.search.rank
import com.rigatoni534.hearth.search.readSuggestions
import com.rigatoni534.hearth.search.timerIn
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** The tray's search: what it works out by itself, and how it looks. */
@Config(sdk = [35], qualifiers = PhoneSize, application = HearthApp::class)
class SearchTest : Screens("search") {
    private val noon = ZonedDateTime.of(2026, 12, 29, 12, 0, 0, 0, ZoneId.of("America/New_York"))
    private fun ask(q: String, locale: Locale = Locale.US) = answerTo(q, noon, false, locale)?.text

    @Test fun sums() {
        for ((q, a) in mapOf(
            "2+2" to "4", "12 x 8" to "96", "2+3*4" to "14", "(2+3)*4" to "20", "15% of 80" to "12", "80 + 15%" to "92", "200-10%" to "180", "2^10" to "1,024", "-3^2" to "-9",
            "sqrt(16)+1" to "5", "sqrt 81" to "9", "5!" to "120", "1,200/4" to "300", "0.1+0.2" to "0.3", "10/4" to "2.5", "2(3+4)" to "14", "sin(30)" to "0.5", "what is 7 times 6?" to "42", "1/3" to "0.3333333333", "2*pi" to "6.283185307",
        )) assertEquals(q, a, ask(q))
        assertEquals("1.234,5", ask("1.234,5 * 1", Locale.GERMANY))
        // None of these are sums.
        for (q in listOf("42", "-5", "maps", "wi-fi", "c++", "1/0", "2+", "covid-19", "(", "3d", "e-mail", "24/7 gym", "555-1234 x")) assertNull(q, ask(q))
    }

    @Test fun units() {
        for ((q, a) in mapOf("5 mi to km" to "8.047 km", "100 f to c" to "37.78 °C", "0°C in °F" to "32 °F", "2 cups to ml" to "473.18 ml", "a mile in feet" to "5,280 ft", "10 kg as lbs" to "22.05 lb", "1 GB to MB" to "1,000 MB", "3 hours in minutes" to "180 min")) assertEquals(q, a, ask(q))
        for (q in listOf("5 kg to km", "4 in 1", "5 apples to go")) assertNull(q, ask(q))
        assertEquals("2:00 AM", ask("time in tokyo"))
        assertEquals("5:00 PM", ask("London time"))
        assertNull(ask("screen time"))
    }

    @Test fun commands() {
        assertEquals(300, timerIn("timer 5 min"))
        assertEquals(5400, timerIn("1h 30m timer"))
        assertEquals(600, timerIn("timer 10"))
        assertNull(timerIn("timer"))
        assertEquals(7 to 30, alarmIn("alarm 7:30"))
        assertEquals(18 to 0, alarmIn("wake me at 6 pm"))
        assertEquals(0 to 15, alarmIn("alarm 12:15am"))
        assertNull(alarmIn("alarm 25"))
        assertTrue(closeTo("discord", "dicsord"))
        assertTrue(closeTo("spotify", "sptify"))
        assertFalse(closeTo("camera", "chrome"))
        assertEquals(0, rank("Play Store", "pl"))
        assertEquals(1, rank("Play Store", "sto"))
        assertEquals(2, rank("Play Store", "ps"))
        assertEquals(listOf("cat videos", "cat food"), readSuggestions("""["cat",["cat videos","cat food"],[],{"google:suggesttype":["QUERY"]}]"""))
    }

    @Test fun looking() {
        home()
        app.prefs.searchWeb = WebEngine.Off
        openTray()
        rule.onNode(hasSetTextAction()).performTextInput("12*8")
        go(1500)
        assertTrue(rule.onAllNodesWithText("96").fetchSemanticsNodes().isNotEmpty())
        save("sum")
        rule.onNode(hasSetTextAction()).performTextReplacement("timer 5 min")
        go(1500)
        save("timer")
        rule.onNode(hasSetTextAction()).performTextReplacement("glass")
        go(1500)
        save("settings")
        rule.onNode(hasSetTextAction()).performTextReplacement("dicsord")
        go(1500)
        save("typo")
    }
}
