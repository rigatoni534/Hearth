@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)

package com.rigatoni534.hearth.tv

import android.content.Context
import android.content.res.Configuration
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.rigatoni534.hearth.BuildConfig
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.better.Betters
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.home.rememberHomeRole
import com.rigatoni534.hearth.saver.clock
import com.rigatoni534.hearth.saver.timePattern
import com.rigatoni534.hearth.shapes.BouncingShapes
import com.rigatoni534.hearth.shapes.ExpressiveConfig
import com.rigatoni534.hearth.shapes.ShapeMotion
import com.rigatoni534.hearth.together.Players
import com.rigatoni534.hearth.wallpaper.Back
import com.rigatoni534.hearth.wallpaper.BackView
import com.rigatoni534.hearth.wallpaper.StandsStill
import com.rigatoni534.hearth.wallpaper.rememberPicture
import com.rigatoni534.hearth.weather.Effects
import com.rigatoni534.hearth.weather.Sky
import com.rigatoni534.hearth.weather.WeatherSounds
import com.rigatoni534.hearth.weather.WeatherStore
import com.rigatoni534.hearth.weather.rememberSeconds
import com.rigatoni534.hearth.weather.sceneFor
import com.rigatoni534.hearth.weather.weatherEffects

internal enum class TvTab { Home, Apps, More }

/** Hearth on a TV: Better Widgets and favorites, all apps, and everything else, for the remote. */
@Composable
fun TvHome(players: Players, homePresses: Int) {
    val context = LocalContext.current
    val tv = context.tv
    val hearth = context.hearth
    val prefs = hearth.prefs
    val role = rememberHomeRole()
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val resumed = lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    // Something can have been installed since.
    LaunchedEffect(resumed, tv.form) { if (resumed) tv.refresh() }
    LaunchedEffect(resumed) {
        if (!resumed) return@LaunchedEffect
        hearth.betters.look()
        if (!tv.metPlayer) {
            tv.metPlayer = true
            // PastaPlayer was on the homescreen before Hearth asked about that.
            if (updatedBefore(context) && hearth.betters.apps.any { it.name == BuildConfig.PASTAPLAYER }) hearth.betters.set(BuildConfig.PASTAPLAYER, Betters.Access.Allowed)
        }
    }
    val sounds = context.menuSounds
    LaunchedEffect(tv.sounds) { sounds.warm() }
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
    BackHandler(enabled = role.held || HomeButton.isOn(context) || tab != TvTab.Home) {
        if (tab != TvTab.Home) sounds.back()
        goHome()
    }

    val seconds = rememberSeconds(resumed)
    val outside = if (tv.everywhere) outside(hearth.weather, prefs.weatherEffect) else null
    WeatherSounds(prefs.weatherEffect ?: hearth.weather.weather?.at(hearth.weather.time)?.sky, seconds, prefs.weatherSounds && resumed, prefs.weatherVolume)

    val updates = hearth.updates
    LifecycleResumeEffect(updates) {
        updates.back()
        onPauseOrDispose { }
    }

    CompositionLocalProvider(LocalHomePresses provides homePresses) { Box(Modifier.fillMaxSize().heard(sounds)) {
        if (updates.offers) TvUpdate(updates, updates::later)
        Backdrop(resumed, outside, seconds, calm = tab != TvTab.Home)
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
                    TvTab.Home -> HomeTab(players, seconds)
                    TvTab.Apps -> AppsTab()
                    TvTab.More -> MoreTab(role)
                }
            }
        }
        hearth.betters.question?.let { AllowWidget(it) }
    } }
}

/** Whether it's an update of a Hearth that was here already. */
private fun updatedBefore(context: Context) = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).run { firstInstallTime < lastUpdateTime } }.getOrDefault(false)

/** What asks Android whether it's dark hears yes, whatever the TV is set to. */
@Composable
internal fun Dark(content: @Composable () -> Unit) {
    val now = LocalConfiguration.current
    val dark = remember(now) { Configuration(now).apply { uiMode = uiMode and Configuration.UI_MODE_NIGHT_MASK.inv() or Configuration.UI_MODE_NIGHT_YES } }
    CompositionLocalProvider(LocalConfiguration provides dark, content = content)
}

// Quick, so going through the tabs never waits for them.
private val MaterialThemeMotion = Pair(
    androidx.compose.animation.core.spring<androidx.compose.ui.unit.IntOffset>(0.8f, 600f), androidx.compose.animation.core.spring<Float>(1f, 1_600f),
)

/** The wallpaper, with the weather in front of it. [calm]: there's a lot to read on top, so a picture steps back. */
@Composable
internal fun Backdrop(running: Boolean, outside: Effects?, seconds: FloatState, calm: Boolean) {
    val prefs = LocalContext.current.hearth.prefs
    val back = prefs.back
    if (back == Back.Moving) return MovingShapes(running, outside, seconds)
    val busy = back.pictured || back is Back.Landscape
    val dim by animateFloatAsState(if (!busy) 0f else if (calm) 0.55f else 0.12f, tween(300), label = "dim")
    BackView(
        back, rememberPicture(back),
        Modifier.fillMaxSize().drawWithContent {
            drawContent()
            if (busy) drawRect(Shade)
            if (dim > 0f) drawRect(Color.Black, alpha = dim)
            // A landscape has its own weather.
            if (outside != null && back !is Back.Landscape) weatherEffects(outside, seconds.floatValue, density)
        },
        seconds = if (back is Back.Landscape) seconds else StandsStill,
    ) { }
}

/** The names and the time stay easy to read. */
private val Shade = Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.45f), 0.2f to Color.Transparent, 0.62f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.5f))

/** The shapes, and the weather in front of them. */
@Composable
internal fun MovingShapes(running: Boolean, outside: Effects?, seconds: FloatState) {
    val tv = LocalContext.current.tv
    val prefs = LocalContext.current.hearth.prefs
    val surface = MaterialTheme.colorScheme.surface
    val weather = if (outside == null) Modifier else Modifier.drawWithContent {
        drawContent()
        weatherEffects(outside, seconds.floatValue, density)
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

@Composable
private fun Header(tab: TvTab, tabs: Map<TvTab, FocusRequester>, onTab: (TvTab) -> Unit) {
    Box(Modifier.fillMaxWidth().padding(start = SideRoom, end = SideRoom, top = TopRoom).height(52.dp)) {
        BrandMark(Modifier.align(Alignment.CenterStart).widthIn(max = 250.dp))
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
        Text(clock(timePattern()), Modifier.align(Alignment.CenterEnd), MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.headlineMediumEmphasized.copy(fontFeatureSettings = "tnum"))
    }
}

/** What's at the top left: Android's name, Hearth's, or what the user made of it. */
@Composable
internal fun BrandMark(modifier: Modifier) {
    val tv = LocalContext.current.tv
    val scheme = MaterialTheme.colorScheme
    val picture = if (tv.brand == Brand.Own) rememberBrandPicture(tv.brandPicture) else null
    val name = when (tv.brand) {
        Brand.Android -> "android"
        Brand.Hearth -> "Hearth"
        Brand.Own -> tv.brandName
    }
    Row(modifier, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        when (tv.brand) {
            Brand.Android -> Image(painterResource(R.drawable.bugdroid), null, Modifier.height(30.dp), contentScale = ContentScale.FillHeight)
            Brand.Hearth -> Box(Modifier.size(42.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(scheme.primary), contentAlignment = Alignment.Center) {
                // The house is only the middle of that picture.
                Icon(painterResource(R.drawable.ic_launcher_monochrome), null, Modifier.requiredSize(70.dp), scheme.onPrimary)
            }
            Brand.Own -> if (picture != null) Image(picture, null, Modifier.height(38.dp).widthIn(max = if (name.isEmpty()) 250.dp else 120.dp), contentScale = ContentScale.Fit)
        }
        if (name.isNotEmpty()) Text(name, color = scheme.onSurface, style = MaterialTheme.typography.headlineMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The widgets, as big as there's room for, and the favorites. */
@Composable
private fun HomeTab(players: Players, seconds: FloatState) {
    var page by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().padding(top = 16.dp)) {
        Widgets(players, seconds, Modifier.weight(1f).fillMaxWidth().padding(horizontal = SideRoom)) { page = if (it) "forecast" else "place" }
        Favorites { page = "favorites" }
    }
    when (page) {
        "forecast" -> TvWeather(seconds) { page = null }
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
        // Icons don't say what they are the way banners do.
        if (tv.square && moving == null) Text(apps.getOrNull(reached)?.name.orEmpty(), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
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
                    app, Modifier.width(if (tv.square) 84.dp else 150.dp).animateItem().onFocusChanged { if (it.isFocused) reached = i }, moving = moving == app.key,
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
            // Not before the apps are there: the row would stay at this one, at its end. The same goes for the first ones that get picked.
            if (tv.apps != null) item(key = if (apps.isEmpty()) "first" else "+") {
                Reachable(onEdit, Modifier.width(if (apps.isEmpty()) 320.dp else if (tv.square) 84.dp else 104.dp).height(84.dp).onFocusChanged { if (it.isFocused) reached = apps.size }, color = scheme.surfaceContainerHighest) {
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

internal fun Context.open(app: TvApp) {
    runCatching { startActivity(app.open) }.onFailure { Toast.makeText(this, "${app.name} can't be opened right now", Toast.LENGTH_SHORT).show() }
}
