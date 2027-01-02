@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.kyant.backdrop.Backdrop
import com.rigatoni534.hearth.HearthApp
import com.rigatoni534.hearth.apps.IconEntry
import com.rigatoni534.hearth.apps.componentOf
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.better.BetterView
import com.rigatoni534.hearth.together.PlayerWidget
import com.rigatoni534.hearth.together.Players
import com.rigatoni534.hearth.ui.outlined
import com.rigatoni534.hearth.seasons.Pick
import com.rigatoni534.hearth.weather.WeatherPane
import com.rigatoni534.hearth.weather.WeatherPlace
import com.rigatoni534.hearth.weather.WeatherWidget
import com.rigatoni534.hearth.weather.WeatherWidgets
import com.rigatoni534.hearth.widgets.WidgetPreview
import com.rigatoni534.hearth.widgets.WidgetView
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Everything on the pages and in the dock. What's in between lets touches through to the shapes. */
@Composable
fun HomeItems(dragging: Dragging, pages: Pages, players: Players, frost: Backdrop?, seconds: FloatState, modifier: Modifier = Modifier) {
    val hearth = LocalContext.current.hearth
    val layout = hearth.layout
    val lift = dragging.overHome
    val still = remember { mutableFloatStateOf(0f) }
    Box(modifier.fillMaxSize()) {
        // Not while it's only held, with its menu open.
        val fresh = (pages.count - 1).takeIf { pages.count > layout.pages }
        PagePanels(pages, dragging.grid, fresh, Modifier.fillMaxSize())
        // On a freeform page it lands right where it's held.
        dragging.spot?.let { spot -> if (lift != null && dragging.menu == null && spot.at == null) SpotOutline(spot, dragging, pages, hearth) }

        // The dock's empty places, filled by Hearth. One that's lifted is on its way to being the user's own.
        for ((slot, app) in hearth.picks.picks) key(app) {
            val entry = hearth.apps.find(app)
            if (entry != null && lift?.item?.key != app) {
                val item = HomeItem(-1L - slot, HomeItem.Kind.App, x = slot, key = app, place = HomeItem.Place.Dock)
                Placed(item, dragging, pages, lifted = false) {
                    val own = { layout.newId().let { item.copy(id = it) } }
                    AppIcon(
                        entry, { view, from -> hearth.apps.open(entry, view, from) },
                        onHold = { dragging.liftFromHome(own(), new = true) }, onMenu = { dragging.showMenu(own(), suggested = true) },
                        action = "Keep in the dock", onAction = { layout.place(own()) },
                        modifier = Modifier.fillMaxSize(), named = false, suggested = true, size = sizeIn(item.place, dragging, false),
                    )
                }
            }
        }

        val shown = if (lift?.new == true) layout.items + lift.item else layout.items
        for (item in shown) key(item.id) {
            val lifted = lift?.item?.id == item.id
            // The weather only moves on the page that's there to see.
            val seen by remember(item.page, item.place) { derivedStateOf { item.place == HomeItem.Place.Dock || pages.shows(item.page) } }
            Placed(item, dragging, pages, lifted) { Content(item, dragging, hearth, players, frost, lift, if (seen || lifted) seconds else still) }
        }
        dragging.resizing?.let { id -> layout.items.firstOrNull { it.id == id }?.let { Resizer(it, dragging, hearth) } }
    }
}

@Composable
private fun Content(item: HomeItem, dragging: Dragging, hearth: HearthApp, players: Players, frost: Backdrop?, lift: Lift.OverHome?, seconds: FloatState) {
    val named = item.place == HomeItem.Place.Grid && hearth.prefs.appNames
    val text = hearth.prefs.homeText
    val menu = { dragging.showMenu(item) }
    val hold = { dragging.liftFromHome(item) }
    val remove = { hearth.widgets.remove(item) }
    // Ones without a button of their own still say what can be done with them.
    val actions = Modifier.semantics { customActions = listOf(CustomAccessibilityAction("Remove") { remove(); true }) }
    when (item.kind) {
        HomeItem.Kind.App -> hearth.apps.find(item.key)?.let { app ->
            AppIcon(app, { view, from -> hearth.apps.open(app, view, from) }, hold, "Remove", remove, Modifier.fillMaxSize(), named, size = sizeIn(item.place, dragging, named), textSize = text, onMenu = menu)
        }
        HomeItem.Kind.Shortcut -> {
            val entry = hearth.shortcuts.find(item.key, item.label)
            AppIcon(entry, { _, from -> hearth.shortcuts.open(entry, from) }, hold, "Remove", remove, Modifier.fillMaxSize(), named, size = sizeIn(item.place, dragging, named), textSize = text, onMenu = menu)
        }
        HomeItem.Kind.Better -> {
            val held = actions.holdToLift(item, onHold = hold).padding(4.dp)
            val weather = WeatherWidgets.of(item.key)
            // A weather widget's label is the place it's about. Without one it's the home one.
            val where = if (weather == null) WeatherPlace.None else WeatherPlace.decode(item.label)?.takeIf { it != WeatherPlace.None } ?: hearth.weather.home.where
            if (weather == WeatherWidgets.Now) WeatherWidget(hearth.weather, where, hearth.prefs.weatherUnit, hearth.prefs.weatherPictures, hearth.prefs.weatherEffect, (hearth.prefs.season as? Pick.Always)?.it, frost, seconds, held)
            else if (weather != null) WeatherPane(weather, hearth.weather, where, hearth.prefs.weatherUnit, frost, held)
            else {
                val kind = hearth.betters.find(item.key)
                val player = kind?.takeIf { it.service != null }?.let { players.of(it.app) }
                if (player != null) PlayerWidget(player, frost, held) else BetterView(item, kind, frost, held)
            }
        }
        HomeItem.Kind.Widget ->
            // Nothing to show yet while it's being added.
            if (item.widget == 0) WidgetPreview((lift?.adding as? com.rigatoni534.hearth.widgets.Adding.Widget)?.info, Modifier.fillMaxSize().padding(4.dp))
            else WidgetView(item, dragging.rectOf(item).size, frost, actions.holdToLift(item, always = true, onHold = hold).padding(4.dp))
    }
}

/** How big icons are: the usual, or less when that many don't fit. */
@Composable
private fun sizeIn(place: HomeItem.Place, dragging: Dragging, named: Boolean): Dp = with(LocalDensity.current) {
    if (place == HomeItem.Place.Dock) (dragging.dock.width / LocalContext.current.hearth.layout.size.dock).toDp().minus(8.dp).coerceIn(28.dp, DockIconSize)
    else {
        val name = if (named) lineOf(LocalContext.current.hearth.prefs.homeText).toDp() + 10.dp else 8.dp
        minOf(dragging.cell.width.toDp() - 12.dp, dragging.cell.height.toDp() - name).coerceIn(28.dp, IconSize)
    }
}

/** Something in its place, or following the finger while it's [lifted]. It springs to wherever it belongs next. */
@Composable
private fun Placed(item: HomeItem, dragging: Dragging, pages: Pages, lifted: Boolean, content: @Composable () -> Unit) {
    val motion = MaterialTheme.motionScheme
    val home = dragging.rectOf(item)
    if (home.isEmpty) return
    fun held() = dragging.overHome?.let { dragging.finger - it.grab }
    val at = remember { Animatable(if (lifted) held() ?: home.topLeft else home.topLeft, Offset.VectorConverter) }
    val size = remember { Animatable(home.size, Size.VectorConverter) }
    val paged = item.place == HomeItem.Place.Grid
    fun half() = Offset(size.value.width / 2, size.value.height / 2)
    val grown = remember { Animatable(1f) }
    // While it's held it belongs to the screen, and not to a page that can move away.
    var loose by remember { mutableStateOf(lifted) }
    LaunchedEffect(lifted, home.topLeft, item.page, paged) {
        if (lifted) {
            if (!loose && paged) at.snapTo(pages.toScreen(at.value + half(), item.page) - half())
            loose = true
            launch { grown.animateTo(1.1f, motion.fastSpatialSpec()) }
            snapshotFlow { held() }.collect { if (it != null) at.snapTo(it) }
        } else {
            if (loose && paged) {
                at.snapTo(pages.fromScreen(at.value + half(), item.page) - half())
                // Just as big as it was under the finger.
                val seen = 1f + (grown.value - 1f) / item.w
                grown.snapTo(1f + item.w * (seen / pages.zoom - 1f))
            }
            loose = false
            launch { grown.animateTo(1f, motion.fastSpatialSpec()) }
            at.animateTo(home.topLeft, motion.defaultSpatialSpec())
        }
    }
    LaunchedEffect(home.size) { size.animateTo(home.size, motion.defaultSpatialSpec()) }
    Box(
        Modifier
            .zIndex(if (lifted || at.isRunning) 1f else 0f)
            .layout { measurable, limits ->
                val p = measurable.measure(limits)
                layout(p.width, p.height) {
                    // On a page that's away it isn't there at all, so it doesn't take any drawing.
                    if (loose || !paged || pages.shows(item.page)) {
                        val middle = Offset(p.width / 2f, p.height / 2f)
                        val to = if (loose || !paged) at.value else pages.toScreen(at.value + middle, item.page) - middle
                        p.placeWithLayer(to.x.roundToInt(), to.y.roundToInt())
                    }
                }
            }
            .exactly { size.value }
            .graphicsLayer {
                // Wide things grow less, so they don't leave the screen.
                val s = (1f + (grown.value - 1f) / item.w) * if (loose || !paged) 1f else pages.zoom
                scaleX = s
                scaleY = s
                if (lifted && dragging.overRemove) alpha = 0.5f
                if (!lifted) with(pages.arrival) {
                    // The dock has its own way in.
                    if (paged) bring(Offset((at.value.x + size.value.width / 2 - pages.middle.x) / pages.middle.x.coerceAtLeast(1f), (at.value.y + size.value.height / 2 - pages.middle.y) / pages.middle.y.coerceAtLeast(1f)))
                    else bringUp(0.04f + item.x * 0.02f)
                }
            },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Exactly [size] pixels, read while laying out, so a size that's moving doesn't start everything over. */
private fun Modifier.exactly(size: () -> Size) = layout { measurable, _ ->
    val s = size()
    val p = measurable.measure(Constraints.fixed(s.width.roundToInt().coerceAtLeast(0), s.height.roundToInt().coerceAtLeast(0)))
    layout(p.width, p.height) { p.place(0, 0) }
}

/** The colour that belongs to something: its icon's, or the theme's for Hearth's own. */
@Composable
private fun colorOf(item: HomeItem, hearth: HearthApp): Color {
    val entry: IconEntry? = when (item.kind) {
        HomeItem.Kind.Better -> return MaterialTheme.colorScheme.primary
        HomeItem.Kind.App -> hearth.apps.find(item.key)
        HomeItem.Kind.Shortcut -> hearth.shortcuts.find(item.key, item.label).takeIf { it.icon != null } ?: hearth.apps.ofPackage(item.key.substringBefore('/'))
        HomeItem.Kind.Widget -> hearth.apps.ofPackage(componentOf(item.key)?.packageName)
    }
    return outlineOf(entry)
}

/** A thick line around the place where it lands when it's let go. */
@Composable
private fun SpotOutline(spot: HomeItem, dragging: Dragging, pages: Pages, hearth: HearthApp) {
    val color = colorOf(spot, hearth)
    // Not Placed: that one would follow the finger, and this is where it's going.
    val home = dragging.rectOf(spot)
    val at = remember { Animatable(home.topLeft, Offset.VectorConverter) }
    val motion = MaterialTheme.motionScheme
    LaunchedEffect(home.topLeft) { at.animateTo(home.topLeft, motion.fastSpatialSpec()) }
    val paged = spot.place == HomeItem.Place.Grid
    Box(
        Modifier.offset {
            val half = Offset(home.width / 2, home.height / 2)
            val to = if (paged) pages.middle + (at.value + half - pages.middle) * pages.zoom - half else at.value
            IntOffset(to.x.roundToInt(), to.y.roundToInt())
        }.exactly { home.size }.graphicsLayer {
            scaleX = if (paged) pages.zoom else 1f
            scaleY = scaleX
        },
    ) {
        if (spot.isIcon) {
            val named = spot.place == HomeItem.Place.Grid && hearth.prefs.appNames
            val form = hearth.apps.find(spot.key)?.takeIf { spot.kind == HomeItem.Kind.App }?.form ?: hearth.prefs.iconForm
            IconAndName(if (named) "" else null, Modifier.fillMaxSize(), hearth.prefs.homeText) { Box(Modifier.size(sizeIn(spot.place, dragging, named)).outlined(color, form.shape, 4.dp)) }
        } else {
            Box(Modifier.fillMaxSize().padding(4.dp).outlined(color, RoundedCornerShape(28.dp), 4.dp))
        }
    }
}

/** A line around a widget with a handle on each side that can move. Touching anything else puts it away. */
@Composable
private fun Resizer(item: HomeItem, dragging: Dragging, hearth: HearthApp) {
    val motion = MaterialTheme.motionScheme
    val color = colorOf(item, hearth)
    val home = dragging.rectOf(item)
    val at = remember { Animatable(home.topLeft, Offset.VectorConverter) }
    val size = remember { Animatable(home.size, Size.VectorConverter) }
    LaunchedEffect(home) { at.animateTo(home.topLeft, motion.fastSpatialSpec()) }
    LaunchedEffect(home) { size.animateTo(home.size, motion.fastSpatialSpec()) }
    val limits = remember(item.id) { hearth.widgets.limits(item) }
    val free = hearth.layout.isFree(item)
    Box(
        Modifier.zIndex(2f).fillMaxSize().pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown()
                waitForUpOrCancellation()
                dragging.resizing = null
            }
        },
    )
    Box(Modifier.zIndex(3f).offset { IntOffset(at.value.x.roundToInt(), at.value.y.roundToInt()) }.exactly { size.value }) {
        Box(Modifier.fillMaxSize().padding(4.dp).outlined(color, RoundedCornerShape(28.dp), 4.dp))
        if (limits.w.first != limits.w.last) {
            Handle(item, dragging, hearth, color, Alignment.CenterStart) { from, by, cell -> if (free) pull(from, limits, dragging, left = by.x) else side(from, limits, hearth.layout.size, left = (by.x / cell.width).roundToInt()) }
            Handle(item, dragging, hearth, color, Alignment.CenterEnd) { from, by, cell -> if (free) pull(from, limits, dragging, right = by.x) else side(from, limits, hearth.layout.size, right = (by.x / cell.width).roundToInt()) }
        }
        if (limits.h.first != limits.h.last) {
            Handle(item, dragging, hearth, color, Alignment.TopCenter) { from, by, cell -> if (free) pull(from, limits, dragging, top = by.y) else side(from, limits, hearth.layout.size, top = (by.y / cell.height).roundToInt()) }
            Handle(item, dragging, hearth, color, Alignment.BottomCenter) { from, by, cell -> if (free) pull(from, limits, dragging, bottom = by.y) else side(from, limits, hearth.layout.size, bottom = (by.y / cell.height).roundToInt()) }
        }
    }
}

/** [from] on a freeform page, with its sides moved by this many pixels. */
private fun pull(from: HomeItem, limits: com.rigatoni534.hearth.widgets.Widgets.Limits, dragging: Dragging, left: Float = 0f, top: Float = 0f, right: Float = 0f, bottom: Float = 0f): HomeItem {
    val grid = dragging.grid
    val cell = dragging.cell
    val old = dragging.rectOf(from).translate(-grid.left, -grid.top)
    val leastW = minOf(limits.w.first * cell.width, old.width)
    val leastH = minOf(limits.h.first * cell.height, old.height)
    val l = (old.left + left).coerceIn(0f, old.right - leastW)
    val t = (old.top + top).coerceIn(0f, old.bottom - leastH)
    val r = (old.right + right).coerceIn(old.left + leastW, maxOf(grid.width, old.left + leastW))
    val b = (old.bottom + bottom).coerceIn(old.top + leastH, maxOf(grid.height, old.top + leastH))
    val w = ((r - l) / cell.width).roundToInt().coerceAtLeast(1)
    val h = ((b - t) / cell.height).roundToInt().coerceAtLeast(1)
    return from.copy(
        at = Spot(l / grid.width, t / grid.height, (r - l) / grid.width, (b - t) / grid.height), w = w, h = h,
        x = (l / cell.width).roundToInt().coerceAtLeast(0), y = (t / cell.height).roundToInt().coerceAtLeast(0),
    )
}

/** [from] with its sides moved by this many cells, as far as [limits] and the grid let it. */
private fun side(from: HomeItem, limits: com.rigatoni534.hearth.widgets.Widgets.Limits, size: GridSize, left: Int = 0, top: Int = 0, right: Int = 0, bottom: Int = 0): HomeItem {
    val w = (from.w - left + right).coerceIn(limits.w.first, minOf(limits.w.last, if (left != 0) from.x + from.w else size.columns - from.x))
    val h = (from.h - top + bottom).coerceIn(limits.h.first, minOf(limits.h.last, if (top != 0) from.y + from.h else size.rows - from.y))
    return from.copy(x = if (left != 0) from.x + from.w - w else from.x, y = if (top != 0) from.y + from.h - h else from.y, w = w, h = h)
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.Handle(
    item: HomeItem, dragging: Dragging, hearth: HearthApp, color: Color, where: Alignment, moved: (HomeItem, Offset, Size) -> HomeItem,
) {
    val now by rememberUpdatedState(item)
    val sideways = where == Alignment.CenterStart || where == Alignment.CenterEnd
    Box(
        Modifier.align(where).size(48.dp).pointerInput(item.id) {
            var from = now
            var by = Offset.Zero
            detectDragGestures(
                onDragStart = { from = now; by = Offset.Zero },
                onDragEnd = hearth.layout::save, onDragCancel = hearth.layout::save,
            ) { change, d ->
                change.consume()
                by += d
                hearth.layout.resize(moved(from, by, dragging.cell))
            }
        },
        // On the line, and not half off the screen.
        contentAlignment = where,
    ) { Box(Modifier.size(if (sideways) 14.dp else 40.dp, if (sideways) 40.dp else 14.dp).background(color, CircleShape)) }
}
