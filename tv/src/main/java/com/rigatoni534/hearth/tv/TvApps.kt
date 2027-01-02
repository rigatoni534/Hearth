@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)

package com.rigatoni534.hearth.tv

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.KeyEvent.KEYCODE_DPAD_DOWN
import android.view.KeyEvent.KEYCODE_DPAD_LEFT
import android.view.KeyEvent.KEYCODE_DPAD_RIGHT
import android.view.KeyEvent.KEYCODE_DPAD_UP
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.apps.IconForm
import com.rigatoni534.hearth.hearth

/** Nothing scrolls by itself because of what's reached. The lists here do that, a whole row at a time. */
internal val StayPut = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = 0f
}

/** Where an arrow button goes, to the right and down, or null for any other. */
internal fun arrow(event: KeyEvent): Pair<Int, Int>? = when (event.nativeKeyEvent.keyCode) {
    KEYCODE_DPAD_LEFT -> -1 to 0
    KEYCODE_DPAD_RIGHT -> 1 to 0
    KEYCODE_DPAD_UP -> 0 to -1
    KEYCODE_DPAD_DOWN -> 0 to 1
    else -> null
}

/** How many apps are next to each other. */
private val TvState.columns get() = if (square) 8 else 5

/** Every app, sorted by name, by colour or by hand. */
@Composable
internal fun AppsTab() {
    val context = LocalContext.current
    val tv = context.tv
    val scheme = MaterialTheme.colorScheme
    val grid = rememberLazyGridState()
    var menu by remember { mutableStateOf<TvApp?>(null) }
    var moving by remember { mutableStateOf<String?>(null) }
    BackHandler(enabled = moving != null) { moving = null }
    Column(Modifier.fillMaxSize().padding(top = 14.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = SideRoom), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Text("Sort by", Modifier.padding(start = 4.dp, end = 6.dp), scheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
            Row(Modifier.focusRestorer().focusGroup(), Arrangement.spacedBy(8.dp)) {
                for (by in TvSort.entries) Pill(by.label, on = tv.sort == by, role = Role.RadioButton, height = 40.dp) { tv.sort = by }
            }
            Box(Modifier.weight(1f))
            Text(
                when {
                    moving != null -> "Move it with the arrows, then press OK"
                    tv.sort == TvSort.Custom -> "Hold OK on an app to move it"
                    else -> "Hold OK on an app for more"
                },
                color = if (moving != null) scheme.primary else scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge,
            )
        }
        AppGrid(tv.apps?.let { tv.sorted }, grid, Modifier.weight(1f), moving, onHold = { menu = it }, onMove = tv::moveApp) { if (moving != null) moving = null else context.open(it) }
    }
    LaunchedEffect(tv.sort) { if (moving == null) grid.scrollToItem(0) }
    menu?.let { app ->
        AppMenu(app, onMove = { tv.startMoving(); moving = app.key }) { menu = null }
    }
}

/**
 * The grid goes by what row the remote is in, and by nothing else: left and right never move it. The row
 * above stays in sight.
 */
@Composable
private fun AppGrid(
    apps: List<TvApp>?, grid: LazyGridState, modifier: Modifier, moving: String? = null, starred: List<String>? = null, first: FocusRequester? = null,
    onHold: ((TvApp) -> Unit)? = null, onMove: (Int, Int) -> Unit = { _, _ -> }, onClick: (TvApp) -> Unit,
) {
    if (apps == null) return Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { LoadingIndicator(Modifier.size(72.dp)) }
    var reached by remember { mutableStateOf<String?>(null) }
    val tv = LocalContext.current.tv
    val columns = tv.columns
    val names = LocalContext.current.hearth.prefs.appNames
    val row = apps.indexOfFirst { it.key == reached }.let { if (it < 0) -1 else it / columns }
    LaunchedEffect(row) { if (row >= 0) grid.animateScrollToItem((row - 1).coerceAtLeast(0) * columns) }
    CompositionLocalProvider(LocalBringIntoViewSpec provides StayPut) {
        LazyVerticalGrid(
            GridCells.Fixed(columns), modifier.fillMaxWidth().focusRestorer(), grid,
            contentPadding = PaddingValues(start = SideRoom, end = SideRoom, top = 16.dp, bottom = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(if (tv.square) 24.dp else 18.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(apps, key = { it.key }) { app ->
                val i = apps.indexOf(app)
                Column(Modifier.animateItem(), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                    AppCard(
                        app, Modifier.fillMaxWidth().then(if (i == 0 && first != null) Modifier.focusRequester(first) else Modifier).onFocusChanged { if (it.isFocused) reached = app.key },
                        moving = moving == app.key, starred = starred?.contains(app.key), onHold = onHold?.let { { it(app) } },
                        onKey = { e ->
                            val way = arrow(e)
                            if (moving != app.key || way == null) false else {
                                if (e.type == KeyEventType.KeyDown) step(i, apps.size, columns, way.first, way.second).let { if (it != i) onMove(i, it) }
                                true
                            }
                        },
                    ) { onClick(app) }
                    if (names) Text(app.name, color = if (reached == app.key) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** An app's banner, or its icon if the user likes those better. One without a banner gets its icon and its name. */
@Composable
internal fun AppCard(app: TvApp, modifier: Modifier, moving: Boolean = false, starred: Boolean? = null, onHold: (() -> Unit)? = null, onKey: ((KeyEvent) -> Boolean)? = null, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val tv = LocalContext.current.tv
    if (tv.square) {
        // One that keeps its own edges has the line around it, not on it.
        val own = app.form == IconForm.True
        return Reachable(
            onClick, modifier.aspectRatio(1f), grow = if (moving) 1.24f else 1.14f, color = if (moving) scheme.primaryContainer else Color.Transparent,
            shape = if (own) RoundedCornerShape(24) else app.form.shape, onHold = onHold, onKey = onKey,
        ) {
            app.icon?.let { Image(it, app.name, Modifier.fillMaxSize().padding(if (own) 6.dp else 0.dp)) }
            AppSigns(moving, starred)
        }
    }
    Reachable(onClick, modifier.aspectRatio(16f / 9f), grow = if (moving) 1.16f else 1.09f, color = if (moving) scheme.primaryContainer else scheme.surfaceContainerHighest, onHold = onHold, onKey = onKey) {
        if (app.banner != null) Image(app.banner, app.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Row(Modifier.padding(horizontal = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            app.icon?.let { Image(it, null, Modifier.size(36.dp)) }
            Text(app.name, Modifier.weight(1f, fill = false), scheme.onSurface, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        AppSigns(moving, starred)
    }
}

/** On top of an app: that it's being moved, or whether it's a favorite. */
@Composable
private fun BoxScope.AppSigns(moving: Boolean, starred: Boolean?) {
    val scheme = MaterialTheme.colorScheme
    if (moving) Sign(R.drawable.ic_move, scheme.primary, scheme.onPrimary, Modifier.align(Alignment.Center))
    else if (starred == true) Sign(R.drawable.ic_star, scheme.primary, scheme.onPrimary, Modifier.align(Alignment.TopEnd).padding(8.dp))
    else if (starred == false) Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.45f)))
}

@Composable
private fun Sign(icon: Int, color: Color, ink: Color, modifier: Modifier) =
    Box(modifier.size(28.dp).background(color, CircleShape), contentAlignment = Alignment.Center) { Icon(painterResource(icon), null, Modifier.size(18.dp), ink) }

/** A window over everything: the remote stays in it, and goes back to where it was afterwards. */
@Composable
internal fun Over(onGone: () -> Unit, content: @Composable () -> Unit) {
    val presses = LocalHomePresses.current
    val before = remember { presses }
    LaunchedEffect(presses) { if (presses != before) onGone() }
    val sounds = LocalContext.current.menuSounds
    // It's a window of its own, so it has to listen for itself.
    Dialog({ sounds.back(); onGone() }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) { Box(Modifier.heard(sounds), propagateMinConstraints = true) { content() } }
}

/** How often Home was pressed: that closes what's open. */
internal val LocalHomePresses = compositionLocalOf { 0 }

/** Gets the remote here as soon as it's there: what's in a list comes a little later. */
internal suspend fun FocusRequester.reach() {
    repeat(30) {
        withFrameNanos { }
        if (runCatching { requestFocus() }.getOrDefault(false)) return
    }
}

/** What can be done with [app]. */
@Composable
internal fun AppMenu(app: TvApp, onMove: () -> Unit, onGone: () -> Unit) = Over(onGone) {
    val context = LocalContext.current
    val tv = context.tv
    val scheme = MaterialTheme.colorScheme
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.reach() }
    Column(Modifier.width(340.dp).background(scheme.surfaceContainer, RoundedCornerShape(36.dp)).padding(20.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        Box(Modifier.width(150.dp).aspectRatio(16f / 9f), contentAlignment = Alignment.Center) {
            val banner = app.banner.takeIf { !tv.square }
            (banner ?: app.icon)?.let { Image(it, null, Modifier.fillMaxSize().then(if (banner != null) Modifier.clip(RoundedCornerShape(20.dp)).background(scheme.surfaceContainerHighest) else Modifier.padding(8.dp))) }
        }
        Text(app.name, Modifier.padding(bottom = 6.dp), scheme.onSurface, style = MaterialTheme.typography.titleLargeEmphasized, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val wide = Modifier.fillMaxWidth()
        Pill("Open", wide.focusRequester(first), R.drawable.ms_play_arrow_fill) { onGone(); context.open(app) }
        val on = app.key in tv.favorites
        Pill(if (on) "Remove from favorites" else "Add to favorites", wide, R.drawable.ic_star) { tv.toggleFavorite(app); onGone() }
        Pill("Move", wide, R.drawable.ic_move) { onGone(); onMove() }
        Pill("App info", wide, R.drawable.ms_info) {
            onGone()
            runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app.key, null))) }
        }
    }
}

/** All apps, to pick the favorites from. */
@Composable
internal fun FavoritesPicker(onGone: () -> Unit) = Over(onGone) {
    val tv = LocalContext.current.tv
    val scheme = MaterialTheme.colorScheme
    val first = remember { FocusRequester() }
    LaunchedEffect(tv.apps == null) { if (tv.apps != null) first.reach() }
    Column(Modifier.fillMaxSize().background(scheme.surface.copy(alpha = 0.96f)).padding(top = TopRoom)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = SideRoom), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("Pick your favorites", color = scheme.onSurface, style = MaterialTheme.typography.headlineMediumEmphasized)
            Text("OK adds or removes one. Back when you're done.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
        }
        AppGrid(tv.apps, rememberLazyGridState(), Modifier.weight(1f), starred = tv.favorites, first = first, onClick = tv::toggleFavorite)
    }
}
