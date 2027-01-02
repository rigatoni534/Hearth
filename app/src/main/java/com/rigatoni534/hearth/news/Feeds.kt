package com.rigatoni534.hearth.news

import android.text.Html
import android.util.Xml
import java.io.InputStream
import java.net.URI
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.xmlpull.v1.XmlPullParser

/** What a feed is about. */
enum class Topic(val label: String) {
    Top("Top stories"),
    Tech("Tech"),
    Android("Android"),
    Games("Games"),
    Science("Science"),
    Sports("Sports"),
    Shows("Movies and shows"),
    Music("Music"),
    Business("Business"),
    Health("Health"),
    Climate("Climate"),
    Cars("Cars"),
    Food("Food"),
    Design("Design"),
    Code("Programming"),
    Curious("Curious things"),
    Languages("Other languages"),
    Own("Yours"),
}

/** A site's RSS or Atom feed. */
data class Feed(val name: String, val url: String, val topic: Topic) {
    /** It's the news about something, out of everyone's. */
    val followed get() = url.startsWith(Following)

    fun encode() = "${topic.name}|$url|${name.replace('\n', ' ')}"

    companion object {
        private const val Following = "https://news.google.com/rss/search?"
        fun decode(text: String): Feed? = text.split('|', limit = 3).let { p -> if (p.size < 3) null else Topic.entries.firstOrNull { it.name == p[0] }?.let { Feed(p[2], p[1], it) } }

        /** Everything that's written about [what], in the phone's language. Google News finds it. */
        fun about(what: String, locale: Locale = Locale.getDefault()): Feed {
            val land = locale.country.ifEmpty { "US" }
            val language = locale.language.ifEmpty { "en" }
            val q = URLEncoder.encode("${what.trim()} when:7d", "UTF-8")
            return Feed(what.trim().replaceFirstChar { it.uppercase() }, "${Following}q=$q&hl=$language-$land&gl=$land&ceid=$land:$language", Topic.Own)
        }

        /** Ones to pick from. Hearth only asks those that the user picked. */
        val Known = listOf(
            Feed("BBC News", "https://feeds.bbci.co.uk/news/rss.xml", Topic.Top),
            Feed("The Guardian", "https://www.theguardian.com/world/rss", Topic.Top),
            Feed("NPR", "https://feeds.npr.org/1001/rss.xml", Topic.Top),
            Feed("The New York Times", "https://rss.nytimes.com/services/xml/rss/nyt/HomePage.xml", Topic.Top),
            Feed("Al Jazeera", "https://www.aljazeera.com/xml/rss/all.xml", Topic.Top),
            Feed("ABC News", "https://abcnews.go.com/abcnews/topstories", Topic.Top),
            Feed("CBS News", "https://www.cbsnews.com/latest/rss/main", Topic.Top),
            Feed("NBC News", "https://feeds.nbcnews.com/nbcnews/public/news", Topic.Top),
            Feed("PBS NewsHour", "https://www.pbs.org/newshour/feeds/rss/headlines", Topic.Top),
            Feed("The Washington Post", "https://feeds.washingtonpost.com/rss/world", Topic.Top),
            Feed("The Guardian US", "https://www.theguardian.com/us/rss", Topic.Top),
            Feed("ProPublica", "https://www.propublica.org/feeds/propublica/main", Topic.Top),
            Feed("France 24", "https://www.france24.com/en/rss", Topic.Top),
            Feed("DW", "https://rss.dw.com/rdf/rss-en-all", Topic.Top),
            Feed("Euronews", "https://www.euronews.com/rss", Topic.Top),
            Feed("The Verge", "https://www.theverge.com/rss/index.xml", Topic.Tech),
            Feed("Ars Technica", "https://feeds.arstechnica.com/arstechnica/index", Topic.Tech),
            Feed("TechCrunch", "https://techcrunch.com/feed/", Topic.Tech),
            Feed("WIRED", "https://www.wired.com/feed/rss", Topic.Tech),
            Feed("Engadget", "https://www.engadget.com/rss.xml", Topic.Tech),
            Feed("Gizmodo", "https://gizmodo.com/feed", Topic.Tech),
            Feed("CNET", "https://www.cnet.com/rss/news/", Topic.Tech),
            Feed("ZDNET", "https://www.zdnet.com/news/rss.xml", Topic.Tech),
            Feed("Tom's Hardware", "https://www.tomshardware.com/feeds/all", Topic.Tech),
            Feed("404 Media", "https://www.404media.co/rss/", Topic.Tech),
            Feed("MIT Technology Review", "https://www.technologyreview.com/feed/", Topic.Tech),
            Feed("9to5Mac", "https://9to5mac.com/feed/", Topic.Tech),
            Feed("MacRumors", "https://www.macrumors.com/macrumors.xml", Topic.Tech),
            Feed("Windows Central", "https://www.windowscentral.com/feeds/all", Topic.Tech),
            Feed("BleepingComputer", "https://www.bleepingcomputer.com/feed/", Topic.Tech),
            Feed("9to5Google", "https://9to5google.com/feed/", Topic.Android),
            Feed("Android Authority", "https://www.androidauthority.com/feed/", Topic.Android),
            Feed("Android Police", "https://www.androidpolice.com/feed/", Topic.Android),
            Feed("Android Central", "https://www.androidcentral.com/feeds/all", Topic.Android),
            Feed("Droid Life", "https://www.droid-life.com/feed/", Topic.Android),
            Feed("XDA", "https://www.xda-developers.com/feed/", Topic.Android),
            Feed("Android Developers", "https://android-developers.googleblog.com/feeds/posts/default", Topic.Android),
            Feed("Google's Android blog", "https://blog.google/products/android/rss/", Topic.Android),
            Feed("PC Gamer", "https://www.pcgamer.com/rss/", Topic.Games),
            Feed("Polygon", "https://www.polygon.com/feed/", Topic.Games),
            Feed("IGN", "https://feeds.feedburner.com/ign/all", Topic.Games),
            Feed("GameSpot", "https://www.gamespot.com/feeds/mashup/", Topic.Games),
            Feed("Kotaku", "https://kotaku.com/rss", Topic.Games),
            Feed("Eurogamer", "https://www.eurogamer.net/feed", Topic.Games),
            Feed("Rock Paper Shotgun", "https://www.rockpapershotgun.com/feed", Topic.Games),
            Feed("Nintendo Life", "https://www.nintendolife.com/feeds/latest", Topic.Games),
            Feed("Push Square", "https://www.pushsquare.com/feeds/latest", Topic.Games),
            Feed("Pure Xbox", "https://www.purexbox.com/feeds/latest", Topic.Games),
            Feed("PlayStation Blog", "https://blog.playstation.com/feed/", Topic.Games),
            Feed("BBC Science", "https://feeds.bbci.co.uk/news/science_and_environment/rss.xml", Topic.Science),
            Feed("NASA", "https://www.nasa.gov/feed/", Topic.Science),
            Feed("Space.com", "https://www.space.com/feeds/all", Topic.Science),
            Feed("New Scientist", "https://www.newscientist.com/feed/home/", Topic.Science),
            Feed("Quanta Magazine", "https://www.quantamagazine.org/feed/", Topic.Science),
            Feed("Live Science", "https://www.livescience.com/feeds/all", Topic.Science),
            Feed("Phys.org", "https://phys.org/rss-feed/", Topic.Science),
            Feed("ScienceDaily", "https://www.sciencedaily.com/rss/top/science.xml", Topic.Science),
            Feed("Smithsonian", "https://www.smithsonianmag.com/rss/latest_articles/", Topic.Science),
            Feed("WIRED Science", "https://www.wired.com/feed/category/science/latest/rss", Topic.Science),
            Feed("Nature", "https://www.nature.com/nature.rss", Topic.Science),
            Feed("ESPN", "https://www.espn.com/espn/rss/news", Topic.Sports),
            Feed("BBC Sport", "https://feeds.bbci.co.uk/sport/rss.xml", Topic.Sports),
            Feed("CBS Sports", "https://www.cbssports.com/rss/headlines/", Topic.Sports),
            Feed("Yahoo Sports", "https://sports.yahoo.com/rss/", Topic.Sports),
            Feed("Sky Sports", "https://www.skysports.com/rss/12040", Topic.Sports),
            Feed("The Guardian Sport", "https://www.theguardian.com/sport/rss", Topic.Sports),
            Feed("NBA on ESPN", "https://www.espn.com/espn/rss/nba/news", Topic.Sports),
            Feed("NFL on ESPN", "https://www.espn.com/espn/rss/nfl/news", Topic.Sports),
            Feed("Soccer on ESPN", "https://www.espn.com/espn/rss/soccer/news", Topic.Sports),
            Feed("F1 on Motorsport", "https://www.motorsport.com/rss/f1/news/", Topic.Sports),
            Feed("Variety", "https://variety.com/feed/", Topic.Shows),
            Feed("Deadline", "https://deadline.com/feed/", Topic.Shows),
            Feed("The Hollywood Reporter", "https://www.hollywoodreporter.com/feed/", Topic.Shows),
            Feed("SlashFilm", "https://www.slashfilm.com/feed/", Topic.Shows),
            Feed("IndieWire", "https://www.indiewire.com/feed/", Topic.Shows),
            Feed("Collider", "https://collider.com/feed/", Topic.Shows),
            Feed("ScreenRant", "https://screenrant.com/feed/", Topic.Shows),
            Feed("Anime News Network", "https://www.animenewsnetwork.com/all/rss.xml", Topic.Shows),
            Feed("Pitchfork", "https://pitchfork.com/feed/feed-news/rss", Topic.Music),
            Feed("Rolling Stone", "https://www.rollingstone.com/music/feed/", Topic.Music),
            Feed("Billboard", "https://www.billboard.com/feed/", Topic.Music),
            Feed("Stereogum", "https://www.stereogum.com/feed/", Topic.Music),
            Feed("NME", "https://www.nme.com/feed", Topic.Music),
            Feed("Consequence", "https://consequence.net/feed/", Topic.Music),
            Feed("NPR Music", "https://feeds.npr.org/1039/rss.xml", Topic.Music),
            Feed("BBC Business", "https://feeds.bbci.co.uk/news/business/rss.xml", Topic.Business),
            Feed("CNBC", "https://www.cnbc.com/id/100003114/device/rss/rss.html", Topic.Business),
            Feed("Bloomberg Markets", "https://feeds.bloomberg.com/markets/news.rss", Topic.Business),
            Feed("MarketWatch", "https://feeds.content.dowjones.io/public/rss/mw_topstories", Topic.Business),
            Feed("Financial Times", "https://www.ft.com/rss/home", Topic.Business),
            Feed("Fortune", "https://fortune.com/feed/", Topic.Business),
            Feed("BBC Health", "https://feeds.bbci.co.uk/news/health/rss.xml", Topic.Health),
            Feed("NPR Health", "https://feeds.npr.org/1128/rss.xml", Topic.Health),
            Feed("STAT", "https://www.statnews.com/feed/", Topic.Health),
            Feed("KFF Health News", "https://kffhealthnews.org/feed/", Topic.Health),
            Feed("The Guardian Environment", "https://www.theguardian.com/environment/rss", Topic.Climate),
            Feed("Grist", "https://grist.org/feed/", Topic.Climate),
            Feed("Inside Climate News", "https://insideclimatenews.org/feed/", Topic.Climate),
            Feed("Earth Observatory", "https://earthobservatory.nasa.gov/feeds/earth-observatory.rss", Topic.Climate),
            Feed("Car and Driver", "https://www.caranddriver.com/rss/all.xml/", Topic.Cars),
            Feed("Motor1", "https://www.motor1.com/rss/news/all/", Topic.Cars),
            Feed("Jalopnik", "https://www.jalopnik.com/rss", Topic.Cars),
            Feed("Electrek", "https://electrek.co/feed/", Topic.Cars),
            Feed("InsideEVs", "https://insideevs.com/rss/news/all/", Topic.Cars),
            Feed("Eater", "https://www.eater.com/rss/index.xml", Topic.Food),
            Feed("Bon Appétit", "https://www.bonappetit.com/feed/rss", Topic.Food),
            Feed("Budget Bytes", "https://www.budgetbytes.com/feed/", Topic.Food),
            Feed("NPR Food", "https://feeds.npr.org/1053/rss.xml", Topic.Food),
            Feed("Smitten Kitchen", "https://smittenkitchen.com/feed/", Topic.Food),
            Feed("Dezeen", "https://www.dezeen.com/feed/", Topic.Design),
            Feed("Colossal", "https://www.thisiscolossal.com/feed/", Topic.Design),
            Feed("Design Milk", "https://design-milk.com/feed/", Topic.Design),
            Feed("Smashing Magazine", "https://www.smashingmagazine.com/feed/", Topic.Design),
            Feed("Hacker News", "https://news.ycombinator.com/rss", Topic.Code),
            Feed("DEV", "https://dev.to/feed", Topic.Code),
            Feed("GitHub Blog", "https://github.blog/feed/", Topic.Code),
            Feed("Stack Overflow Blog", "https://stackoverflow.blog/feed/", Topic.Code),
            Feed("LWN", "https://lwn.net/headlines/rss", Topic.Code),
            Feed("CSS-Tricks", "https://css-tricks.com/feed/", Topic.Code),
            Feed("Atlas Obscura", "https://www.atlasobscura.com/feeds/latest", Topic.Curious),
            Feed("Good News Network", "https://www.goodnewsnetwork.org/feed/", Topic.Curious),
            Feed("Open Culture", "https://www.openculture.com/feed", Topic.Curious),
            Feed("Lifehacker", "https://lifehacker.com/feed/rss", Topic.Curious),
            Feed("Condé Nast Traveler", "https://www.cntraveler.com/feed/rss", Topic.Curious),
            Feed("Literary Hub", "https://lithub.com/feed/", Topic.Curious),
            Feed("xkcd", "https://xkcd.com/rss.xml", Topic.Curious),
            Feed("BBC Mundo", "https://feeds.bbci.co.uk/mundo/rss.xml", Topic.Languages),
            Feed("El País", "https://feeds.elpais.com/mrss-s/pages/ep/site/elpais.com/portada", Topic.Languages),
            Feed("Le Monde", "https://www.lemonde.fr/rss/une.xml", Topic.Languages),
            Feed("tagesschau", "https://www.tagesschau.de/index~rss2.xml", Topic.Languages),
        )
    }
}

/** One story. [time] is in seconds since 1970. [source] is who wrote it, and [feed] the address of the feed that had it. */
data class Story(val link: String, val title: String, val about: String, val picture: String?, val time: Long, val source: String, val feed: String, val topic: Topic)

/** What [stream] says: an RSS or an Atom feed. What can't be understood is left out. [found] gets the feed's own name. */
fun readFeed(stream: InputStream, feed: Feed, found: (String) -> Unit = {}): List<Story> {
    val p = Xml.newPullParser()
    p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
    p.setInput(stream, null)
    val out = ArrayList<Story>()
    var inside = false
    var named = false
    var title = ""
    var link = ""
    var about = ""
    var picture: String? = null
    var wide = 0
    var time = 0L
    var source = ""

    /** The best picture is the widest one up to what a phone can use. */
    fun offer(url: String?, width: String?) {
        if (url.isNullOrBlank()) return
        val w = width?.toIntOrNull() ?: 1
        if (picture == null || w in (wide + 1)..1600 || wide > 1600 && w < wide) {
            picture = url
            wide = w
        }
    }
    while (out.size < 40) {
        val event = try { p.next() } catch (e: org.xmlpull.v1.XmlPullParserException) { break }
        if (event == XmlPullParser.END_DOCUMENT) break
        val name = p.name?.lowercase() ?: continue
        if (event == XmlPullParser.END_TAG) {
            if (name == "item" || name == "entry") {
                if (title.isNotBlank() && link.startsWith("http")) {
                    // Google News puts who wrote it behind the title too, and has the title again as what it's about.
                    val name = plain(title).let { if (source.isNotEmpty()) it.removeSuffix(" - $source") else it }
                    out += Story(link, name, if (source.isEmpty()) plain(about).take(300) else "", (picture ?: pictureIn(about))?.let { full(it, link) }, time, source.ifEmpty { feed.name }, feed.url, feed.topic)
                }
                inside = false
            }
            continue
        }
        if (event != XmlPullParser.START_TAG) continue
        fun attribute(key: String): String? = p.getAttributeValue(null, key)
        if (name == "item" || name == "entry") {
            inside = true
            title = ""; link = ""; about = ""; picture = null; wide = 0; time = 0; source = ""
        } else if (!inside) {
            if (name == "title" && !named) { named = true; textOf(p).trim().takeIf { it.isNotEmpty() }?.let { found(plain(it)) } }
        } else when (name) {
            "title" -> title = textOf(p)
            "link" -> {
                // Atom has it in an attribute, and can have more than one.
                val to = attribute("href")
                if (to == null) textOf(p).trim().takeIf { it.isNotEmpty() }?.let { link = it } else if (link.isEmpty() || attribute("rel") == "alternate") link = to
            }
            "source" -> if (feed.followed) source = plain(textOf(p))
            "guid", "id" -> { val t = textOf(p).trim(); if (link.isEmpty() && t.startsWith("http")) link = t }
            "description", "summary" -> { val t = textOf(p); if (about.isEmpty() || pictureIn(about) == null && pictureIn(t) != null) about = t }
            "content:encoded", "content" -> { val t = textOf(p); if (about.isEmpty()) about = t else if (picture == null) offer(pictureIn(t), null) }
            "pubdate", "published", "dc:date" -> time = timeOf(textOf(p)) ?: time
            "updated" -> if (time == 0L) time = timeOf(textOf(p)) ?: 0
            "media:thumbnail" -> offer(attribute("url"), attribute("width"))
            "media:content" -> if (attribute("medium").let { it == null || it == "image" } && attribute("type").let { it == null || it.startsWith("image") }) offer(attribute("url"), attribute("width"))
            "enclosure" -> if (attribute("type")?.startsWith("image") == true) offer(attribute("url"), null)
        }
    }
    return out
}

/** Everything in this tag, also when there are tags in it. */
private fun textOf(p: XmlPullParser): String {
    val depth = p.depth
    val out = StringBuilder()
    while (true) {
        when (p.next()) {
            XmlPullParser.TEXT -> out.append(p.text)
            XmlPullParser.END_TAG -> if (p.depth == depth) return out.toString()
            XmlPullParser.END_DOCUMENT -> return out.toString()
        }
    }
}

private fun plain(html: String): String = Html.fromHtml(html.replace(Regex("(?is)<(script|style|figure).*?</\\1>|<img[^>]*>"), ""), Html.FROM_HTML_MODE_COMPACT).toString().replace('\uFFFC', ' ').replace(Regex("\\s+"), " ").trim()

private val Img = Regex("(?i)<img[^>]+?src=[\"']([^\"']+)[\"']")

/** The first real picture in some HTML: not the ones that only count readers. */
private fun pictureIn(html: String): String? = Img.findAll(html).map { it.groupValues[1].replace("&amp;", "&") }.firstOrNull { "pixel" !in it && "tracking" !in it && !it.startsWith("data:") }

/** Only over a safe connection: Android doesn't allow others. */
private fun full(url: String, page: String): String? = runCatching { URI(page).resolve(url.trim().replace(" ", "%20")).toString() }.getOrNull()?.replaceFirst("http://", "https://")?.takeIf { it.startsWith("https://") }

private fun timeOf(text: String): Long? {
    val t = text.trim()
    return runCatching { OffsetDateTime.parse(t).toEpochSecond() }.getOrNull()
        ?: runCatching { Instant.parse(t).epochSecond }.getOrNull()
        ?: runCatching { LocalDate.parse(t).atStartOfDay().toEpochSecond(ZoneOffset.UTC) }.getOrNull()
        ?: runCatching { ZonedDateTime.parse(t.replace(Regex("\\b(EST|EDT|PST|PDT|CST|CDT|UTC|Z)$")) { Zones[it.value] ?: "GMT" }, Written).toEpochSecond() }.getOrNull()
}

private val Zones = mapOf("EST" to "-0500", "EDT" to "-0400", "CST" to "-0600", "CDT" to "-0500", "PST" to "-0800", "PDT" to "-0700")
private val Written = DateTimeFormatter.ofPattern("[EEE, ]d MMM yyyy HH:mm[:ss] [zzz][Z]", Locale.ENGLISH)

/** Newest first, but not the same site again and again: a story goes down a bit for each one of its site's that's already there. */
fun mix(stories: List<Story>, now: Long): List<Story> {
    val seen = HashMap<String, Int>()
    return stories.distinctBy { it.link }.distinctBy { it.title.lowercase() }
        // Some put tomorrow's in already, and some never say when.
        .map { if (it.time == 0L || it.time > now) it.copy(time = if (it.time == 0L) now - 12 * 3600 else now) else it }
        .filter { now - it.time < 30 * 86_400 }
        .sortedByDescending { it.time }
        .map { story -> story to story.time - (seen.merge(story.feed, 1, Int::plus)!! - 1) * 2400L }
        .sortedByDescending { it.second }.map { it.first }
}

/** How long ago, in a few letters. */
fun ago(time: Long, now: Long): String {
    val m = (now - time) / 60
    return when {
        m < 2 -> "Just now"
        m < 60 -> "$m min"
        m < 60 * 24 -> "${m / 60} h"
        m < 60 * 48 -> "Yesterday"
        else -> "${m / (60 * 24)} days"
    }
}

/** The feeds in an OPML file, which is what every feed reader can save. */
fun readOpml(stream: InputStream): List<Feed> {
    val p = Xml.newPullParser()
    p.setInput(stream, null)
    val out = ArrayList<Feed>()
    while (true) {
        val event = p.next()
        if (event == XmlPullParser.END_DOCUMENT) break
        if (event != XmlPullParser.START_TAG || p.name.lowercase() != "outline") continue
        val of = (0 until p.attributeCount).associate { p.getAttributeName(it).lowercase() to p.getAttributeValue(it) }
        val url = of["xmlurl"]?.trim()?.replaceFirst("http://", "https://")?.takeIf { it.startsWith("https://") } ?: continue
        out += Feed.Known.firstOrNull { it.url == url } ?: Feed((of["title"] ?: of["text"] ?: "").ifBlank { URI(url).host ?: url }.take(40), url, Topic.Own)
    }
    return out.distinctBy { it.url }
}

fun writeOpml(feeds: List<Feed>): String {
    fun safe(text: String) = text.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;")
    return feeds.joinToString("\n", "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<opml version=\"2.0\">\n<head><title>Hearth</title></head>\n<body>\n", "\n</body>\n</opml>\n") {
        "<outline type=\"rss\" text=\"${safe(it.name)}\" title=\"${safe(it.name)}\" xmlUrl=\"${safe(it.url)}\"/>"
    }
}
