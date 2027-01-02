@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.home

import android.graphics.Rect
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.apps.AppEntry
import com.rigatoni534.hearth.apps.AppStore
import com.rigatoni534.hearth.apps.Profile
import com.rigatoni534.hearth.apps.Looks
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.ui.Choices
import com.rigatoni534.hearth.ui.Grip
import com.rigatoni534.hearth.ui.SearchField
import com.rigatoni534.hearth.ui.softTop
import com.rigatoni534.hearth.ui.frosted
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** How far the tray is up: 0 is away, 1 is all the way. It follows the finger, then springs to either end. */
@Stable
class TrayState(private val scope: CoroutineScope, private val spring: AnimationSpec<Float>) {
    var open by mutableFloatStateOf(0f)
        private set
    var height = 1f

    /** Where it's headed, or where it is. */
    var wanted by mutableStateOf(false)
        private set
    private var moving: Job? = null

    /** Moves along with the finger. Gives back how much of it was used. */
    fun drag(by: Float): Float {
        moving?.cancel()
        val before = open
        open = (open - by / height).coerceIn(0f, 1f)
        return (before - open) * height
    }

    fun letGo(velocity: Float) {
        val fast = height * 0.4f
        val up = when {
            velocity < -fast -> true
            velocity > fast -> false
            // A bit of a pull is enough, whichever way it's going.
            else -> if (wanted) open > 0.8f else open > 0.2f
        }
        goTo(up, -velocity / height)
    }

    fun show() = goTo(true)
    fun close() = goTo(false)

    /** Closes it without anyone seeing. */
    fun closeNow() {
        moving?.cancel()
        wanted = false
        open = 0f
    }

    private fun goTo(up: Boolean, velocity: Float = 0f) {
        moving?.cancel()
        wanted = up
        moving = scope.launch {
            animate(open, if (up) 1f else 0f, velocity, spring) { value, _ -> open = value.coerceIn(0f, 1f) }
        }
    }
}

/** Pulling down on a list that's at its top brings the whole tray down. */
class PullDown(private val tray: TrayState) : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
        if (tray.open < 1f && source == NestedScrollSource.UserInput) Offset(0f, tray.drag(available.y)) else Offset.Zero

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        if (available.y > 0f && source == NestedScrollSource.UserInput) Offset(0f, tray.drag(available.y)) else Offset.Zero

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (tray.open >= 1f) return Velocity.Zero
        tray.letGo(available.y)
        return available
    }
}

@Composable
fun AppTray(tray: TrayState, dragging: Dragging, frost: Backdrop?, modifier: Modifier = Modifier) {
    val hearth = LocalContext.current.hearth
    val layout = hearth.layout
    val apps = hearth.apps
    val away by remember { derivedStateOf { tray.open == 0f } }
    val scheme = MaterialTheme.colorScheme
    val sheet = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    var query by remember { mutableStateOf("") }
    var profile by remember { mutableStateOf<Profile?>(null) }
    val here = apps.profiles.firstOrNull { it.serial == profile?.serial } ?: apps.profiles.firstOrNull()
    val sorted by remember { derivedStateOf { sortedFor(layout, apps, hearth.looks) } }
    val shown = remember(sorted, query, here) { search(sorted.filter { here == null || it.userSerial == here.serial }, query) }
    val grid = rememberLazyGridState()
    val corner = remember { arrayOf(Offset.Zero) }
    val focus = LocalFocusManager.current
    val view = LocalView.current

    val pull = remember { PullDown(tray) }

    LaunchedEffect(layout.sort, query, here) { grid.scrollToItem(0) }
    LaunchedEffect(tray.wanted) { if (!tray.wanted) focus.clearFocus() }
    // The next time it opens, it starts over.
    LaunchedEffect(away) {
        if (away) {
            query = ""
            profile = null
            grid.scrollToItem(0)
        }
    }

    // Only the whole list has an order of its own to change. Anything that's found goes to the homescreen.
    val canSort = layout.sort == TraySort.Custom && query.isBlank()
    SideEffect { dragging.canSort = canSort }
    val latest by rememberUpdatedState(shown)
    DisposableEffect(dragging) {
        dragging.onMoveInTray = { app, at ->
            val local = at - corner[0]
            val over = grid.layoutInfo.visibleItemsInfo.firstOrNull {
                local.x >= it.offset.x && local.x < it.offset.x + it.size.width && local.y >= it.offset.y && local.y < it.offset.y + it.size.height
            }?.let { latest.getOrNull(it.index) }
            if (over != null && over.key != app.key) {
                // The list follows its first item around. Hold it where it is instead.
                grid.requestScrollToItem(grid.firstVisibleItemIndex, grid.firstVisibleItemScrollOffset)
                val keys = sorted.map { it.key }
                layout.moveInTray(keys, keys.indexOf(app.key), keys.indexOf(over.key))
            }
        }
        onDispose { dragging.onMoveInTray = null }
    }
    // Held near an end while it's being moved, the list scrolls on.
    val reordering = dragging.lift is Lift.InTray && canSort
    LaunchedEffect(reordering) {
        if (!reordering) return@LaunchedEffect
        val height = grid.layoutInfo.viewportSize.height.toFloat()
        val edge = height * 0.12f
        while (true) {
            withFrameNanos { }
            val y = dragging.finger.y - corner[0].y
            val step = when {
                y < edge -> -(edge - y)
                y > height - edge -> y - (height - edge)
                else -> 0f
            }
            if (step != 0f && grid.scrollBy((step / edge).coerceIn(-1f, 1f) * height * 0.012f) != 0f) {
                (dragging.lift as? Lift.InTray)?.let { dragging.onMoveInTray?.invoke(it.app, dragging.finger) }
            }
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .offset { IntOffset(0, ((1f - tray.open) * tray.height).toInt()) }
            // Only while it's there to see: blurring takes work.
            .then(if (away) Modifier else Modifier.frosted(frost, sheet, scheme.surfaceContainer).clip(sheet))
            // Nothing behind it gets touched.
            .pointerInput(Unit) { }
            .then(if (away) Modifier.clearAndSetSemantics { } else Modifier)
            .statusBarsPadding(),
    ) {
        Grip(Modifier.align(Alignment.CenterHorizontally))
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            SortButton(layout.sort, layout::sortBy)
            SearchField(
                query, "Search apps", { query = it },
                onGo = { shown.firstOrNull()?.takeIf { query.isNotBlank() }?.let { apps.open(it, view, Rect(0, 0, view.width, view.height)) } },
                Modifier.weight(1f),
            )
        }
        if (here != null && apps.profiles.size > 1) {
            Choices(apps.profiles, here, { it.name }, { profile = it }, Modifier.padding(horizontal = 16.dp).padding(top = 8.dp))
        }
        LazyVerticalGrid(
            GridCells.Adaptive(80.dp),
            Modifier.fillMaxWidth().weight(1f).softTop { grid.canScrollBackward }.onGloballyPositioned { corner[0] = it.positionInRoot() }.nestedScroll(pull),
            grid,
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp, top = 12.dp,
                bottom = WindowInsets.navigationBars.union(WindowInsets.ime).asPaddingValues().calculateBottomPadding() + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (shown.isEmpty() && query.isNotBlank()) item(span = { GridItemSpan(maxLineSpan) }) {
                Text("No apps called “$query”", Modifier.padding(32.dp), scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            }
            items(shown, key = { it.key }) { app ->
                val lifted = (dragging.lift as? Lift.InTray)?.app?.key == app.key
                AppIcon(
                    app, { from, at -> apps.open(app, from, at) },
                    onHold = {
                        focus.clearFocus()
                        dragging.liftFromTray(app)
                    },
                    textSize = hearth.prefs.trayText,
                    action = "Add to homescreen",
                    onAction = { layout.roomFor(HomeItem(layout.newId(), HomeItem.Kind.App, key = app.key))?.let(layout::place) },
                    // The lifted one is drawn over everything (see LiftedIcon). This keeps its place.
                    modifier = Modifier.animateItem().fillMaxWidth().padding(vertical = 8.dp).graphicsLayer { alpha = if (lifted) 0f else 1f },
                )
            }
        }
    }
}

private fun sortedFor(layout: HomeLayout, store: AppStore, looks: Looks): List<AppEntry> {
    val shown = store.apps.filterNot { looks.of(it.key).hidden }
    return when (layout.sort) {
        TraySort.Name -> shown
        TraySort.Color -> shown.sortedBy { it.rainbow }
        TraySort.Custom -> {
            val place = layout.order.withIndex().associate { it.value to it.index }
            shown.sortedBy { place[it.key] ?: Int.MAX_VALUE }
        }
    }
}

/** The apps with [query] in their name: the ones that start with it first, then ones with a word that does. */
private fun search(apps: List<AppEntry>, query: String): List<AppEntry> {
    val q = query.trim()
    if (q.isEmpty()) return apps
    fun rank(name: String) = when {
        name.startsWith(q, ignoreCase = true) -> 0
        name.split(' ', '-', '.').any { it.startsWith(q, ignoreCase = true) } -> 1
        name.replace(" ", "").contains(q.replace(" ", ""), ignoreCase = true) -> 2
        else -> 3
    }
    return apps.map { it to rank(it.label) }.filter { it.second < 3 }.sortedBy { it.second }.map { it.first }
}

@Composable
private fun SortButton(sort: TraySort, onSort: (TraySort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilledTonalIconButton(onClick = { open = true }, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(52.dp)) {
            Icon(painterResource(R.drawable.ms_filter_list), "Sort: ${sort.label}")
        }
        DropdownMenu(open, { open = false }, shape = RoundedCornerShape(20.dp), containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
            for (by in TraySort.entries) DropdownMenuItem(
                text = { Text(by.label) },
                onClick = {
                    onSort(by)
                    open = false
                },
                trailingIcon = { if (by == sort) Icon(painterResource(R.drawable.ms_check), "Picked") },
            )
        }
    }
}
