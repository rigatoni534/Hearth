package com.rigatoni534.hearth

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import com.rigatoni534.hearth.home.Arrive
import com.rigatoni534.hearth.news.Beside
import com.rigatoni534.hearth.news.Feed
import com.rigatoni534.hearth.news.Story
import com.rigatoni534.hearth.news.Topic
import com.rigatoni534.hearth.news.ago
import com.rigatoni534.hearth.news.mix
import com.rigatoni534.hearth.news.readFeed
import com.rigatoni534.hearth.news.readOpml
import com.rigatoni534.hearth.news.writeOpml
import com.rigatoni534.hearth.saver.SaverBack
import com.rigatoni534.hearth.saver.SaverPreview
import com.rigatoni534.hearth.saver.elsewhere
import com.rigatoni534.hearth.settings.SettingsActivity
import com.rigatoni534.hearth.settings.isAddress
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** What's left of the first page, how the homescreen comes in, and the screensaver. */
@Config(sdk = [35], qualifiers = PhoneSize, application = HearthApp::class)
class NewsTest : Screens("news") {
    private val own = Feed("A site", "https://a.example/feed", Topic.Own)
    private fun read(text: String, feed: Feed = own) = readFeed(text.trim().byteInputStream(), feed)

    @Test fun rss() {
        val stories = read("""<?xml version="1.0"?><rss version="2.0" xmlns:media="http://search.yahoo.com/mrss/" xmlns:content="http://purl.org/rss/1.0/modules/content/"><channel><title>Site</title><link>https://a.example</link>
            <item><title><![CDATA[Cats &amp; dogs]]></title><link>https://a.example/1</link><description>&lt;p&gt;All &lt;b&gt;about&lt;/b&gt; them&lt;/p&gt;</description><pubDate>Fri, 01 Jan 2027 16:12:00 +0000</pubDate>
              <media:content url="https://a.example/small.jpg" width="200"/><media:content url="https://a.example/big.jpg" width="1200"/><media:content url="https://a.example/huge.jpg" width="4000"/></item>
            <item><title>Second</title><guid>https://a.example/2</guid><pubDate>Fri, 1 Jan 2027 12:20:01 EST</pubDate><content:encoded><![CDATA[<img src="https://x.example/pixel.gif"><img class="a" src="/in.jpg">Text]]></content:encoded></item>
            <item><title>No link</title></item>
        </channel></rss>""")
        assertEquals(listOf("Cats & dogs", "Second"), stories.map { it.title })
        assertEquals("All about them", stories[0].about)
        assertEquals("https://a.example/big.jpg", stories[0].picture)
        assertEquals(1798819920L, stories[0].time)
        assertEquals("https://a.example/2", stories[1].link)
        assertEquals("https://a.example/in.jpg", stories[1].picture)
        assertEquals(1798824001L, stories[1].time)
    }

    @Test fun atom() {
        val story = read("""<feed xmlns="http://www.w3.org/2005/Atom"><title>Blog</title><entry><title type="html">A &amp;lt;b&amp;gt; post</title><link rel="replies" href="https://a.example/c"/><link rel="alternate" href="https://a.example/p"/><updated>2027-01-02T00:00:00Z</updated><published>2027-01-01T00:00:00Z</published><content type="html">&lt;img src="http://a.example/p.png"&gt;Hi</content></entry></feed>""").single()
        assertEquals("https://a.example/p", story.link)
        assertEquals("https://a.example/p.png", story.picture)
        assertEquals(1798761600L, story.time)
    }

    @Test fun following() {
        val feed = Feed.about("formula 1 & more", Locale.US)
        assertEquals("Formula 1 & more", feed.name)
        assertEquals("https://news.google.com/rss/search?q=formula+1+%26+more+when%3A7d&hl=en-US&gl=US&ceid=US:en", feed.url)
        val story = read("""<rss><channel><title>x</title><item><title>He won - The Paper</title><link>https://news.google.com/a</link><description>He won The Paper</description><source url="https://p.example">The Paper</source></item></channel></rss>""", feed).single()
        assertEquals("He won", story.title)
        assertEquals("The Paper", story.source)
        assertEquals(feed.url, story.feed)
        for (yes in listOf("example.com", "https://a.b/c", "news.site.co.uk/feed.xml")) assertTrue(yes, isAddress(yes))
        for (no in listOf("Formula 1", "cats", "St. Louis", "U.S. news")) assertFalse(no, isAddress(no))
    }

    @Test fun lists() {
        assertEquals("No feed twice", Feed.Known.size, Feed.Known.distinctBy { it.url }.size)
        assertTrue(Feed.Known.all { it.url.startsWith("https://") && '|' !in it.url && Feed.decode(it.encode()) == it })
        val some = listOf(Feed.Known[3], Feed.about("cats & \"dogs\"", Locale.US), own)
        assertEquals(some, readOpml(writeOpml(some).byteInputStream()))
        // Known ones are known again, and ones in folders are found too.
        assertEquals(listOf(Feed.Known[0], Feed("X", "https://x.example/f", Topic.Own)), readOpml("""<opml><body><outline text="Folder"><outline text="Else" xmlUrl="${Feed.Known[0].url}"/><outline text="X" xmlUrl="http://x.example/f"/></outline></body></opml>""".byteInputStream()))
        for (one in listOf(Beside.Nothing, Beside.News, Beside.Over("a.b"), Beside.App("a/b#0"))) assertEquals(one, Beside.decode(one.encode()))
        val now = 1_800_000_000L
        val mixed = mix((0..5).map { story(it, "A", now - it * 60) } + story(9, "B", now - 1200) + story(10, "B", now - 40 * 86_400) + story(0, "C", now), now)
        assertEquals("B isn't behind all of A's", 1, mixed.indexOfFirst { it.source == "B" })
        assertEquals(7, mixed.size)
        assertEquals(listOf("Just now", "5 min", "3 h", "Yesterday", "3 days"), listOf(30, 300, 3 * 3600, 30 * 3600, 80 * 3600).map { ago(now - it, now) })
    }

    private fun story(i: Int, source: String, time: Long, picture: String? = null, title: String = "Story $i") = Story("https://$source.example/$i", title, "", picture, time, source, "https://$source.example/feed", Topic.Top)

    private fun pull(right: Boolean, far: Float = 0.7f) {
        root().performTouchInput {
            val y = height * 0.62f
            down(androidx.compose.ui.geometry.Offset(width * if (right) 0.15f else 0.9f, y))
            repeat(12) { moveBy(androidx.compose.ui.geometry.Offset(width * far / 12 * if (right) 1 else -1, 0f), 16) }
        }
        go(50)
    }

    @Test fun page() {
        app.prefs.beside = Beside.News
        home()
        pull(right = true)
        root().performTouchInput { up() }
        go(1500)
        save("first")
        rule.onNodeWithText("Show my news").assertExists()
        val now = System.currentTimeMillis() / 1000
        // Answers nothing, so what's here stays.
        app.prefs.feeds = listOf(Feed("The Paper", "https://127.0.0.1:1/feed", Topic.Top), Feed("Gadgets", "https://127.0.0.1:1/other", Topic.Tech))
        val photo = "https://a.example/p.jpg"
        File(app.cacheDir, "news").mkdirs()
        File(app.cacheDir, "news/" + MessageDigest.getInstance("SHA-256").digest(photo.toByteArray()).joinToString("") { "%02x".format(it) }.take(40)).outputStream().use { out -> app.assets.open("nature/water_3.jpg").use { it.copyTo(out) } }
        val titles = listOf("A lighthouse keeper's cat turns out to be the island's mayor", "Bakery sells its millionth cinnamon roll", "New bridge opens two days early", "Scientists find a fish that hums", "Library gives back overdue fines from 1974", "Town builds a slide next to its stairs")
        put(app.news, "Stories", titles.mapIndexed { i, t -> story(i, if (i % 2 == 0) "The Paper" else "Gadgets", now - 600L - i * 4000, photo.takeIf { i % 3 != 1 }, t) })
        repeat(6) { Thread.sleep(150); go(300) }
        save("page")
        app.prefs.back = com.rigatoni534.hearth.wallpaper.Back.Photo(com.rigatoni534.hearth.wallpaper.NaturePhoto.Mountains[0])
        until("a photo") { app.prefs.backSeed != 0 }
        repeat(4) { Thread.sleep(150); go(300) }
        save("on-photo")
        pull(right = false)
        save("halfway")
        root().performTouchInput { up() }
        go(1500)
        save("back")
        rule.onNodeWithText("Play Store").assertExists()
    }

    @Test fun otherApp() {
        home()
        app.prefs.beside = Beside.App(keyOf("YouTube"))
        go(300)
        pull(right = true, far = 0.45f)
        save("pull")
        root().performTouchInput { up() }
        go(1500)
        assertEquals(0, layout.shownPage)
    }

    @Test fun settings() {
        home()
        app.prefs.beside = Beside.News
        app.news.add(listOf(Feed.about("Formula 1", Locale.US), own))
        app.prefs.feeds += Feed.Known[0]
        ActivityScenario.launch(SettingsActivity::class.java)
        go(1500)
        front = 1
        for (part in listOf("News", "Screensaver")) {
            rule.onAllNodes(hasClickAction() and hasText(part)).onFirst().performSemanticsAction(SemanticsActions.OnClick)
            go(1500)
            rule.onAllNodesWithText("Hearth settings").assertCountEquals(0)
            save("settings-$part")
            rule.onAllNodesWithText("Hearth settings").fetchSemanticsNodes().let { if (it.isEmpty()) back() }
            go(1500)
        }
        app.news.remove(own)
        assertNull(app.prefs.feeds.firstOrNull { it == own })
        assertEquals(1, app.prefs.ownFeeds.size)
    }

    private fun back() = rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Back")).onFirst().performClick()

    @Test fun comingIn() {
        home()
        for (how in Arrive.entries) {
            app.prefs.arrival = how
            again(40)
            save("coming-$how")
        }
        go(1500)
        app.sendBroadcast(android.content.Intent("android.intent.action.CLOSE_SYSTEM_DIALOGS").putExtra("reason", "recentapps"))
        go(300)
        save("recents")
    }

    /** Swiping home from an app says "recent apps" too, right when the homescreen opens. It doesn't wait for them then. */
    @Test fun homeFromAnApp() {
        val arrival = com.rigatoni534.hearth.home.Arrival(kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined))
        arrival.come(Arrive.Off)
        arrival.backOff { true }
        assertEquals(0f, arrival.behind)
    }

    @Test fun screensaver() {
        home()
        for (back in listOf(SaverBack.Shapes, SaverBack.Black, SaverBack.Mountains)) {
            app.prefs.saverBack = back
            val one = ActivityScenario.launch(SaverPreview::class.java)
            repeat(5) { Thread.sleep(120); go(900) }
            front = 1
            save("saver-$back")
            if (back == SaverBack.Black) {
                val date = java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.getDefault()))
                val was = where(date)
                go(64_000)
                save("saver-moved")
                assertTrue("It went somewhere else", abs(where(date).y - was.y) > 50)
            }
            one.close()
            front = 0
            go(300)
        }
        val random = Random(4)
        var at = 0f to 0.5f
        repeat(200) {
            val next = elsewhere(at, random)
            assertTrue(abs(next.second - at.second) >= 0.25f && next.first in 0f..1f && next.second in 0f..1f)
            at = next
        }
    }
}
