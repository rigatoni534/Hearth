@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.settings

import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rigatoni534.hearth.HearthApp
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.home.IconImage
import com.rigatoni534.hearth.news.Beside
import com.rigatoni534.hearth.news.Feed
import com.rigatoni534.hearth.news.Topic
import com.rigatoni534.hearth.news.readOpml
import com.rigatoni534.hearth.news.writeOpml
import com.rigatoni534.hearth.panels.groupShape
import com.rigatoni534.hearth.ui.Choices
import com.rigatoni534.hearth.ui.SearchField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Which(val label: String) { Nothing("Nothing"), News("News"), App("An app") }

/** What's left of the first page, and the news that's in it. */
@Composable
internal fun NewsPart(hearth: HearthApp) {
    val prefs = hearth.prefs
    val now = when (prefs.beside) {
        Beside.Nothing -> Which.Nothing
        Beside.News -> Which.News
        else -> Which.App
    }
    var which by rememberSaveable { mutableStateOf(now) }
    Block(0, 1) {
        BlockTitle(R.drawable.ic_pages, "Left of your first page")
        Choices(Which.entries, which, { it.label }, {
            which = it
            if (it == Which.Nothing) prefs.beside = Beside.Nothing
            if (it == Which.News) prefs.beside = Beside.News
        })
        Text(
            when (which) {
                Which.Nothing -> "Your first page is the first one"
                Which.News -> "Hearth's own, on your glass and in front of your wallpaper. Swipe right from your first page."
                Which.App -> "Swipe right from your first page to open it"
            },
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (which == Which.App) AppsPart(hearth)
    if (which == Which.News) {
        YourFeeds(hearth)
        KnownFeeds(hearth)
    }
}

@Composable
internal fun Title(text: String) = Text(text, Modifier.padding(start = 16.dp, top = 20.dp, bottom = 6.dp), MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmallEmphasized)

@Composable
private fun AppsPart(hearth: HearthApp) {
    val context = LocalContext.current
    val prefs = hearth.prefs
    val scheme = MaterialTheme.colorScheme
    val pages = remember {
        (Beside.all(context) + Beside.Google).distinct().mapNotNull { name ->
            runCatching { context.packageManager.getApplicationInfo(name, PackageManager.MATCH_ALL).loadLabel(context.packageManager).toString() }.getOrNull()?.let { name to it }
        }
    }
    if (pages.isNotEmpty()) {
        Title("Made for homescreens")
        pages.forEachIndexed { i, (name, label) ->
            val google = name == Beside.Google
            Setting(
                i, pages.size, { hearth.apps.ofPackage(name)?.let { IconImage(it, size = 40.dp) } ?: Box(Modifier.size(40.dp)) }, if (google) "Google Discover" else label,
                if (google) "Google lets Discover slide in only on homescreens that came with the phone. If yours says no, the swipe opens the Google app, with Discover in it." else "Slides in over your homescreen",
                prefs.beside == Beside.Over(name),
            ) { prefs.beside = Beside.Over(name) }
        }
    }
    Title("Any app")
    LazyRow(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(scheme.surfaceContainerHigh).padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp)) {
        items(hearth.apps.apps.filter { !hearth.apps.isHearth(it) }, key = { it.key }) { app ->
            val on = prefs.beside == Beside.App(app.key)
            Column(
                Modifier.width(84.dp).clip(RoundedCornerShape(20.dp)).background(if (on) scheme.primaryContainer else scheme.surfaceContainerHigh).selectable(on, role = Role.RadioButton) { prefs.beside = Beside.App(app.key) }.padding(8.dp),
                Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
            ) {
                IconImage(app, size = 48.dp)
                Text(app.label, style = MaterialTheme.typography.labelMedium, color = if (on) scheme.onPrimaryContainer else scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
        }
    }
}

/** What's typed is an address, and not something to follow. */
internal fun isAddress(text: String) = text.trim().let { "://" in it || Regex("[\\w-]+(\\.[\\w-]+)+(/.*)?").matches(it) }

/** The ones the user added: sites, things they follow, and what came from another reader. */
@Composable
private fun YourFeeds(hearth: HearthApp) {
    val context = LocalContext.current
    val news = hearth.news
    val prefs = hearth.prefs
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val focus = LocalFocusManager.current
    var text by rememberSaveable { mutableStateOf("") }
    var looking by remember { mutableStateOf(false) }
    var said by remember { mutableStateOf("") }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val found = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openInputStream(uri)?.use(::readOpml) }.getOrNull() }.orEmpty()
            news.add(found)
            said = if (found.isEmpty()) "There are no feeds in that file" else "Added ${found.size} ${if (found.size == 1) "feed" else "feeds"}"
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/xml")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(writeOpml(prefs.feeds).toByteArray()) } }.getOrNull() != null }
            said = if (ok) "Saved" else "That didn't work"
        }
    }

    fun go() {
        val what = text.trim()
        if (what.length < 2 || looking) return
        focus.clearFocus()
        if (!isAddress(what)) {
            news.add(listOf(Feed.about(what)))
            said = "You follow \"$what\" now"
            text = ""
            return
        }
        looking = true
        said = ""
        scope.launch {
            val found = news.find(what)
            looking = false
            if (found == null) said = "There's no feed there. Some sites don't have one, but you can follow their name instead."
            else {
                news.add(listOf(found))
                said = "Added ${found.name}"
                text = ""
            }
        }
    }

    Title("Yours")
    val own = prefs.ownFeeds
    val rows = own.size + 1
    Block(0, rows) {
        SearchField(text, "A site, or anything you like", { text = it }, ::go, Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            if (text.trim().length >= 2) Button(::go, ButtonDefaults.shapes(), Modifier.weight(1f).height(48.dp), enabled = !looking) {
                if (looking) LoadingIndicator(Modifier.size(28.dp)) else Text(if (isAddress(text)) "Add this site" else "Follow \"${text.trim()}\"", maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else {
                FilledTonalButton({ open.launch(arrayOf("*/*")) }, ButtonDefaults.shapes(), Modifier.weight(1f)) { Text("Import") }
                FilledTonalButton({ save.launch("hearth-feeds.opml") }, ButtonDefaults.shapes(), Modifier.weight(1f), enabled = prefs.feeds.isNotEmpty()) { Text("Export") }
            }
        }
        Text(
            said.ifEmpty { "Type a site's address to get its feed, or a team, a band, a city, anything, to follow it with Google News. Import takes an OPML file from another reader." },
            style = type.bodyMedium, color = scheme.onSurfaceVariant,
        )
    }
    own.forEachIndexed { i, feed -> FeedRow(hearth, feed, i + 1, rows, if (feed.followed) "Followed with Google News" else feed.url.substringAfter("://").removePrefix("www.")) { news.remove(feed) } }
}

@Composable
private fun KnownFeeds(hearth: HearthApp) {
    val feeds = hearth.prefs.feeds
    var topic by rememberSaveable { mutableStateOf(Topic.Top) }
    Title("Pick from ${Feed.Known.size}")
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 4.dp), Arrangement.spacedBy(8.dp)) {
        for (one in Topic.entries - Topic.Own) {
            val on = feeds.count { it.topic == one }
            FilterChip(one == topic, { topic = one }, { Text(if (on > 0) "${one.label} · $on" else one.label) }, shape = CircleShape)
        }
    }
    val some = Feed.Known.filter { it.topic == topic }
    some.forEachIndexed { i, feed -> FeedRow(hearth, feed, i, some.size, feed.url.substringAfter("://").substringBefore('/').removePrefix("www.").removePrefix("feeds.").removePrefix("rss."), null) }
}

@Composable
private fun FeedRow(hearth: HearthApp, feed: Feed, i: Int, n: Int, about: String, onRemove: (() -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    val prefs = hearth.prefs
    val on = prefs.feeds.any { it.url == feed.url }
    Row(
        Modifier.fillMaxWidth().clip(groupShape(i, n)).background(scheme.surfaceContainerHigh)
            .selectable(on, role = Role.Switch) { prefs.feeds = if (on) prefs.feeds.filter { it.url != feed.url } else prefs.feeds + feed }
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(feed.name, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(about, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onRemove != null) IconButton(onRemove) { Icon(painterResource(R.drawable.ic_delete), "Remove ${feed.name}", Modifier.size(22.dp), scheme.onSurfaceVariant) }
        Switch(on, null)
    }
}
