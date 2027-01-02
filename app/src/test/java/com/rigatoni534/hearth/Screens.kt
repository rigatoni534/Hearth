package com.rigatoni534.hearth

import android.app.role.RoleManager
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.ColorFilter
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ActivityScenario
import com.rigatoni534.hearth.apps.AppEntry
import com.rigatoni534.hearth.apps.drawn
import com.rigatoni534.hearth.apps.iconRecipe
import com.rigatoni534.hearth.home.HomeItem
import com.rigatoni534.hearth.home.HomeLayout
import com.rigatoni534.hearth.home.HomeScreen
import com.rigatoni534.hearth.home.Panel
import com.rigatoni534.hearth.theme.HearthTheme
import com.rigatoni534.hearth.together.Players
import com.rigatoni534.hearth.weather.Place
import com.rigatoni534.hearth.weather.Sky
import com.rigatoni534.hearth.weather.Weather
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

const val PhoneSize = "w384dp-h832dp-port-night-xhdpi"
const val TabletSize = "w1280dp-h800dp-xlarge-land-night-hdpi"

/** The real screens, with pretend apps and weather. [save] keeps a picture of what's on. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class Screens(private val tag: String) {
    @get:Rule val rule = createEmptyComposeRule()
    protected var panel by mutableStateOf<Panel?>(null)
    protected var presses by mutableIntStateOf(0)
    private var times by mutableIntStateOf(0)
    protected val app get() = RuntimeEnvironment.getApplication() as HearthApp
    protected val layout get() = app.layout
    protected lateinit var entries: List<AppEntry>

    /** Sets something only Hearth itself can. */
    protected fun put(of: Any, name: String, value: Any?) =
        of.javaClass.declaredMethods.first { it.name.substringBefore('-') == "set$name" && it.parameterCount == 1 }.let { it.isAccessible = true; it.invoke(of, value) }

    protected fun go(ms: Long = 900) {
        rule.mainClock.advanceTimeBy(ms)
        ShadowLooper.idleMainLooper()
        rule.mainClock.advanceTimeBy(50)
    }

    /** Which screen is touched and drawn: another one can be in front of the homescreen. */
    protected var front = 0
    protected fun root() = rule.onAllNodes(isRoot())[front]
    protected fun screen() = root().fetchSemanticsNode().size
    protected fun save(name: String) {
        val folder = File(System.getProperty("screens") ?: return).apply { mkdirs() }
        File(folder, "$tag-$name.png").outputStream().use { root().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** A question is a window of its own. */
    protected fun saveQuestion(name: String) {
        val folder = File(System.getProperty("screens") ?: return).apply { mkdirs() }
        File(folder, "$tag-$name.png").outputStream().use { rule.onNode(isDialog()).captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    protected fun keyOf(name: String) = entries.first { it.ownLabel == name }.key
    protected fun itemOf(name: String) = layout.items.firstOrNull { it.key == keyOf(name) }
    protected fun where(name: String): Offset = rule.onAllNodesWithText(name)[0].fetchSemanticsNode().boundsInRoot.center

    /** Waits for something that another thread does. */
    protected fun until(what: String, ok: () -> Boolean) {
        repeat(200) {
            if (ok()) return
            Thread.sleep(25)
            go(25)
        }
        throw AssertionError("Still not: $what")
    }

    /** Starts the homescreen over, the way it is after a restart. */
    protected fun again(ms: Long = 1500) {
        times++
        go(ms)
    }

    protected fun redraw() {
        for (one in entries.withIndex()) one.value.let { e ->
            val recipe = app.prefs.iconRecipe(app.looks.of(e.key))
            e.form = recipe.form
            drawn(app, iconOf(one.index, e.ownLabel), 120, Process.myUserHandle(), recipe).showOn(e)
        }
    }

    protected fun home() {
        Shadows.shadowOf(app.getSystemService(RoleManager::class.java)).addHeldRole("android.app.role.HOME")
        app.prefs.updatesAlone = false
        rule.mainClock.autoAdvance = false
        ActivityScenario.launch(ComponentActivity::class.java).onActivity { a ->
            a.setContent {
                val scope = rememberCoroutineScope()
                val players = remember { Players(a.applicationContext, scope) }
                HearthTheme { key(times) { HomeScreen(players, presses, panel) { panel = it } } }
            }
        }
        go()
        Thread.sleep(400)
        go()
        entries = Names.map { AppEntry(ComponentName("p.${it.lowercase().replace(" ", "")}", "a.A"), Process.myUserHandle(), 0, it, 0) }
        put(app.apps, "Apps", entries.sortedBy { it.label })
        put(app.apps, "ByKey", entries.associateBy { it.key })
        redraw()
        put(app.weather.home, "Weather", fakeWeather(Sky.Rain, 15))
        put(app.weather, "Time", LocalDateTime.of(2026, 12, 29, 15, 0).toEpochSecond(ZoneOffset.UTC))
        layout.items.toList().forEach { layout.remove(it.id) }
        layout.place(layout.spotFor(layout.better(HomeLayout.BetterWeather), HomeItem.Place.Grid, 0, 0)!!)
        for (i in 5..12) layout.place(layout.spotFor(icon(i), HomeItem.Place.Grid, (i - 5) % 4, 3 + (i - 5) / 4)!!)
        for (i in 0..4) layout.place(layout.spotFor(icon(i), HomeItem.Place.Dock, i, 0)!!)
        go(1500)
    }

    private fun icon(i: Int) = HomeItem(layout.newId(), HomeItem.Kind.App, key = entries[i].key)

    protected fun hold(at: Offset) {
        root().performTouchInput { down(at) }
        go(600)
    }

    protected fun moveTo(to: Offset, ms: Long = 300) {
        root().performTouchInput { moveTo(to) }
        go(ms)
    }

    protected fun letGo() {
        root().performTouchInput { up() }
        go(1200)
    }

    /** Holds [from], carries it to the side until the page turns [times], and lets go at [to]. */
    protected fun carry(from: Offset, right: Boolean, times: Int, to: Offset, picture: String? = null) {
        hold(from)
        moveTo(from + Offset(0f, 60f), 60)
        moveTo(Offset(if (right) screen().width - 8f else 8f, screen().height * 0.5f), 600L * times + 100)
        moveTo(to, 700)
        if (picture != null) save(picture)
        letGo()
    }

    protected fun swipe(left: Boolean) {
        val y = screen().height * 0.6f
        val w = screen().width
        root().performTouchInput { swipe(Offset(w * if (left) 0.8f else 0.2f, y), Offset(w * if (left) 0.2f else 0.8f, y), 120) }
        go(1500)
    }

    protected fun openTray() {
        val s = screen()
        root().performTouchInput { swipe(Offset(s.width * 0.5f, s.height * 0.7f), Offset(s.width * 0.5f, s.height * 0.1f), 150) }
        go(1500)
    }

    companion object {
        val Names = listOf("Phone", "Messages", "Chrome", "Camera", "Settings", "Play Store", "Photos", "Maps", "YouTube", "Gmail", "Clock", "Files", "Discord", "Spotify", "Roblox", "Calendar", "Notes", "Calculator")

        /** Some have a sign in front of a colour, some put everything in one layer, and some are old. */
        fun iconOf(i: Int, name: String): Drawable {
            val color = Color.HSVToColor(floatArrayOf(i * 47f % 360, 0.7f, 0.8f))
            val light = i % 3 == 1
            val sign = Sign(name.take(1), if (light) color else Color.WHITE)
            val under = ColorDrawable(if (light) Color.WHITE else color)
            return when (i % 4) {
                0, 1 -> AdaptiveIconDrawable(under, sign)
                2 -> AdaptiveIconDrawable(ColorDrawable(Color.TRANSPARENT), Sign(name.take(1), if (light) color else Color.WHITE, if (light) Color.WHITE else color))
                else -> Sign(name.take(1), Color.WHITE, color, round = true)
            }
        }

        private class Sign(private val letter: String, private val ink: Int, private val under: Int? = null, private val round: Boolean = false) : Drawable() {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            override fun draw(canvas: Canvas) {
                val b = bounds
                paint.color = under ?: 0
                if (under != null) if (round) canvas.drawCircle(b.exactCenterX(), b.exactCenterY(), b.width() * 0.46f, paint) else canvas.drawRect(b, paint)
                paint.color = ink
                paint.textAlign = Paint.Align.CENTER
                paint.textSize = b.width() * if (round) 0.6f else 0.42f
                canvas.drawText(letter, b.exactCenterX(), b.exactCenterY() + paint.textSize * 0.36f, paint)
            }
            override fun getIntrinsicWidth() = 192
            override fun getIntrinsicHeight() = 192
            override fun setAlpha(alpha: Int) = Unit
            override fun setColorFilter(filter: ColorFilter?) = Unit
            @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
        }

        fun fakeWeather(sky: Sky, hour: Int): Weather {
            val date = LocalDate.of(2026, 12, 29)
            fun at(h: Int, d: Long = 0) = LocalDateTime.of(date.plusDays(d), LocalTime.of(h, 0)).toEpochSecond(ZoneOffset.UTC)
            val t = at(hour)
            val wet = if (sky.wet) 1.0 else 0.0
            val order = listOf(sky, sky, Sky.FewClouds, Sky.Clear, Sky.Rain, Sky.Thunder, Sky.Snow, Sky.Cloudy)
            return Weather(
                Place("Springfield", 40.0, 0.0), ZoneOffset.UTC, t, Weather.Now(t, 8.0, 6.0, 60, sky, hour in 6..18, 10.0, 16.0, wet),
                (0 until 16).map { Weather.Quarter(t + it * 900, wet, sky) },
                (-24..72).map { i ->
                    val s = if (i < 5) sky else order[(i / 3 + 8) % 8]
                    Weather.Hour(t + i * 3600, 8.0 + i % 7, 8.0, 60, s, if (s.wet) 80 else 5, if (s.wet) 1.0 else 0.0, 10.0, 16.0, 0.0, ((hour + i + 48) % 24) in 6..18)
                },
                (-1L..6L).map { d -> Weather.Day(date.plusDays(d), order[(d + 8).toInt() % 8], 11.0 + d % 3, 2.0 + d % 4, at(6, d), at(19, d), 6.0, if (d % 2 == 0L) 40 else 5, 1.0) },
            )
        }
    }
}
