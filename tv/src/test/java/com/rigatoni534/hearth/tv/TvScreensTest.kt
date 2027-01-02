package com.rigatoni534.hearth.tv

import android.app.role.RoleManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.rigatoni534.hearth.HearthApp
import com.rigatoni534.hearth.apps.IconForm
import com.rigatoni534.hearth.theme.HearthTheme
import com.rigatoni534.hearth.together.LyricLine
import com.rigatoni534.hearth.together.PlayerLink
import com.rigatoni534.hearth.together.Players
import com.rigatoni534.hearth.wallpaper.Back
import com.rigatoni534.hearth.wallpaper.Drawn
import com.rigatoni534.hearth.wallpaper.NaturePhoto
import com.rigatoni534.hearth.weather.Air
import com.rigatoni534.hearth.weather.Alert
import com.rigatoni534.hearth.weather.Place
import com.rigatoni534.hearth.weather.Sky
import com.rigatoni534.hearth.weather.Weather
import com.rigatoni534.hearth.weather.WeatherPlace
import com.rigatoni534.hearth.weather.rememberSeconds
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** The TV's real screens, with pretend apps and weather, gone through with the remote's buttons. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w960dp-h540dp-large-long-land-television-notnight-xhdpi")
class TvScreensTest {
    @get:Rule val rule = createEmptyComposeRule()
    private var presses by mutableIntStateOf(0)
    private val app get() = RuntimeEnvironment.getApplication() as HearthApp
    private val tv get() = TvState.of(app)
    private val here = WeatherPlace.At(Place("Springfield, Illinois", 40.0, -89.0))
    private val there = WeatherPlace.At(Place("Northville, Michigan", 42.4, -83.5))

    @Before fun fresh() {
        for (one in listOf(TvState::class.java, MenuSounds::class.java)) one.getDeclaredField("one").apply { isAccessible = true }.set(null, null)
    }

    private fun put(of: Any, name: String, value: Any?) =
        of.javaClass.declaredMethods.first { it.name.substringBefore('-') == "set$name" && it.parameterCount == 1 }.let { it.isAccessible = true; it.invoke(of, value) }

    private fun go(ms: Long = 900) {
        rule.mainClock.advanceTimeBy(ms)
        ShadowLooper.idleMainLooper()
        rule.mainClock.advanceTimeBy(50)
    }

    /** The one in front: what opens is a window of its own. */
    private fun front(): SemanticsNodeInteraction {
        val windows = rule.onAllNodes(isDialog())
        val nodes = windows.fetchSemanticsNodes()
        return if (nodes.isEmpty()) rule.onAllNodes(isRoot())[0] else windows[nodes.indexOf(nodes.maxBy { it.id })]
    }

    private fun save(name: String) {
        val folder = File(System.getProperty("screens") ?: return).apply { mkdirs() }
        File(folder, "tv-$name.png").outputStream().use { front().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun press(keys: List<Key>) {
        for (key in keys) {
            front().performKeyInput { pressKey(key) }
            go(400)
        }
    }

    private fun ok(text: String) {
        rule.onAllNodesWithText(text)[0].performSemanticsAction(SemanticsActions.OnClick)
        go(900)
    }

    private fun show(content: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        ActivityScenario.launch(ComponentActivity::class.java).onActivity { a -> a.setContent { HearthTheme(dark = true) { Dark(content) } } }
        go()
        Thread.sleep(300)
        go()
    }

    private fun home() {
        Shadows.shadowOf(app.getSystemService(RoleManager::class.java)).addHeldRole("android.app.role.HOME")
        app.prefs.updatesAlone = false
        app.prefs.weatherPlaces = listOf(here, there)
        app.prefs.weatherPlace = here
        show {
            val scope = rememberCoroutineScope()
            TvHome(remember { Players(app, scope) }, presses)
        }
        val names = listOf("YouTube", "Netflix", "PastaPlayer", "Prime Video", "Disney+", "Spotify", "Plex", "Twitch", "VLC", "Tubi", "Play Store", "Steam Link", "Roblox", "Photos", "News", "Kodi", "Max", "Hulu", "Peacock", "Files")
        put(tv, "Favorites", (0..7).map { "p.$it" })
        put(tv, "Apps", names.mapIndexed { i, name -> TvApp("p.$i", name, Intent(), if (i % 5 == 4) null else picture(name, i, 320, 180).asImageBitmap(), picture(name.take(1), i, 192, 192).asImageBitmap(), IconForm.Sharp, 0f, 0) })
        weather()
        go(1500)
    }

    private fun weather() {
        for ((place, sky) in listOf(here to Sky.Rain, there to Sky.Snow)) put(app.weather.of(place), "Weather", fakeWeather(place.place, sky))
        put(app.weather, "Time", LocalDateTime.of(2026, 12, 29, 15, 0).toEpochSecond(ZoneOffset.UTC))
    }

    private fun picture(name: String, i: Int, w: Int, h: Int): Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER; textSize = if (w == h) 110f else 48f; isFakeBoldText = true }
        Canvas(this).run {
            drawColor(Color.HSVToColor(floatArrayOf(i * 47f % 360, 0.75f, 0.7f)))
            drawText(name, w / 2f, h / 2f + paint.textSize * 0.35f, paint)
        }
    }

    private fun fakeWeather(place: Place, sky: Sky): Weather {
        val date = LocalDate.of(2026, 12, 29)
        fun at(h: Int, d: Long = 0) = LocalDateTime.of(date.plusDays(d), LocalTime.of(h, 0)).toEpochSecond(ZoneOffset.UTC)
        val t = at(15)
        val order = listOf(sky, sky, Sky.FewClouds, Sky.Clear, Sky.Rain, Sky.Thunder, Sky.Snow, Sky.Cloudy)
        return Weather(
            place, ZoneOffset.UTC, t, Weather.Now(t, 8.0, 6.0, 60, sky, true, 10.0, 16.0, 1.0),
            (0 until 16).map { Weather.Quarter(t + it * 900, 1.0 + it % 4, sky) },
            (-24..72).map { i ->
                val s = if (i < 5) sky else order[(i / 3 + 8) % 8]
                Weather.Hour(t + i * 3600, 8.0 + i % 7, 8.0, 60, s, if (s.wet) 80 else 5, if (s.wet) 1.0 else 0.0, 10.0, 16.0, 0.0, ((15 + i + 48) % 24) in 6..18)
            },
            (-1L..8L).map { d -> Weather.Day(date.plusDays(d), order[(d + 8).toInt() % 8], 11.0 + d % 3, 2.0 + d % 4, at(6, d), at(19, d), 6.0, if (d % 2 == 0L) 40 else 5, 1.0) },
            air = Air(42, true, 8.0, 14.0, 60.0, 9.0, emptyList()),
            alerts = if (place == here.place) listOf(Alert("1", "Winter Weather Advisory", "Heavy rain can cause flooding.", "Stay away from creeks.", "NWS Lincoln", false, t + 9 * 3600)) else emptyList(),
        )
    }

    @Test fun homescreen() {
        home()
        save("home")
        tv.brand = Brand.Hearth
        tv.square = true
        press(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionRight))
        save("home-hearth-icons")
        tv.brand = Brand.Own
        tv.brandName = "Living room"
        tv.showWidgets = false
        app.prefs.back = Back.Photo(NaturePhoto.Mountains[0])
        go(900)
        Thread.sleep(500)
        go(1500)
        save("home-own-photo")
        app.prefs.back = Back.Art(Drawn.Hills)
        tv.showWidgets = true
        go(1500)
        save("home-art")
    }

    @Test fun apps() {
        home()
        ok("Apps")
        save("apps")
        tv.square = true
        go(900)
        press(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionRight))
        save("apps-icons")
    }

    @Test fun settings() {
        home()
        ok("More")
        for (part in listOf("Homescreen", "Look", "Widgets", "Weather", "Screensaver")) {
            ok(part)
            save("more-$part")
        }
        ok("Homescreen")
        ok("Hearth")
        assertEquals(Brand.Hearth, tv.brand)
        ok("Icons")
        assertTrue(tv.square)
        ok("Wood")
        assertEquals(MenuSound.Wood, tv.sounds)
        rule.onNodeWithText("Wood").performSemanticsAction(SemanticsActions.RequestFocus)
        go(900)
        save("more-Homescreen-down")
        ok("Widgets")
        ok("Show widgets")
        assertFalse(tv.showWidgets)
        ok("Look")
        ok("Wallpaper")
        Thread.sleep(800)
        go(900)
        save("wallpapers")
        press(listOf(Key.DirectionDown, Key.DirectionDown))
        Thread.sleep(500)
        go(900)
        save("wallpapers-down")
    }

    @Test fun forecast() {
        app.prefs.weatherPlaces = listOf(here, there)
        app.prefs.weatherPlace = here
        weather()
        show { Box(Modifier.fillMaxSize()) { TvWeather(rememberSeconds(true)) { } } }
        weather()
        go(900)
        save("weather")
        press(listOf(Key.DirectionRight))
        save("weather-next")
        press(listOf(Key.DirectionDown))
        save("weather-down-1")
        press(listOf(Key.DirectionDown))
        save("weather-down-2")
        press(listOf(Key.DirectionLeft))
        save("weather-day")
        repeat(14) { press(listOf(Key.DirectionDown)) }
        save("weather-down-end")
        ok("Places")
        save("places")
        rule.onAllNodesWithText("Northville").let { it[it.fetchSemanticsNodes().lastIndex] }.performSemanticsAction(SemanticsActions.OnClick)
        go(400)
        assertEquals(there, app.prefs.weatherPlace)
    }

    @Test fun player() {
        val link = PlayerLink(app, CoroutineScope(Dispatchers.Main), "p.pasta")
        put(link, "Song", PlayerLink.Song("1", "A Song With a Long Name", "Somebody", 200_000))
        put(link, "Playing", true)
        put(link, "Cover", picture("♪", 5, 400, 400))
        put(link, "Lyrics", LyricLine.Synced(1, "And this is the line that's being sung", "With the next one under it"))
        show {
            Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).padding(24.dp), Arrangement.spacedBy(24.dp)) {
                PlayerCard(link, Modifier.width(510.dp).fillMaxHeight(0.55f))
                PlayerCard(link, Modifier.width(320.dp).fillMaxHeight(0.55f))
            }
        }
        save("player")
    }

    @Test fun sounds() {
        for (sound in MenuSound.entries) for (what in Heard.entries) {
            val made = menuSound(sound, what)
            if (sound == MenuSound.Off || sound == MenuSound.System) { assertEquals(0, made.size); continue }
            val most = made.maxOf { abs(it.toInt()) }
            assertTrue("$sound $what is $most loud", most in 1500..30_000)
            // It starts and ends at nothing, or it crackles.
            assertTrue("$sound $what", abs(made.first().toInt()) < 400 && abs(made.last().toInt()) < 100)
            assertTrue("$sound $what is too long", made.size < 44_100)
        }
    }

    @Test fun fromPhone() {
        var got: ByteArray? = null
        val drop = PictureDrop(512, clear = true) { got = it }
        val address = drop.open(InetAddress.getByName("127.0.0.1"))!!
        fun ask(to: String, body: ByteArray? = null): Pair<Int, String> {
            val c = URL(to).openConnection() as HttpURLConnection
            if (body != null) {
                c.requestMethod = "POST"
                c.doOutput = true
                c.outputStream.use { it.write(body) }
            }
            return c.responseCode to (if (c.responseCode < 400) c.inputStream else c.errorStream).bufferedReader().readText()
        }
        ask(address).let { (code, page) -> assertEquals(200, code); assertTrue(page, "A picture for your TV" in page && "512" in page) }
        // Without the code there's nothing here.
        assertEquals(404, ask(address.substringBeforeLast('/') + "/").first)
        assertEquals(404, ask(address.substringBeforeLast('/') + "/abcdefgh", byteArrayOf(1)).first)
        assertEquals(415, ask(address, "no picture".toByteArray()).first)
        assertEquals(null, got)
        val picture = ByteArrayOutputStream().also { picture("H", 1, 64, 64).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        assertEquals(200, ask(address, picture).first)
        assertEquals(64, BitmapFactory.decodeByteArray(got!!, 0, got!!.size).width)
        drop.close()
        // Nothing gets in anymore, whatever the system still does with the connection.
        got = null
        repeat(3) { assertTrue(runCatching { ask(address, picture) }.isFailure) }
        assertEquals(null, got)
    }

    @Test fun codeToScan() {
        val text = "http://192.168.100.100:45678/abcdefgh"
        show { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).padding(40.dp)) { Code(text, Modifier.size(220.dp)) } }
        save("code")
        val shot = front().captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        val pixels = IntArray(shot.width * shot.height).also { shot.getPixels(it, 0, shot.width, 0, 0, shot.width, shot.height) }
        assertEquals(text, QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(shot.width, shot.height, pixels)))).text)
    }
}
