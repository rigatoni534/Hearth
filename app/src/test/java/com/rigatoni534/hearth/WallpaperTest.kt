package com.rigatoni534.hearth

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import com.rigatoni534.hearth.home.Panel
import com.rigatoni534.hearth.settings.ColorsGroup
import com.rigatoni534.hearth.theme.ColorStyle
import com.rigatoni534.hearth.theme.ColorsFrom
import com.rigatoni534.hearth.theme.HearthTheme
import com.rigatoni534.hearth.wallpaper.Back
import com.rigatoni534.hearth.wallpaper.Drawn
import com.rigatoni534.hearth.wallpaper.NaturePhoto
import com.rigatoni534.hearth.weather.Season
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** What's behind everything, and where the colours are from. */
@Config(sdk = [35], qualifiers = PhoneSize, application = HearthApp::class)
class WallpaperTest : Screens("back") {
    @Test fun art() {
        home()
        for (art in Drawn.entries) {
            app.prefs.back = Back.Art(art)
            go(900)
            save("art-${art.name}")
        }
    }

    @Test fun nature() {
        home()
        for (back in listOf(Back.Landscape(null), Back.Landscape(Season.Autumn), Back.Landscape(Season.Spring))) {
            app.prefs.back = back
            go(900)
            save(back.encode().replace(":", "-"))
        }
        val photo = NaturePhoto.All.first { it.file == "water_1" }
        app.prefs.back = Back.Photo(photo)
        until("a photo") { app.prefs.backSeed != 0 }
        go(900)
        save("photo")
        app.prefs.backDim = 0.4f
        app.prefs.backBlur = 0.5f
        go(600)
        save("photo-dim")
    }

    @Test fun picking() {
        home()
        panel = Panel.Wallpapers
        go(1500)
        save("sheet-moving")
        for (kind in listOf("Still", "Nature", "Yours")) {
            rule.onNodeWithText(kind).performClick()
            repeat(6) { Thread.sleep(150); go(200) }
            save("sheet-$kind")
        }
    }

    @Test fun colors() {
        var primary = Color.Unspecified
        rule.mainClock.autoAdvance = false
        ActivityScenario.launch(ComponentActivity::class.java).onActivity { a ->
            a.setContent {
                HearthTheme {
                    val now = MaterialTheme.colorScheme.primary
                    SideEffect { primary = now }
                    Surface { Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) { ColorsGroup(app) } }
                }
            }
        }
        go(1200)
        val before = primary
        save("colors-phone")
        rule.onNodeWithText("Your own").performClick()
        go(1200)
        assertEquals(ColorsFrom.Own, app.prefs.colors)
        // The way the user does it.
        rule.onNodeWithContentDescription("Color #2E7D32").performScrollTo().performClick()
        go(900)
        rule.onNodeWithText("Vibrant").performScrollTo().performClick()
        go(900)
        assertEquals(0xFF2E7D32.toInt(), app.prefs.ownColor)
        assertEquals(ColorStyle.Vibrant, app.prefs.colorStyle)
        assertNotEquals(before, primary)
        // Green stays green.
        assertTrue("$primary", primary.green > primary.red && primary.green > primary.blue)
        save("colors-own")
    }

    @Test fun keeping() {
        for (back in listOf(Back.Moving, Back.Phone, Back.Art(Drawn.Hills), Back.Landscape(null), Back.Landscape(Season.Winter), Back.Photo(NaturePhoto.Night[2]), Back.Own("1.jpg"))) assertEquals(back, Back.decode(back.encode()))
        assertEquals(20, NaturePhoto.All.distinct().size)
        // Everyone who took one is credited.
        for (photo in NaturePhoto.All) assertNotNull(photo.file, NaturePhoto.linkOf(app, photo))
        app.prefs.ownBacks = listOf("1.jpg", "2.jpg")
        app.prefs.back = Back.Own("1.jpg")
        app.backs.remove("1.jpg")
        assertEquals(Back.Moving, app.prefs.back)
        assertEquals(listOf("2.jpg"), app.prefs.ownBacks)
    }
}
