package com.rigatoni534.hearth

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.rigatoni534.hearth.better.Betters
import com.rigatoni534.hearth.better.Does
import com.rigatoni534.hearth.better.Element
import com.rigatoni534.hearth.better.Ink
import com.rigatoni534.hearth.better.readContent
import com.rigatoni534.hearth.home.HomeItem
import com.rigatoni534.hearth.home.Panel
import com.rigatoni534.hearth.sample.SampleWidgets
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/** Widgets that other apps describe, and Hearth draws. */
@Config(sdk = [35], qualifiers = PhoneSize, application = HearthApp::class)
class BetterTest : Screens("better") {
    private val me get() = app.packageName
    private fun better(id: String) = layout.items.firstOrNull { it.key == "$me/$id" }
    private fun shows(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    /** Android tells a provider who's calling. Here, the test has to. */
    private fun callFromMe(authority: String) = app.contentResolver.acquireContentProviderClient(authority)!!.use { Shadows.shadowOf(it.localContentProvider).setCallingPackage(me) }

    private fun look() {
        runBlocking { app.betters.look() }
        go()
    }

    @Test fun adding() {
        home()
        look()
        callFromMe("$me.sample")
        val kinds = app.betters.apps.single { it.name == me }.widgets
        assertEquals(listOf("stats", "parts"), kinds.map { it.id })
        assertEquals("Words, a week of bars and some themes", kinds[0].about)
        assertEquals(4 to 2, kinds[0].cells)
        layout.items.filter { it.place == HomeItem.Place.Grid }.forEach { layout.remove(it.id) }
        panel = Panel.AddWidget
        go(1500)
        save("list")
        rule.onAllNodesWithText("Hearth").onFirst().performClick()
        go(1200)
        save("list-open")
        rule.onNodeWithText("Sample stats").performClick()
        go(1200)
        // Nothing's there, and the app isn't called, until the user says yes.
        assertNull(better("stats"))
        assertTrue(app.betters.shown.isEmpty())
        saveQuestion("question")
        rule.onNodeWithText("Not now").performClick()
        go()
        assertNull(better("stats"))
        assertNull(app.betters.access(me))
        panel = Panel.AddWidget
        go(1500)
        rule.onAllNodesWithText("Hearth").onFirst().performClick()
        go(1200)
        rule.onNodeWithText("Sample stats").performClick()
        go(1200)
        rule.onNodeWithText("Add").performClick()
        go(1200)
        val stats = better("stats")!!
        assertEquals(Betters.Access.Allowed, app.betters.access(me))
        until("it shows") { shows("700 words") }
        until("it knows") { stats.id.toString() in SampleWidgets.known }
        // The next one doesn't ask.
        panel = Panel.AddWidget
        go(1500)
        rule.onAllNodesWithText("Hearth").onFirst().performClick()
        go(1200)
        rule.onNodeWithText("Every part").performClick()
        go(1200)
        until("the other one shows") { shows("A switch") }
        save("both")
        // Bigger shows more.
        layout.remove(better("parts")!!.id)
        layout.resize(stats.copy(h = 3, y = 0))
        go(1500)
        until("themes") { shows("Berry") }
        save("bigger")
        // What's touched gets to the app, and its answer's shown.
        rule.onAllNodes(hasText("Add")).onFirst().performClick()
        until("more words") { shows("800 words") }
        rule.onNodeWithText("Berry").performClick()
        until("theme") { SampleWidgets.theme == "berry" }
        // The app has news.
        SampleWidgets.words = 1234
        app.contentResolver.notifyChange(Uri.parse("content://$me.sample/stats"), null)
        until("news") { shows("1234 words") }
        // Turned off, it's still there, but the app isn't asked anymore.
        app.betters.set(me, Betters.Access.Blocked)
        go(1200)
        save("off")
        assertTrue(rule.onAllNodesWithText("1234 words").fetchSemanticsNodes().isEmpty())
        app.betters.set(me, Betters.Access.Allowed)
        app.widgets.remove(better("stats")!!)
        until("gone") { stats.id.toString() !in SampleWidgets.known }
    }

    @Test fun asking() {
        home()
        look()
        val host = app.packageManager.queryIntentContentProviders(Intent("com.rigatoni534.betterwidgets.HOST"), 0).single().providerInfo.authority
        callFromMe(host)
        fun call(method: String, arg: String? = null): Bundle = app.contentResolver.call(Uri.parse("content://$host"), method, arg, null)!!
        assertEquals("new", call("hello").getString("status"))
        assertNotNull(call("request_add", "parts").getParcelable("confirm"))
        go()
        // Asking alone does nothing.
        assertNull(app.betters.question)
        app.betters.showAsked(me)
        go(1200)
        saveQuestion("asked")
        rule.onNodeWithText("Never").performClick()
        go()
        assertEquals("blocked", call("hello").getString("status"))
        assertNull(call("request_add", "parts").getParcelable<android.app.PendingIntent>("confirm"))
        // Nobody asked for this.
        app.betters.showAsked("some.other.app")
        go()
        assertNull(app.betters.question)
    }

    @Test fun reading() {
        val c = readContent("""{"seed":"#102030","padding":4,"later":1,"body":{"type":"row","gap":3,"children":[
            {"type":"text","text":"Hi","color":"primary","weight":2},{"type":"hologram"},
            {"type":"button","text":"Go","tap":{"action":"go","value":3}},{"type":"progress","value":7},{"type":"text","text":"x","tap":{"open":"app"}}]}}""")
        assertEquals(0xFF102030.toInt(), c.seed)
        assertEquals(Does.Open(null), c.tap)
        val row = c.body as Element.Group
        assertEquals(4, row.children.size)
        assertEquals(Ink.Role("primary"), (row.children[0] as Element.Words).ink)
        assertEquals(Does.Call("go", 3), row.children[1].frame.tap)
        assertEquals(1f, (row.children[2] as Element.Progress).value)
        assertEquals(Does.Open(null), row.children[3].frame.tap)
        assertNull(readContent("""{"tap":null}""").tap)
        // A mistake can't make it endless.
        var deep = """{"type":"text","text":"x"}"""
        repeat(50) { deep = """{"type":"box","children":[$deep]}""" }
        readContent("""{"body":$deep}""")
    }
}
