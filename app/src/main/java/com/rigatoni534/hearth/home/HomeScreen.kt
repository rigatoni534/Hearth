@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.home

import com.rigatoni534.hearth.wallpaper.rememberPicture
import com.rigatoni534.hearth.wallpaper.SeeThrough
import com.rigatoni534.hearth.wallpaper.LocalOnBack
import com.rigatoni534.hearth.wallpaper.BackView
import com.rigatoni534.hearth.wallpaper.Back
import android.content.Intent
import android.util.SizeF
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.news.NewsPage
import com.rigatoni534.hearth.panels.AddWidget
import com.rigatoni534.hearth.panels.Customize
import com.rigatoni534.hearth.panels.HoldMenu
import com.rigatoni534.hearth.panels.PagesSheet
import com.rigatoni534.hearth.panels.Wallpapers
import com.rigatoni534.hearth.seasons.Holiday
import com.rigatoni534.hearth.seasons.Pick
import com.rigatoni534.hearth.seasons.decorations
import com.rigatoni534.hearth.seasons.or
import com.rigatoni534.hearth.settings.SettingsActivity
import com.rigatoni534.hearth.shapes.BouncingShapes
import com.rigatoni534.hearth.shapes.PhoneMotion
import com.rigatoni534.hearth.shapes.ShapeMotion
import com.rigatoni534.hearth.shapes.ShapeReact
import com.rigatoni534.hearth.shapes.ShapeWeather
import com.rigatoni534.hearth.better.Betters
import com.rigatoni534.hearth.better.ConfirmBetter
import com.rigatoni534.hearth.together.Players
import com.rigatoni534.hearth.ui.Feel
import com.rigatoni534.hearth.ui.LocalUnderIcons
import com.rigatoni534.hearth.ui.frosted
import com.rigatoni534.hearth.ui.isTablet
import com.rigatoni534.hearth.ui.rememberFrost
import com.rigatoni534.hearth.update.UpdateCard
import com.rigatoni534.hearth.weather.Effects
import com.rigatoni534.hearth.weather.WeatherPlace
import com.rigatoni534.hearth.weather.WeatherWidgets
import com.rigatoni534.hearth.weather.Season
import com.rigatoni534.hearth.weather.Sky
import com.rigatoni534.hearth.weather.WeatherHaptics
import com.rigatoni534.hearth.weather.WeatherSounds
import com.rigatoni534.hearth.weather.WeatherStore
import com.rigatoni534.hearth.weather.rememberSeconds
import com.rigatoni534.hearth.weather.sceneFor
import com.rigatoni534.hearth.weather.weatherEffects
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What's open over the homescreen. */
sealed interface Panel {
    data class Menu(val at: Offset) : Panel
    data object Wallpapers : Panel
    data object AddWidget : Panel
    data object Pages : Panel

    /** How the app of [key] looks. */
    data class Customize(val key: String) : Panel

}

/** [homePresses] goes up when the home button is pressed while Hearth is already in front, and [returns] when it brings Hearth back from somewhere else. */
@Composable
fun HomeScreen(players: Players, homePresses: Int, panel: Panel?, returns: Int = 0, onPanel: (Panel?) -> Unit) {
    val context = LocalContext.current
    val hearth = context.hearth
    val activity = LocalActivity.current
    val layout = hearth.layout
    val apps = hearth.apps
    val prefs = hearth.prefs
    val role = rememberHomeRole()
    val motion = MaterialTheme.motionScheme
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val slop = LocalViewConfiguration.current.touchSlop
    val tick = { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) }
    val tray = remember { TrayState(scope, motion.defaultSpatialSpec()) }
    val pages = remember { Pages(layout, scope, motion.defaultSpatialSpec()) }
    val dragging = remember {
        Dragging(layout, hearth.widgets, pages, tray::close, tick) { adding, spot -> activity?.let { hearth.widgets.add(it, adding, spot) } }
    }
    val tablet = isTablet()
    // The shapes rest while something else is in front.
    val state by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    var starts by remember { mutableIntStateOf(0) }

    // There's nothing behind a homescreen to go back to.
    BackHandler(enabled = role.held) { }
    BackHandler(enabled = dragging.resizing != null) { dragging.resizing = null }
    BackHandler(enabled = tray.wanted) { tray.close() }
    BackHandler(enabled = pages.wanted < 0 && panel == null) { pages.goTo(0) }
    LaunchedEffect(returns) { if (returns > 0) pages.leaveNews() }
    LaunchedEffect(panel) { if (panel != null && pages.wanted < 0) pages.goTo(0) }
    LaunchedEffect(homePresses) {
        if (homePresses > 0) {
            // First back to the page, then to the one that's home.
            if (!tray.wanted) pages.goHome()
            tray.close()
            dragging.resizing = null
            dragging.menu = null
        }
    }
    // Something new shows itself.
    val known = remember { layout.added }
    LaunchedEffect(layout.added) { layout.added?.takeIf { it != known && it.place == HomeItem.Place.Grid }?.let { pages.goTo(it.page) } }
    LaunchedEffect(pages.count) { if (pages.wanted > pages.count - 1) pages.goTo(pages.count - 1) }
    // What's carried gets some room around the page, and a look at the next one.
    LaunchedEffect(dragging.carrying) {
        animate(pages.zoom, if (dragging.carrying) CarryZoom else 1f, animationSpec = motion.defaultSpatialSpec()) { value, _ -> pages.zoom = value }
    }
    // Something that's held at the side goes on to the next page.
    LaunchedEffect(dragging.side) {
        val side = dragging.side
        while (side != 0) {
            delay(600)
            if (!pages.turn(side)) break
            dragging.aim()
        }
    }
    LifecycleStartEffect(tray) {
        starts++
        pages.arrival.come(prefs.arrival)
        hearth.widgets.start()
        onStopOrDispose {
            hearth.widgets.stop()
            // After opening an app, home is home again.
            dragging.cancel()
            dragging.resizing = null
            tray.closeNow()
        }
    }
    LaunchedEffect(layout.items, layout.size, apps.apps, prefs.suggestions, hearth.looks.all, starts) { hearth.picks.refresh() }
    LaunchedEffect(layout.items, role.held, prefs.iconForm, prefs.glassIcons, prefs.glassTint) { hearth.shortcuts.load(layout.items.filter { it.kind == HomeItem.Kind.Shortcut }.map { it.key }) }

    LeftOfPages(pages)
    val window = LocalWindowInfo.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    WatchRecents(prefs.recents) { if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) pages.arrival.backOff { window.isWindowFocused } }
    val updates = hearth.updates
    LifecycleResumeEffect(updates) {
        updates.back()
        pages.arrival.comeBack()
        onPauseOrDispose { }
    }

    // The weather's only asked for while something shows it.
    val weather = hearth.weather
    val resumed = state.isAtLeast(Lifecycle.State.RESUMED)
    val weatherWidget = layout.items.any { it.kind == HomeItem.Kind.Better && it.key == HomeLayout.BetterWeather }
    val weathers = layout.items.filter { it.kind == HomeItem.Kind.Better && WeatherWidgets.of(it.key) != null }
    val showsWeather = prefs.weatherEverywhere || weathers.isNotEmpty() || prefs.back is Back.Landscape
    LaunchedEffect(showsWeather, weathers, resumed) {
        if (showsWeather && resumed) weather.watch { if (weathers.any { it.key == WeatherWidgets.Places.key }) weather.places else weathers.mapNotNull { WeatherPlace.decode(it.label).takeIf { p -> p != WeatherPlace.None } } }
    }
    val outside = if (prefs.weatherEverywhere) rememberOutside(weather, prefs.weatherEffect, (prefs.season as? Pick.Always)?.it) else null
    // The same time for the widget and all around it, so there's one lightning, and one thunder.
    val shownSky = outside?.sky ?: weather.weather?.takeIf { weatherWidget }?.let { prefs.weatherEffect ?: it.at(weather.time).sky }
    // Looked at again whenever the homescreen comes back: it might be tomorrow.
    val today = remember(resumed) { LocalDate.now() }
    val country = LocalConfiguration.current.locales[0].country
    val holiday = prefs.holiday.or { Holiday.on(today, country) }
    val season = prefs.season.or { Season.at(today, weather.weather?.place?.latitude ?: 45.0) }
    val seconds = rememberSeconds(resumed && (shownSky != null || holiday != null || prefs.back is Back.Landscape))
    val onShapes = remember(seconds) { ShapeWeather(seconds) }
    onShapes.fx = outside.takeIf { prefs.weatherShapes }
    onShapes.holiday = holiday
    PhoneMotion(onShapes, resumed && onShapes.wantsSensors)
    LaunchedEffect(resumed) { if (!resumed) onShapes.leave() }
    val feel = remember { Feel(context) }
    // Not while something else has the attention.
    val feels = resumed && panel == null && !tray.wanted && dragging.lift == null
    WeatherHaptics(feel, shownSky, seconds, prefs.weatherHaptics && feels)
    WeatherSounds(shownSky, seconds, prefs.weatherSounds && resumed, prefs.weatherVolume)

    val frost = rememberFrost()
    val picture = rememberPicture(prefs.back)
    // On a picture the theme's ink might not be seen.
    val ink = when (prefs.back) {
        Back.Moving, is Back.Art -> null
        is Back.Landscape -> Color.White
        else -> picture?.let { if (it.light && prefs.backDim < 0.25f) Color(0xFF1B1B1F) else Color.White }
    }
    val away by animateFloatAsState(if (panel is Panel.Wallpapers) 0f else 1f, motion.defaultEffectsSpec(), label = "away")
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .onSizeChanged {
                tray.height = it.height.toFloat().coerceAtLeast(1f)
                pages.width = it.width.toFloat().coerceAtLeast(1f)
            }
            .pointerInput(dragging) {
                awaitPointerEventScope {
                    while (true) {
                        // Before anything else sees it, so what's lifted has the finger to itself.
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.first()
                        when {
                            dragging.lift == null -> {
                                if (change.pressed) dragging.finger = change.position
                                // React wakes up wherever it's touched.
                                if (event.type == PointerEventType.Press) ShapeReact.pulse(change.position.x, change.position.y)
                                continue
                            }
                            event.changes.any { it.pressed } -> dragging.move(change.position, slop)
                            // Android took the gesture away.
                            change.isConsumed -> dragging.cancel()
                            else -> dragging.drop()
                        }
                        event.changes.forEach { it.consume() }
                    }
                }
            }
            .draggable(
                rememberDraggableState { tray.drag(it) },
                Orientation.Vertical,
                enabled = panel == null && dragging.resizing == null && dragging.menu == null && pages.wanted >= 0,
                onDragStopped = { tray.letGo(it) },
            )
            .draggable(
                rememberDraggableState { pages.drag(it) },
                Orientation.Horizontal,
                enabled = panel == null && dragging.resizing == null && dragging.menu == null && !tray.wanted,
                onDragStopped = { pages.letGo(it) },
            ),
    ) {
        // Where everything goes: the grid, then the dock, then the search bar. On a tablet those two are next to each other.
        val density = LocalDensity.current
        val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
        val width = maxWidth
        val height = maxHeight
        val side = if (tablet) 24.dp else 16.dp
        val low = height - bars.calculateBottomPadding() - 12.dp
        val dockWidth = if (tablet) minOf(DockPlace * layout.size.dock + 8.dp, (width - side * 2) * 0.64f) else width - side * 2
        val dockLeft = width - side - dockWidth
        val dockTop = low - DockHeight - if (tablet) 0.dp else BarHeight + 12.dp
        val searchTop = if (tablet) dockTop + (DockHeight - BarHeight) / 2 else low - BarHeight
        val searchWidth = if (tablet) dockLeft - side - 16.dp else dockWidth
        val gridTop = bars.calculateTopPadding() + 8.dp
        with(density) {
            // Things in there have some room around them already.
            val gridSide = (side - 4.dp).toPx()
            val grid = Rect(gridSide, gridTop.toPx(), width.toPx() - gridSide, (dockTop - DotsHeight).toPx())
            val dock = Rect((dockLeft + 4.dp).toPx(), dockTop.toPx(), (dockLeft + dockWidth - 4.dp).toPx(), (dockTop + DockHeight).toPx())
            SideEffect {
                dragging.grid = grid
                dragging.dock = dock
                pages.middle = grid.center
                dragging.edge = 28.dp.toPx()
                hearth.widgets.cell = SizeF(grid.width / layout.size.columns / density.density, grid.height / layout.size.rows / density.density)
            }
        }

        val light = MaterialTheme.colorScheme.surface.luminance() > 0.5f
        val back = prefs.back
        val phones = back == Back.Phone
        SeeThrough(phones)
        // The live landscape has all of that in it already.
        val front = outside.takeIf { back != Back.Landscape(null) }
        val falls = Modifier.drawWithContent {
            drawContent()
            if (holiday != null) decorations(holiday, seconds.floatValue, this.density, gridTop.toPx(), dockTop.toPx(), light)
            if (front != null) weatherEffects(front, seconds.floatValue, this.density, if (prefs.weatherShapes && back == Back.Moving) onShapes::ground else null)
        }.takeIf { front != null || holiday != null } ?: Modifier
        Box(
            Modifier.fillMaxSize().holdToLift(Unit) {
                tick()
                onPanel(Panel.Menu(dragging.finger))
            },
        ) {
            BackView(
                back, picture,
                Modifier
                    .fillMaxSize()
                    // The phone's own is behind this window. What's drawn here is only for the glass, so it's too faint to see.
                    .then(if (phones) Modifier.graphicsLayer { alpha = 0.004f } else Modifier.graphicsLayer { with(pages.arrival) { settle() } })
                    .then(if (frost != null) Modifier.layerBackdrop(frost) else Modifier)
                    // In what the glass sees, so the rain goes by behind it too.
                    .then(falls)
                    .background(MaterialTheme.colorScheme.surface),
                pan = { if (pages.count > 1) pages.at / (pages.count - 1) else 0.5f },
                seconds = seconds,
            ) {
                BouncingShapes(
                    Modifier.fillMaxSize(),
                    // Float only floats. React is the one for touching.
                    interactive = prefs.wallpaper != ShapeMotion.Float,
                    onPoke = tick,
                    onBump = if (feels && prefs.bounceHaptics) { squish -> scope.launch(Dispatchers.Default) { feel.bump(squish) } } else null,
                    motion = prefs.wallpaper,
                    config = prefs.tuning(prefs.wallpaper),
                    running = resumed,
                    weather = onShapes,
                    season = season,
                    holiday = holiday,
                )
            }
            if (phones) Box(Modifier.fillMaxSize().then(falls))
        }
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // Makes room for the tray, or for a look at the wallpaper.
                    val behind = pages.arrival.behind
                    alpha = (1f - tray.open * 2f).coerceIn(0f, 1f) * away.coerceIn(0f, 1f) * (1f - behind * 0.6f) * (1f - pages.aside * 1.4f).coerceIn(0f, 1f)
                    scaleX = (1f - tray.open * 0.08f) * (1f - behind * 0.14f)
                    scaleY = scaleX
                }
                .then(if (tray.wanted || panel != null || pages.wanted < 0) Modifier.clearAndSetSemantics { } else Modifier),
        ) {
            Box(Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset(dockLeft, dockTop).size(dockWidth, DockHeight).graphicsLayer { with(pages.arrival) { bringUp() } }.frosted(frost, RoundedCornerShape(32.dp), MaterialTheme.colorScheme.surfaceContainerHigh))
            SearchBar(hearth.searchWidget, apps, frost, Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset(side, searchTop).width(searchWidth).graphicsLayer { with(pages.arrival) { bringUp(0.08f) } })
            if (pages.count > 1) PageDots(pages, ink, Modifier.align(Alignment.TopCenter).offset(y = dockTop - DotsHeight + (DotsHeight - 8.dp) / 2))
            CompositionLocalProvider(LocalUnderIcons provides frost, LocalOnBack provides ink) { HomeItems(dragging, pages, players, frost, seconds) }
            AnimatedVisibility(
                visible = !role.held,
                modifier = Modifier.align(Alignment.BottomCenter).widthIn(max = 520.dp).padding(horizontal = 16.dp).padding(bottom = height - dockTop + DotsHeight),
                enter = scaleIn(motion.defaultSpatialSpec(), initialScale = 0.9f) + fadeIn(motion.defaultEffectsSpec()),
                exit = scaleOut(motion.fastSpatialSpec(), targetScale = 0.9f) + fadeOut(motion.fastEffectsSpec()),
            ) { SetAsHome(frost, role.ask) }
            AnimatedVisibility(
                visible = role.held && updates.offers,
                modifier = Modifier.align(Alignment.BottomCenter).widthIn(max = 520.dp).padding(horizontal = 16.dp).padding(bottom = height - dockTop + DotsHeight),
                enter = scaleIn(motion.defaultSpatialSpec(), initialScale = 0.9f) + fadeIn(motion.defaultEffectsSpec()),
                exit = scaleOut(motion.fastSpatialSpec(), targetScale = 0.9f) + fadeOut(motion.fastEffectsSpec()),
            ) { UpdateCard(updates, frost, onLater = updates::later) }
        }
        if (pages.before) NewsPage(
            frost, resumed && pages.wanted < 0, bars,
            onFeeds = { context.startActivity(Intent(context, SettingsActivity::class.java).putExtra(SettingsActivity.Open, SettingsActivity.News)) },
            // It's always ready, but only there when it's pulled in, so the first swipe is as smooth as the rest.
            modifier = Modifier.layout { measurable, limits ->
                val p = measurable.measure(limits)
                layout(p.width, p.height) { if (pages.at < 0f) p.place(((-1f - pages.at) * pages.width).roundToInt(), 0) }
            },
        )
        PullHint(pages, frost, Modifier.align(Alignment.CenterStart))
        RemoveTarget(dragging, frost, Modifier.align(Alignment.TopCenter))
        AppTray(tray, dragging, frost)
        (dragging.lift as? Lift.InTray)?.let { LiftedIcon(it, dragging) }
        AppMenu(dragging, frost) { onPanel(Panel.Customize(it)) }
        when (panel) {
            is Panel.Menu -> HoldMenu(
                panel.at, frost,
                onSettings = {
                    onPanel(null)
                    context.startActivity(Intent(context, SettingsActivity::class.java))
                },
                onPages = { onPanel(Panel.Pages) },
                onWidget = { onPanel(Panel.AddWidget) },
                onWallpapers = { onPanel(Panel.Wallpapers) },
                onClose = { onPanel(null) },
            )
            Panel.Wallpapers -> Wallpapers(prefs, frost) { onPanel(null) }
            Panel.Pages -> PagesSheet(pages, frost) { onPanel(null) }
            Panel.AddWidget -> AddWidget(frost, onAdd = { adding -> activity?.let { hearth.widgets.add(it, adding) } }, onHold = dragging::liftNew) { onPanel(null) }
            is Panel.Customize -> CompositionLocalProvider(LocalUnderIcons provides frost) { Customize(panel.key, frost) { onPanel(null) } }
            null -> Unit
        }
        hearth.betters.question?.let { asked ->
            ConfirmBetter(
                asked,
                onAnswer = { yes ->
                    hearth.betters.answered()
                    if (yes) hearth.widgets.allow(asked)
                },
                onNever = {
                    hearth.betters.set(asked.kind.app, Betters.Access.Blocked)
                    hearth.betters.answered()
                },
            )
        }
    }
}

private val DockHeight = 72.dp

/** One place in a tablet's dock. */
private val DockPlace = 72.dp

/** Between the grid and the dock, for the pages' dots. */
private val DotsHeight = 20.dp

/** The weather for the whole homescreen, in a colour that can be seen on it. */
@Composable
private fun rememberOutside(store: WeatherStore, effect: Sky?, season: Season?): Effects? {
    val weather = store.weather
    if (weather == null && effect == null) return null
    val surface = MaterialTheme.colorScheme.surface
    val light = surface.luminance() > 0.5f
    return remember(weather, store.time, light, effect, season) {
        val scene = sceneFor(weather, store.time, effect, season)
        Effects(scene.sky, scene.light, scene.season, scene.wind, if (light) Color(0xFF4F6F9C) else Color.White, alone = true)
    }
}

/** An app that's held in the tray, under the finger. */
@Composable
private fun LiftedIcon(lift: Lift.InTray, dragging: Dragging) {
    val motion = MaterialTheme.motionScheme
    val grown = remember { Animatable(1f) }
    LaunchedEffect(Unit) { grown.animateTo(1.15f, motion.fastSpatialSpec()) }
    IconImage(
        lift.app,
        Modifier
            .offset { IntOffset((dragging.finger.x - IconSize.toPx() / 2).toInt(), (dragging.finger.y - IconSize.toPx() / 2).toInt()) }
            .graphicsLayer {
                scaleX = grown.value
                scaleY = grown.value
            },
    )
}

/** Drop something here to take it off the homescreen. */
@Composable
private fun RemoveTarget(dragging: Dragging, frost: Backdrop?, modifier: Modifier = Modifier) {
    val motion = MaterialTheme.motionScheme
    val scheme = MaterialTheme.colorScheme
    val lift = dragging.overHome
    // What it says stays while it goes away.
    var new by remember { mutableStateOf(false) }
    if (lift != null) new = lift.new
    AnimatedVisibility(
        // Only once it's on its way: before that there's a menu.
        visible = lift != null && dragging.menu == null,
        modifier = modifier.statusBarsPadding().padding(top = 8.dp).onGloballyPositioned { dragging.removeBelow = it.positionInRoot().y + it.size.height },
        enter = slideInVertically(motion.defaultSpatialSpec()) { -it * 2 } + fadeIn(motion.defaultEffectsSpec()),
        exit = slideOutVertically(motion.fastSpatialSpec()) { -it * 2 } + fadeOut(motion.fastEffectsSpec()),
    ) {
        val over = dragging.overRemove
        val scale by animateFloatAsState(if (over) 1.15f else 1f, motion.fastSpatialSpec(), label = "remove")
        Text(
            if (new) "Cancel" else "Remove",
            style = MaterialTheme.typography.titleMediumEmphasized,
            color = if (over) scheme.onError else scheme.onErrorContainer,
            modifier = Modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .frosted(if (over) null else frost, CircleShape, if (over) scheme.error else scheme.errorContainer)
                .padding(horizontal = 28.dp, vertical = 14.dp),
        )
    }
}

/** Shown until Hearth is the homescreen. */
@Composable
private fun SetAsHome(frost: Backdrop?, onAsk: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().frosted(frost, RoundedCornerShape(32.dp), MaterialTheme.colorScheme.primaryContainer).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Make Hearth your homescreen", style = MaterialTheme.typography.titleLargeEmphasized, color = MaterialTheme.colorScheme.onPrimaryContainer)
        Button(onClick = onAsk, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) { Text("Set as homescreen") }
    }
}
