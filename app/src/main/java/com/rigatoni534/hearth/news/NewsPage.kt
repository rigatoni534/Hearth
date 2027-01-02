@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.news

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.rigatoni534.hearth.Prefs
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.ui.frosted
import com.rigatoni534.hearth.ui.softTop
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Hearth's own news, on the same glass as everything else. [pad] is where the phone's bars are. [here]: it's in front. */
@Composable
fun NewsPage(frost: Backdrop?, here: Boolean, pad: PaddingValues, onFeeds: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val news = context.hearth.news
    val prefs = context.hearth.prefs
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val shape = RoundedCornerShape(32.dp)
    val feeds = prefs.feeds
    LaunchedEffect(feeds) { news.warm() }
    LaunchedEffect(here, feeds) { if (here) news.refresh() }
    var topic by remember { mutableStateOf<Topic?>(null) }
    val topics = remember(feeds) { Topic.entries.filter { t -> feeds.any { it.topic == t } } }
    if (topic != null && topic !in topics) topic = null
    val shown = remember(news.stories, topic) { news.stories.filter { topic == null || it.topic == topic } }
    val now = remember(news.stories, here) { System.currentTimeMillis() / 1000 }
    val grid = rememberLazyStaggeredGridState()
    LaunchedEffect(topic) { grid.scrollToItem(0) }
    Column(
        modifier.fillMaxSize().padding(pad).padding(horizontal = 12.dp, vertical = 8.dp).frosted(frost, shape, scheme.surfaceContainer, popup = true).clip(shape)
            // What's under it isn't touched through it.
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("News", style = type.headlineMediumEmphasized, color = scheme.onSurface)
                Text(LocalDate.now().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)), style = type.bodyMedium, color = scheme.onSurfaceVariant)
            }
            if (feeds.isNotEmpty()) {
                if (news.loading) Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { LoadingIndicator(Modifier.size(36.dp)) }
                else RoundIcon(R.drawable.ms_restart_alt, "Look for news") { news.refresh(force = true) }
                RoundIcon(R.drawable.ms_filter_list, "Pick your news", onFeeds)
            }
        }
        if (feeds.isEmpty()) return@Column FirstPick(prefs)
        if (topics.size > 1) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            for (one in listOf(null) + topics) FilterChip(one == topic, { topic = one }, { Text(one?.label ?: "All") }, shape = CircleShape)
        }
        if (shown.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
            if (!news.loading) Text(if (news.failed) "No connection" else "Nothing new", style = type.titleMedium, color = scheme.onSurfaceVariant)
        } else LazyVerticalStaggeredGrid(
            StaggeredGridCells.Adaptive(320.dp), Modifier.weight(1f).fillMaxWidth().softTop { grid.canScrollBackward }, grid,
            contentPadding = PaddingValues(12.dp), verticalItemSpacing = 8.dp, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Every few there's a big one, if it has a picture to show.
            itemsIndexed(shown, key = { _, s -> s.link }) { i, story -> if (i % 5 == 0 && story.picture != null) Big(story, now) else Small(story, now) }
            item(span = StaggeredGridItemSpan.FullLine) {
                Text("That's all. From ${feeds.size} ${if (feeds.size == 1) "feed" else "feeds"}", Modifier.fillMaxWidth().padding(12.dp), scheme.onSurfaceVariant, style = type.bodySmall, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun RoundIcon(icon: Int, name: String, onClick: () -> Unit) = Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
    Icon(painterResource(icon), name, Modifier.size(24.dp), MaterialTheme.colorScheme.onSurface)
}

/** The first time, before any site is asked for anything. */
@Composable
private fun FirstPick(prefs: Prefs) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    var picked by remember { mutableStateOf(setOf(Topic.Top)) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
        Text("What do you like?", style = type.headlineSmallEmphasized, color = scheme.onSurface)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (one in Topic.entries - Topic.Own - Topic.Languages) FilterChip(one in picked, { picked = if (one in picked) picked - one else picked + one }, { Text(one.label) }, shape = CircleShape)
        }
        Text("The stories come straight from the news sites. You can change which ones any time, add your own, or follow anything you like.", style = type.bodyMedium, color = scheme.onSurfaceVariant)
        // Two of each is plenty to start with.
        Button({ prefs.feeds = picked.flatMap { t -> Feed.Known.filter { it.topic == t }.take(2) } }, ButtonDefaults.shapes(), Modifier.fillMaxWidth().height(56.dp), enabled = picked.isNotEmpty()) { Text("Show my news", style = type.titleMedium) }
    }
}

@Composable
private fun Big(story: Story, now: Long) = Card(story) {
    Column {
        Cover(story, Modifier.fillMaxWidth().aspectRatio(16 / 9f).clip(RoundedCornerShape(20.dp)), 800)
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
            Text(story.title, style = MaterialTheme.typography.titleLargeEmphasized, color = MaterialTheme.colorScheme.onSurface, maxLines = 4, overflow = TextOverflow.Ellipsis)
            From(story, now)
        }
    }
}

@Composable
private fun Small(story: Story, now: Long) = Card(story) {
    Row(Modifier.padding(12.dp), Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f).padding(start = 4.dp), Arrangement.spacedBy(6.dp)) {
            Text(story.title, style = MaterialTheme.typography.titleMediumEmphasized, color = MaterialTheme.colorScheme.onSurface, maxLines = 4, overflow = TextOverflow.Ellipsis)
            From(story, now)
        }
        if (story.picture != null) Cover(story, Modifier.size(88.dp).clip(RoundedCornerShape(16.dp)), 320)
    }
}

@Composable
private fun Card(story: Story, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val color = MaterialTheme.colorScheme.surfaceContainerHigh
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)).clickable(role = Role.Button) { read(context, story, color.toArgb()) }.padding(4.dp)) { content() }
}

@Composable
private fun From(story: Story, now: Long) = Text("${story.source}  ·  ${ago(story.time, now)}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
private fun Cover(story: Story, modifier: Modifier, wide: Int) {
    val news = LocalContext.current.hearth.news
    val url = story.picture ?: return
    val first = remember(url) { news.known(url, wide) }
    val image by produceState(first, url) { if (value == null) value = news.picture(url, wide) }
    val seen by animateFloatAsState(if (image == null) 0f else 1f, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "picture")
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f))) {
        image?.let { Image(it, null, Modifier.fillMaxSize().graphicsLayer { alpha = if (first != null) 1f else seen }, contentScale = ContentScale.Crop) }
    }
}

/** In the user's browser, as a page over the homescreen where it can do that. */
private fun read(context: Context, story: Story, color: Int) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(story.link))
        .putExtras(Bundle().apply { putBinder("android.support.customtabs.extra.SESSION", null) })
        .putExtra("android.support.customtabs.extra.TOOLBAR_COLOR", color).putExtra("android.support.customtabs.extra.TITLE_VISIBILITY", 1)
    if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

/** What the swipe is going to open, coming in from the side with the finger. */
@Composable
fun SideHint(far: () -> Float, frost: Backdrop?, modifier: Modifier = Modifier, icon: @Composable (Dp) -> Unit) {
    val shape = RoundedCornerShape(topEnd = 44.dp, bottomEnd = 44.dp)
    Box(
        modifier.graphicsLayer {
            val f = far()
            translationX = (f - 1f) * size.width
            alpha = (f * 3).coerceAtMost(1f)
        }.width(96.dp).height(88.dp).frosted(frost, shape, MaterialTheme.colorScheme.surfaceContainerHigh).clip(shape),
        contentAlignment = Alignment.Center,
    ) { icon(56.dp) }
}
