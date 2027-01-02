package com.rigatoni534.hearth

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.rigatoni534.hearth.home.HomeItem
import com.rigatoni534.hearth.home.HomeLayout
import com.rigatoni534.hearth.home.Panel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** Pages: making them, moving them, and ones without a grid. */
@Config(sdk = [35], qualifiers = PhoneSize, application = HearthApp::class)
class PagesTest : Screens("pages") {
    private fun tap(about: String) {
        rule.onAllNodes(hasContentDescription(about)).onFirst().performClick()
        go(1200)
    }

    @Test fun managing() {
        home()
        panel = Panel.Pages
        go(1500)
        // A new one stays, with nothing on it.
        tap("Add a page")
        assertEquals(2, layout.pages)
        assertTrue(1 in layout.kept)
        save("sheet")
        // It can be the home page, and then it goes first.
        rule.onNodeWithText("Home page").performClick()
        go()
        assertEquals(1, layout.start)
        layout.movePage(1, 0)
        go()
        assertEquals(0, layout.start)
        assertEquals(1, itemOf("Maps")?.page)
        save("sheet-moved")
        // It's all there after a restart.
        Thread.sleep(300)
        val read = HomeLayout(app, kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined))
        assertEquals(listOf(layout.pages, layout.kept, layout.start, layout.items), listOf(read.pages, read.kept, read.start, read.items))
        // Empty ones go again once they don't have to stay.
        layout.startAt(1)
        layout.keep(0, false)
        go()
        assertEquals(1, layout.pages)
        assertEquals(0, itemOf("Maps")?.page)
        assertEquals(0, layout.start)
    }

    @Test fun zoomingOut() {
        home()
        layout.addPage()
        layout.place(layout.spotFor(HomeItem(layout.newId(), HomeItem.Kind.App, key = keyOf("Roblox")), HomeItem.Place.Grid, 1, 1, 1)!!)
        go()
        // A new page comes into view by itself.
        swipe(left = false)
        val from = where("Maps")
        hold(from)
        moveTo(from + Offset(0f, 300f), 900)
        save("zoomed")
        // It's drawn smaller, but lands where it's held.
        letGo()
        save("landed")
        val maps = itemOf("Maps")!!
        assertEquals(0, maps.page)
        assertTrue("$maps", maps.y >= 4)
        carry(where("Maps"), right = true, times = 1, to = Offset(screen().width * 0.5f, screen().height * 0.5f), picture = "carrying")
        assertEquals(1, itemOf("Maps")?.page)
    }

    @Test fun freeform() {
        home()
        layout.setFree(0, true)
        go()
        // Right where it's let go, also on top of something.
        val to = where("Files") + Offset(23f, -41f)
        hold(where("Photos"))
        moveTo(where("Photos") + Offset(0f, 100f), 900)
        moveTo(to, 900)
        save("freeform")
        letGo()
        val photos = itemOf("Photos")!!
        assertNotNull(photos.at)
        assertNotNull(itemOf("Files"))
        save("freeform-after")
        Thread.sleep(300)
        // Back to a grid: nothing's on top of anything anymore.
        layout.setFree(0, false)
        go()
        assertNull(itemOf("Photos")!!.at)
        val all = layout.items.filter { it.place == HomeItem.Place.Grid }
        for (a in all) for (b in all) assertTrue("$a on $b", a.id == b.id || !a.touches(b))
    }

    /** Homescreens from Hearth 0.0.0 and 0.1.0 still have PastaPlayer and the weather on them. */
    @Test fun olderHomescreens() {
        for (name in listOf("", "pastaplayer")) {
            java.io.File(app.filesDir, "layout.json").writeText(
                """{"version":2,"filled":true,"sort":"Name","order":[],"search":0,"items":[
                {"id":1,"kind":"Better","key":"$name","place":"Grid","x":0,"y":0,"w":4,"h":2,"widget":0,"label":""},
                {"id":2,"kind":"Better","key":"weather","place":"Grid","x":0,"y":2,"w":4,"h":1,"widget":0,"label":""}]}""",
            )
            val read = HomeLayout(app, kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined))
            assertEquals(listOf("com.rigatoni534.pastaplayer/player", "weather"), read.items.map { it.key })
            assertEquals(listOf(0 to 2, 2 to 1), read.items.map { it.y to it.h })
        }
    }
}
