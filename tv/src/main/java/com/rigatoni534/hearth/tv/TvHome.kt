@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)

package com.rigatoni534.hearth.tv

import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.home.rememberHomeRole
import com.rigatoni534.hearth.shapes.BouncingShapes
import com.rigatoni534.hearth.shapes.ExpressiveConfig
import com.rigatoni534.hearth.shapes.ShapeMotion
import com.rigatoni534.hearth.together.PastaLink
import com.rigatoni534.hearth.weather.Effects
import com.rigatoni534.hearth.weather.Sky
import com.rigatoni534.hearth.weather.WeatherSounds
import com.rigatoni534.hearth.weather.WeatherStore
import com.rigatoni534.hearth.weather.rememberSeconds
import com.rigatoni534.hearth.weather.sceneFor
import com.rigatoni534.hearth.weather.weatherEffects
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

internal enum class TvTab { Home, Apps, More }

/** Hearth on a TV: Better Widgets and favorites, all apps, and everything else, for the remote. */
@Composable
fun TvHome(pasta: PastaLink, homePresses: Int) {
    val context = LocalContext.current
    val tv = context.tv
    val hearth = context.hearth
    val prefs = hearth.prefs
    val role = rememberHomeRole()
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val resumed = lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    // Something can have been installed since.
    LaunchedEffect(resumed) { if (resumed) tv.refresh() }
    LaunchedEffect(resumed) { if (resumed) hearth.weather.watch() }
    LifecycleResumeEffect(Unit) {
        rememberWifi(context)
        onPauseOrDispose { }
    }

    var tab by rememberSaveable { mutableStateOf(TvTab.Home) }
    val tabs = remember { TvTab.entries.associateWith { FocusRequester() } }
    fun goHome() {
        tab = TvTab.Home
        runCatching { tabs.getValue(TvTab.Home).requestFocus() }
    }
    LaunchedEffect(homePresses) { goHome() }
    BackHandler(enabled = role.held || HomeButton.isOn(context) || tab != TvTab.Home) { goHome() }

    val seconds = rememberSeconds(resumed)
    val outside = if (tv.everywhere) outside(hearth.weather, prefs.weatherEffect) else null
    WeatherSounds(prefs.weatherEffect ?: hearth.weather.weather?.at(hearth.weather.time)?.sky, seconds, prefs.weatherSounds && resumed, prefs.weatherVolume)

    val updates = hearth.updates
    LifecycleResumeEffect(updates) {
        updates.back()
        onPauseOrDispose { }
    }

    CompositionLocalProvider(LocalHomePresses provides homePresses) { Box(Modifier.fillMaxSize()) {
        if (updates.offers) TvUpdate(updates, updates::later)
        Backdrop(resumed, outside, seconds::floatValue)
        Column(Modifier.fillMaxSize()) {
            Header(tab, tabs) { tab = it }
            AnimatedContent(
                tab, Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    val way = if (targetState > initialState) 1 else -1
                    val motion = MaterialThemeMotion
                    (slideInHorizontally(motion.first) { way * it / 12 } + fadeIn(motion.second)).togetherWith(slideOutHorizontally(motion.first) { -way * it / 12 } + fadeOut(motion.second))
                },
                label = "tab",
            ) { at ->
                when (at) {
                    TvTab.Home -> HomeTab(pasta, seconds) { tab = it; runCatching { tabs.getValue(it).requestFocus() } }
                    TvTab.Apps -> AppsTab()
                    TvTab.More -> MoreTab(role)
                }
            }
        }
    } }
}

// Quick, so going through the tabs never waits for them.
private val MaterialThemeMotion = Pair(
    androidx.compose.animation.core.spring<androidx.compose.ui.unit.IntOffset>(0.8f, 600f), androidx.compose.animation.core.spring<Float>(1f, 1_600f),
)

/** The shapes, and the weather in front of them. */
@Composable
internal fun Backdrop(running: Boolean, outside: Effects?, seconds: () -> Float) {
    val tv = LocalContext.current.tv
    val prefs = LocalContext.current.hearth.prefs
    val surface = MaterialTheme.colorScheme.surface
    val weather = if (outside == null) Modifier else Modifier.drawWithContent {
        drawContent()
        weatherEffects(outside, seconds(), density)
    }
    if (tv.shapes == 0) Box(Modifier.fillMaxSize().then(weather).background(surface))
    else BouncingShapes(
        Modifier.fillMaxSize().then(weather).background(surface),
        motion = prefs.wallpaper.takeIf { it != ShapeMotion.React } ?: ShapeMotion.Float,
        config = ExpressiveConfig(count = tv.shapes), running = running,
    )
}

/** What the weather looks like over everything, or null while it's not known. */
@Composable
internal fun outside(store: WeatherStore, effect: Sky?): Effects? {
    val weather = store.weather
    if (weather == null && effect == null) return null
    return remember(weather, store.time, effect) {
        val scene = sceneFor(weather, store.time, effect)
        Effects(scene.sky, scene.light, scene.season, scene.wind, Color.White, alone = true)
    }
}

/** The time, and again whenever the minute changes. */
@Composable
internal fun clock(pattern: String): String {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(60_000 - now % 60_000 + 20)
        }
    }
    return remember(now, pattern) { Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault())) }
}

@Composable
internal fun timePattern() = if (DateFormat.is24HourFormat(LocalContext.current)) "HH:mm" else "h:mm"

@Composable
private fun Header(tab: TvTab, tabs: Map<TvTab, FocusRequester>, onTab: (TvTab) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Box(Modifier.fillMaxWidth().padding(start = SideRoom, end = SideRoom, top = TopRoom).height(52.dp)) {
        Row(Modifier.align(Alignment.CenterStart), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Image(painterResource(R.drawable.bugdroid), null, Modifier.height(30.dp), contentScale = ContentScale.FillHeight)
            Text("android", color = scheme.onSurface, style = type.headlineMediumEmphasized)
        }
        Row(
            Modifier.align(Alignment.Center)
                // From below it always gets back to the tab that's open.
                .focusProperties { onEnter = { tabs.getValue(tab).requestFocus() } }.focusGroup(),
            Arrangement.spacedBy(6.dp),
        ) {
            for (one in TvTab.entries) Pill(
                one.name,
                Modifier.focusRequester(tabs.getValue(one)).onFocusChanged { if (it.isFocused) onTab(one) },
                icon = when (one) {
                    TvTab.Home -> R.drawable.ms_home
                    TvTab.Apps -> R.drawable.ic_apps
                    TvTab.More -> R.drawable.ms_settings
                },
                on = one == tab, role = Role.Tab, height = 48.dp,
            ) { onTab(one) }
        }
        Text(clock(timePattern()), Modifier.align(Alignment.CenterEnd), scheme.onSurface, style = type.headlineMediumEmphasized.copy(fontFeatureSettings = "tnum"))
    }
}

/** The Better Widgets, as big as there's room for, and the favorites. */
@Composable
private fun HomeTab(pasta: PastaLink, seconds: androidx.compose.runtime.FloatState, onTab: (TvTab) -> Unit) {
    var page by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().padding(top = 16.dp)) {
        Row(Modifier.weight(1f).fillMaxWidth().padding(horizontal = SideRoom), Arrangement.spacedBy(16.dp)) {
            PastaCard(pasta, Modifier.weight(1.45f).fillMaxHeight())
            WeatherCard(seconds, Modifier.weight(1f).fillMaxHeight()) { page = if (it) "forecast" else "place" }
        }
        Favorites { page = "favorites" }
    }
    when (page) {
        "forecast" -> TvForecast(seconds, onPlace = { page = "place" }) { page = null }
        "place" -> TvPlaces { page = null }
        "favorites" -> FavoritesPicker { page = null }
    }
}

@Composable
private fun Favorites(onEdit: () -> Unit) {
    val context = LocalContext.current
    val tv = context.tv
    val scheme = MaterialTheme.colorScheme
    val apps = tv.favoriteApps
    val row = rememberLazyListState()
    var reached by remember { mutableIntStateOf(-1) }
    var moving by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf<TvApp?>(null) }
    BackHandler(enabled = moving != null) { moving = null }
    // The one before it stays in sight, so it's clear there's more.
    val at = moving?.let { m -> apps.indexOfFirst { it.key == m } } ?: reached
    LaunchedEffect(at) { if (at >= 0) row.animateScrollToItem((at - 1).coerceAtLeast(0)) }
    Row(Modifier.padding(start = SideRoom + 4.dp, top = 14.dp, bottom = 2.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text("Favorites", color = scheme.onSurface, style = MaterialTheme.typography.titleMediumEmphasized)
        if (moving != null) Text("Move it with the arrows, then press OK", color = scheme.primary, style = MaterialTheme.typography.bodyMedium)
    }
    CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides StayPut) {
        LazyRow(
            Modifier.fillMaxWidth().padding(bottom = TopRoom - 12.dp).height(108.dp).focusRestorer(),
            row, contentPadding = PaddingValues(horizontal = SideRoom, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(apps, key = { it.key }) { app ->
                val i = apps.indexOf(app)
                AppCard(
                    app, Modifier.width(150.dp).animateItem().onFocusChanged { if (it.isFocused) reached = i }, moving = moving == app.key,
                    onHold = { menu = app },
                    onKey = { e ->
                        val way = arrow(e)
                        if (moving != app.key || way == null) false else {
                            if (e.type == KeyEventType.KeyDown) tv.moveFavorite(app.key, way.first)
                            true
                        }
                    },
                ) { if (moving != null) moving = null else context.open(app) }
            }
            // Not before the apps are there: the row would stay at this one, at its end.
            if (tv.apps != null) item(key = "+") {
                Reachable(onEdit, Modifier.width(if (apps.isEmpty()) 320.dp else 104.dp).height(84.dp).onFocusChanged { if (it.isFocused) reached = apps.size }, color = scheme.surfaceContainerHighest) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(if (apps.isEmpty()) R.drawable.ic_star else R.drawable.ic_add), "Pick favorites", Modifier.size(30.dp), scheme.primary)
                        if (apps.isEmpty()) Text("Pick your favorite apps", color = scheme.onSurface, style = MaterialTheme.typography.titleMediumEmphasized)
                    }
                }
            }
        }
    }
    menu?.let { app ->
        AppMenu(app, onMove = { moving = app.key }) { menu = null }
    }
}

internal fun android.content.Context.open(app: TvApp) {
    runCatching { startActivity(app.open) }.onFailure { Toast.makeText(this, "${app.name} can't be opened right now", Toast.LENGTH_SHORT).show() }
}
