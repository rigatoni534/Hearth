package com.rigatoni534.hearth.news

import android.content.Context
import android.graphics.BitmapFactory
import android.util.Log
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.rigatoni534.hearth.Prefs
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** The stories from the feeds that the user picked. It's straight from their sites to the phone, and only when the page gets looked at. */
class NewsStore(private val context: Context, private val scope: CoroutineScope, private val prefs: Prefs) {
    var stories by mutableStateOf<List<Story>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set

    /** None of them answered. */
    var failed by mutableStateOf(false)
        private set
    var readAt by mutableStateOf(0L)
        private set
    private val file = File(context.cacheDir, "news.json")
    private val pictures = File(context.cacheDir, "news")
    private var asking: Job? = null
    private var asked = emptyList<Feed>()
    private val images = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }
    private val lines = Semaphore(4)

    /** What there was last time, without asking anyone. So it's there as soon as it's swiped to. */
    fun warm() {
        if (stories.isEmpty() && asking?.isActive != true) scope.launch {
            val old = withContext(Dispatchers.IO) { runCatching { kept() }.getOrNull() }?.second ?: return@launch
            if (stories.isEmpty()) stories = old.filter { s -> prefs.feeds.any { it.url == s.feed } }
        }
    }

    /** Adds [new] to the user's feeds. They're on right away. */
    fun add(new: List<Feed>) {
        prefs.ownFeeds = (prefs.ownFeeds + new.filter { it.topic == Topic.Own }).distinctBy { it.url }
        prefs.feeds = (prefs.feeds + new).distinctBy { it.url }
    }

    fun remove(feed: Feed) {
        prefs.ownFeeds = prefs.ownFeeds.filter { it.url != feed.url }
        prefs.feeds = prefs.feeds.filter { it.url != feed.url }
    }

    /** Asks again if it's been a while, or other feeds were picked, or anyway with [force]. */
    fun refresh(force: Boolean = false) {
        val feeds = prefs.feeds
        val now = System.currentTimeMillis() / 1000
        if (feeds.isEmpty()) {
            stories = emptyList()
            return
        }
        if (asking?.isActive == true && asked == feeds) return
        if (!force && asked == feeds && now - readAt in 0 until 15 * 60) return
        asking?.cancel()
        asking = scope.launch {
            if (stories.isEmpty()) withContext(Dispatchers.IO) { runCatching { kept() }.getOrNull() }?.let { (at, old) ->
                stories = old.filter { s -> feeds.any { it.url == s.feed } }
                if (!force && asked.isEmpty() && now - at in 0 until 15 * 60 && feeds.all { f -> old.any { it.feed == f.url } }) {
                    readAt = at
                    asked = feeds
                    return@launch
                }
            }
            loading = true
            try {
                val all = withContext(Dispatchers.IO) { coroutineScope { feeds.map { async { lines.withPermit { runCatching { open(it.url).use { s -> readFeed(s, it) } }.onFailure { e -> Log.w("Hearth", "A feed didn't answer: ${e.javaClass.simpleName}") }.getOrNull() } } }.awaitAll() } }
                failed = all.all { it == null }
                if (!failed) {
                    // One that didn't answer keeps what it had.
                    val old = feeds.filterIndexed { i, _ -> all[i] == null }.map { it.url }
                    stories = mix(all.filterNotNull().flatten() + stories.filter { it.feed in old }, now).take(250)
                    readAt = now
                    asked = feeds
                    withContext(Dispatchers.IO) { runCatching { keep(now) } }
                }
            } finally {
                loading = false
            }
        }
    }

    /** What's at [address], if it's a feed or a site that has one. */
    suspend fun find(address: String): Feed? = withContext(Dispatchers.IO) {
        val url = address.trim().let { if (it.startsWith("http://")) it.replaceFirst("http", "https") else if ("://" in it) it else "https://$it" }
        fun at(url: String): Feed? = runCatching {
            var name = ""
            val feed = Feed.Known.firstOrNull { it.url == url } ?: Feed(URL(url).host.removePrefix("www."), url, Topic.Own)
            val some = open(url).use { readFeed(it, feed) { n -> name = n } }
            feed.takeIf { some.isNotEmpty() }?.takeIf { it.topic != Topic.Own } ?: feed.takeIf { some.isNotEmpty() }?.copy(name = name.replace('|', ' ').take(40).ifBlank { feed.name })
        }.getOrNull()
        at(url) ?: runCatching {
            // A page says where its feed is.
            val page = open(url).use { it.readNBytesOf(400_000) }.toString(Charsets.UTF_8)
            Regex("(?i)<link[^>]+type=[\"']application/(rss|atom)\\+xml[\"'][^>]*>").findAll(page).firstNotNullOfOrNull { link ->
                Regex("(?i)href=[\"']([^\"']+)[\"']").find(link.value)?.groupValues?.get(1)?.let { at(java.net.URI(url).resolve(it.replace("&amp;", "&")).toString()) }
            }
        }.getOrNull()
    }

    private fun java.io.InputStream.readNBytesOf(most: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val some = ByteArray(16_384)
        while (out.size() < most) {
            val n = read(some)
            if (n < 0) break
            out.write(some, 0, n)
        }
        return out.toByteArray()
    }

    private fun open(url: String): java.io.InputStream {
        var at = url
        // Android doesn't follow from one kind of connection to the other.
        repeat(4) {
            val c = URL(at).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.setRequestProperty("User-Agent", "Hearth")
            when (val code = c.responseCode) {
                200 -> return c.inputStream
                301, 302, 303, 307, 308 -> at = URL(URL(at), c.getHeaderField("Location") ?: error("Nowhere")).toString().replaceFirst("http://", "https://").also { c.disconnect() }
                else -> {
                    c.disconnect()
                    error("It answered $code")
                }
            }
        }
        error("It goes round and round")
    }

    /** A story's picture, no wider than [wide]. */
    suspend fun picture(url: String, wide: Int): ImageBitmap? {
        val key = "$wide $url"
        images[key]?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val name = MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }.take(40)
                val at = File(pictures, name)
                if (!at.exists()) lines.withPermit {
                    pictures.mkdirs()
                    val part = File(pictures, "$name.part")
                    open(url).use { from -> part.outputStream().use { from.copyTo(it) } }
                    part.renameTo(at)
                }
                val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(at.path, size)
                var less = 1
                while (size.outWidth / (less * 2) >= wide) less *= 2
                BitmapFactory.decodeFile(at.path, BitmapFactory.Options().apply { inSampleSize = less })?.also { it.prepareToDraw() }?.asImageBitmap()
            }.getOrNull()
        }?.also { images.put(key, it) }
    }

    fun known(url: String, wide: Int): ImageBitmap? = images["$wide $url"]

    private fun keep(now: Long) {
        file.writeText(
            JSONObject().put("at", now).put("stories", JSONArray(stories.map { s ->
                JSONObject().put("link", s.link).put("title", s.title).put("about", s.about).put("picture", s.picture).put("time", s.time).put("source", s.source).put("feed", s.feed).put("topic", s.topic.name)
            })).toString(),
        )
        // Pictures of stories that are gone can go too.
        pictures.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 4 * 86_400_000L }?.forEach { it.delete() }
    }

    private fun kept(): Pair<Long, List<Story>> {
        val o = JSONObject(file.readText())
        val a = o.getJSONArray("stories")
        return o.getLong("at") to (0 until a.length()).map { a.getJSONObject(it) }.map { s ->
            Story(s.getString("link"), s.getString("title"), s.getString("about"), s.optString("picture").ifEmpty { null }, s.getLong("time"), s.getString("source"), s.getString("feed"), Topic.valueOf(s.getString("topic")))
        }
    }
}
