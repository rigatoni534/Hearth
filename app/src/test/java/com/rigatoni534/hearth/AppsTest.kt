package com.rigatoni534.hearth

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.rigatoni534.hearth.apps.GlassTint
import com.rigatoni534.hearth.apps.IconForm
import com.rigatoni534.hearth.apps.IconKind
import com.rigatoni534.hearth.home.HomeItem
import com.rigatoni534.hearth.home.Panel
import com.rigatoni534.hearth.settings.SettingsActivity
import androidx.test.core.app.ActivityScenario
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** Holding apps, and how they look. */
@Config(sdk = [35], qualifiers = PhoneSize, application = HearthApp::class)
class AppsTest : Screens("apps") {
    @Test fun holding() {
        home()
        save("home")
        // Held and let go again: its menu stays, and it doesn't move.
        val before = itemOf("Maps")
        hold(where("Maps"))
        save("menu")
        rule.onNodeWithText("Customize").assertExists()
        letGo()
        rule.onNodeWithText("App info").assertExists()
        assertEquals(before, itemOf("Maps"))
        rule.onNodeWithText("Remove").performClick()
        go(1200)
        assertNull(itemOf("Maps"))
        rule.onNodeWithText("App info").assertDoesNotExist()
        // Dragged: the menu goes, and there's the place to drop it at the top.
        hold(where("Photos"))
        rule.onNodeWithText("App info").assertExists()
        moveTo(where("Photos") + Offset(0f, 200f), 900)
        rule.onNodeWithText("App info").assertDoesNotExist()
        rule.onNodeWithText("Remove").assertExists()
        save("dragging")
        moveTo(Offset(screen().width / 2f, 60f))
        letGo()
        assertNull(itemOf("Photos"))
        // From the tray, a drag puts it on the homescreen.
        openTray()
        hold(where("Calculator"))
        rule.onNodeWithText("Add to homescreen").assertExists()
        save("tray-menu")
        letGo()
        root().let { hold(Offset(10f, 10f)); letGo() }
        hold(where("Calculator"))
        moveTo(Offset(screen().width * 0.5f, screen().height * 0.55f), 1200)
        letGo()
        assertEquals(HomeItem.Place.Grid, itemOf("Calculator")?.place)
    }

    @Test fun customizing() {
        home()
        panel = Panel.Customize(keyOf("Maps"))
        go(1500)
        save("customize")
        rule.onNode(hasSetTextAction()).performTextClearance()
        rule.onNode(hasSetTextAction()).performTextInput("Places")
        go()
        until("renamed") { entries.first { it.ownLabel == "Maps" }.label == "Places" }
        rule.onNodeWithText("Hide from the tray").performClick()
        go()
        assertEquals("Places", app.looks.of(keyOf("Maps")).name)
        assertTrue(app.looks.of(keyOf("Maps")).hidden)
        // It's remembered.
        assertEquals(app.looks.all, com.rigatoni534.hearth.apps.Looks(app).all)
        panel = null
        go(1500)
        rule.onNodeWithText("Places").assertExists()
        openTray()
        rule.onNodeWithText("Places").assertDoesNotExist()
        save("tray")
    }

    @Test fun looks() {
        home()
        for (form in IconForm.entries) {
            app.prefs.iconForm = form
            redraw()
            go()
            save("form-${form.name}")
        }
        app.prefs.iconForm = IconForm.Squircle
        app.prefs.glassIcons = true
        for (tint in GlassTint.entries) {
            app.prefs.glassTint = tint
            redraw()
            go(1500)
            save("glass-${tint.name}")
            entries.forEach { assertNotNull(it.ownLabel, it.glass) }
        }
        app.prefs.homeText = 16
        app.prefs.trayText = 9
        openTray()
        save("glass-tray")
        presses++
        go(1500)
        save("big-names")
        // One of them on its own.
        app.looks.set(keyOf("Gmail"), app.looks.of(keyOf("Gmail")).copy(kind = IconKind.App, form = IconForm.Circle))
        redraw()
        go()
        assertNull(entries.first { it.ownLabel == "Gmail" }.glass)
        assertNotEquals(entries.first { it.ownLabel == "Gmail" }.form, entries.first { it.ownLabel == "Maps" }.form)
        save("one-of-its-own")
    }

    @Test fun settings() {
        app.prefs.glassIcons = true
        home()
        ActivityScenario.launch(SettingsActivity::class.java)
        go(1500)
        front = 1
        for (part in listOf("Homescreen", "Icons", "Dock and app tray", "Better Widgets")) {
            rule.onAllNodes(hasClickAction() and hasText(part)).onFirst().performClick()
            go(1500)
            save("settings-${part.take(4)}")
            rule.onAllNodes(hasClickAction() and androidx.compose.ui.test.hasContentDescription("Back")).onFirst().performClick()
            go(1500)
        }
    }
}
