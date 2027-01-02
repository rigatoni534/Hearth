@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.rigatoni534.hearth.weather

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumExtendedFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.settings.Part
import com.rigatoni534.hearth.settings.SettingsActivity
import com.rigatoni534.hearth.theme.HearthTheme
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** The weather as an app of its own: a page for each place, and a list of them all. */
class WeatherActivity : ComponentActivity() {
    private var asked by mutableStateOf<Asked?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) read(intent)
        setContent {
            HearthTheme {
                WeatherApp(asked, onBack = ::finish)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        read(intent)
    }

    private fun read(intent: Intent) {
        asked = Asked(intent.getStringExtra(At)?.let(WeatherPlace::decode), intent.getBooleanExtra(List, false))
    }

    /** What it was opened for. A new one each time, so the same place can be asked for twice. */
    class Asked(val place: WeatherPlace?, val list: Boolean)

    companion object {
        private const val At = "place"
        private const val List = "list"

        fun intent(context: Context, place: WeatherPlace? = null, list: Boolean = false): Intent =
            Intent(context, WeatherActivity::class.java).putExtra(At, place?.encode()).putExtra(List, list).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        /** It grows out of [from], the widget that was touched. */
        fun open(view: View, from: Rect, place: WeatherPlace?) {
            val opening = ActivityOptions.makeScaleUpAnimation(view, from.left.roundToInt(), from.top.roundToInt(), from.width.roundToInt().coerceAtLeast(1), from.height.roundToInt().coerceAtLeast(1))
            view.context.startActivity(intent(view.context, place), opening.toBundle())
        }
    }
}

private enum class Screen { Pages, Places, Adding }

@Composable
internal fun WeatherApp(asked: WeatherActivity.Asked?, onBack: () -> Unit) {
    val context = LocalContext.current
    val store = context.hearth.weather
    val motion = MaterialTheme.motionScheme
    val scope = rememberCoroutineScope()
    val places = store.places
    var screen by rememberSaveable { mutableStateOf(if (places.isEmpty()) Screen.Adding else Screen.Pages) }
    val home = places.indexOf(store.home.where).coerceAtLeast(0)
    val pager = rememberPagerState(home) { store.places.size }
    LaunchedEffect(asked) {
        if (asked == null || store.places.isEmpty()) return@LaunchedEffect
        screen = if (asked.list) Screen.Places else Screen.Pages
        asked.place?.let { place -> store.places.indexOf(place).takeIf { it >= 0 }?.let { pager.scrollToPage(it) } }
    }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val resumed = lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    LaunchedEffect(resumed) { if (resumed) store.watch { store.places } }
    // A place that was just added is asked for right away.
    LaunchedEffect(places) { places.forEach { store.of(it).refresh() } }
    BackHandler(screen != Screen.Pages && places.isNotEmpty()) { screen = if (screen == Screen.Adding) Screen.Places else Screen.Pages }

    AnimatedContent(
        screen, Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface),
        {
            val deeper = targetState > initialState
            if (deeper) (slideInVertically(motion.defaultSpatialSpec()) { it / 6 } + fadeIn(motion.defaultEffectsSpec())) togetherWith (scaleOut(motion.defaultSpatialSpec(), targetScale = 0.94f) + fadeOut(motion.fastEffectsSpec()))
            else (scaleIn(motion.defaultSpatialSpec(), initialScale = 0.94f) + fadeIn(motion.defaultEffectsSpec())) togetherWith (slideOutVertically(motion.defaultSpatialSpec()) { it / 6 } + fadeOut(motion.fastEffectsSpec()))
        },
        label = "screen",
    ) { now ->
        when (now) {
            Screen.Pages -> WeatherPages(store, pager, resumed && screen == Screen.Pages) { screen = Screen.Places }
            Screen.Places -> PlaceList(
                store, onBack = { screen = Screen.Pages }, onAdd = { screen = Screen.Adding },
                onPick = { place ->
                    scope.launch { pager.scrollToPage(store.places.indexOf(place).coerceAtLeast(0)) }
                    screen = Screen.Pages
                },
            )
            Screen.Adding -> Column(Modifier.fillMaxSize().statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp, bottom = 8.dp)) { RoundButton(R.drawable.ms_arrow_back, "Back") { if (places.isEmpty()) onBack() else screen = Screen.Places } }
                Column(Modifier.widthIn(max = 640.dp).weight(1f)) {
                    PlacePicker(store) { place ->
                        store.add(place)
                        scope.launch { pager.scrollToPage(store.places.indexOf(place).coerceAtLeast(0)) }
                        screen = Screen.Pages
                    }
                }
            }
        }
    }
}

@Composable
private fun RoundButton(icon: Int, name: String, color: Color = Color.Transparent, ink: Color = MaterialTheme.colorScheme.onSurface, onClick: () -> Unit) =
    Box(Modifier.size(48.dp).clip(CircleShape).background(color).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) { Icon(painterResource(icon), name, Modifier.size(24.dp), ink) }

/** Swipe sideways for the next place. */
@Composable
private fun WeatherPages(store: WeatherStore, pager: PagerState, moving: Boolean, onPlaces: () -> Unit) {
    val context = LocalContext.current
    val seconds = rememberSeconds(moving)
    val still = remember { mutableFloatStateOf(40f) }
    // How far each page is scrolled, from 0 to 1, for what's behind the buttons.
    val scrolled = remember { mutableStateMapOf<Int, Float>() }
    Box(Modifier.fillMaxSize()) {
        HorizontalPager(pager, Modifier.fillMaxSize(), key = { store.places.getOrNull(it)?.encode() ?: it }, beyondViewportPageCount = 0) { i ->
            val place = store.places.getOrNull(i) ?: return@HorizontalPager
            WeatherPage(store, store.of(place), if (pager.currentPage == i) seconds else still) { scrolled[i] = it }
        }
        val scheme = MaterialTheme.colorScheme
        Box(
            Modifier.fillMaxWidth().graphicsLayer { alpha = scrolled[pager.currentPage] ?: 0f }
                .background(Brush.verticalGradient(0f to scheme.surface, 0.7f to scheme.surface.copy(alpha = 0.9f), 1f to Color.Transparent)).statusBarsPadding().height(80.dp),
        )
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            val pane = Color(0x40101C38)
            RoundButton(R.drawable.ic_list, "Your places", pane, Color.White, onPlaces)
            if (pager.pageCount > 1) Row(Modifier.clip(CircleShape).background(pane).padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                for (i in 0 until pager.pageCount) {
                    val here = pager.currentPage == i
                    Box(Modifier.size(if (here) 18.dp else 8.dp, 8.dp).background(Color.White.copy(alpha = if (here) 1f else 0.5f), CircleShape))
                }
            }
            RoundButton(R.drawable.ms_settings, "Weather settings", pane, Color.White) { context.startActivity(Intent(context, SettingsActivity::class.java).putExtra(SettingsActivity.Open, Part.Weather.name)) }
        }
    }
}

private val HeroHeight = 480.dp

@Composable
internal fun WeatherPage(store: WeatherStore, at: WeatherStore.PlaceWeather, seconds: FloatState, onScrolled: (Float) -> Unit) {
    val prefs = LocalContext.current.hearth.prefs
    val unit = prefs.weatherUnit
    val weather = at.weather
    if (weather == null) return NoForecast(at)
    val time = store.time
    val clock24 = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    val grid = rememberLazyStaggeredGridState()
    val scheme = MaterialTheme.colorScheme
    val up = remember { derivedStateOf { if (grid.firstVisibleItemIndex > 0) Float.MAX_VALUE else grid.firstVisibleItemScrollOffset.toFloat() } }
    val head = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 64.dp
    LaunchedEffect(Unit) { snapshotFlow { up.value }.collect { onScrolled((it / 600f).coerceIn(0f, 1f)) } }
    val pull = rememberPullToRefreshState()
    val scope = rememberCoroutineScope()
    var pulled by remember { mutableStateOf(false) }
    PullToRefreshBox(
        pulled, { scope.launch { pulled = true; at.refreshed(force = true); pulled = false } }, Modifier.fillMaxSize(), pull,
        indicator = { PullToRefreshDefaults.LoadingIndicator(pull, pulled, Modifier.align(Alignment.TopCenter).statusBarsPadding()) },
    ) {
        // The picture goes up slower than what's in front of it, and ends in the page's own colour.
        Box(
            Modifier.fillMaxWidth().height(HeroHeight).graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
                translationY = -up.value.coerceAtMost(size.height) * 0.4f
                alpha = 1f - (up.value / (size.height * 0.75f)).coerceIn(0f, 1f)
            }.drawWithContent {
                drawContent()
                drawRect(Brush.verticalGradient(listOf(Color(0x59081226), Color.Transparent), endY = size.height * 0.6f))
                drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), size.height * 0.8f, size.height), blendMode = BlendMode.DstIn)
            },
        ) { if (up.value < Float.MAX_VALUE) WeatherView(remember(weather, time) { weather.scene(time) }, seconds, Modifier.fillMaxSize(), lift = 24.dp, head = head + 170.dp) }
        LazyVerticalStaggeredGrid(
            StaggeredGridCells.Adaptive(340.dp), Modifier.fillMaxSize(), grid,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = head, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp),
            verticalItemSpacing = 12.dp, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item("now", span = StaggeredGridItemSpan.FullLine) { Now(weather, at.name, time, unit, clock24, seconds, Modifier.height(HeroHeight - head - 24.dp)) }
            for (alert in weather.alerts.filter { it.until == null || it.until > time }) item("alert:${alert.title}", span = StaggeredGridItemSpan.FullLine) { AlertCard(alert, weather, clock24) }
            if (weather.fallsSoon(time)) item("soon") { SoonCard(weather, time, clock24) }
            item("hours") { HoursCard(weather, time, unit, clock24) }
            item("days") { DaysCard(weather, time, unit, clock24) }
            item("details") { Details(weather, time, unit) }
            weather.air?.let { air -> item("air") { AirCard(air) } }
            item("sun") { SunCard(weather, time, clock24) }
            item("from", span = StaggeredGridItemSpan.FullLine) {
                val links = LocalUriHandler.current
                Text(
                    "Weather data by Open-Meteo.com" + (if (weather.alerts.isNotEmpty()) ", warnings by the National Weather Service" else "") +
                        "\n${if (at.trouble == WeatherStore.Trouble.NoConnection) "No connection since" else "Updated"} ${weather.clockText(weather.readAt, clock24)}",
                    Modifier.fillMaxWidth().clip(CircleShape).clickable(role = Role.Button) { runCatching { links.openUri("https://open-meteo.com/") } }.padding(12.dp),
                    scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun NoForecast(at: WeatherStore.PlaceWeather) = Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.spacedBy(20.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
    val trouble = at.trouble
    if (trouble == null) LoadingIndicator(Modifier.size(64.dp))
    else {
        Text(at.name, style = MaterialTheme.typography.headlineMediumEmphasized, color = MaterialTheme.colorScheme.onSurface)
        Text(
            if (trouble == WeatherStore.Trouble.NoLocation) "Your location can't be found. Check that location is on, or add a city." else "No connection. It tries again by itself.",
            style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        )
        Button({ at.refresh(force = true) }, shapes = ButtonDefaults.shapes()) { Text("Try again") }
    }
}

/** What it's like right now, in front of the picture. */
@Composable
private fun Now(weather: Weather, name: String, time: Long, unit: TempUnit, clock24: Boolean, seconds: FloatState, modifier: Modifier) {
    val type = MaterialTheme.typography
    val now = weather.at(time)
    val today = weather.day(time)
    Column(modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        Line(name, type.headlineSmallEmphasized)
        Row(Modifier, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Line(unit.degrees(now.temp), type.displayLargeEmphasized.copy(fontSize = type.displayLargeEmphasized.fontSize * 1.35f))
            WeatherIcon(now.sky, now.day, Modifier.size(72.dp), light = false) { seconds.floatValue }
        }
        Line(remember(weather, time, clock24) { weather.overview(time, clock24) }, type.titleLargeEmphasized, lines = 2)
        Line("${now.sky.label}  ·  Feels like ${unit.degrees(now.feels)}", type.bodyLarge)
        if (today != null) Line("High ${unit.degrees(today.high)}  ·  Low ${unit.degrees(today.low)}", type.bodyLarge)
    }
}

internal fun Weather.clockText(time: Long, clock24: Boolean): String = clock(time).format(DateTimeFormatter.ofPattern(if (clock24) "HH:mm" else "h:mm a"))

/** All the places, each with its weather. */
@Composable
private fun PlaceList(store: WeatherStore, onBack: () -> Unit, onAdd: () -> Unit, onPick: (WeatherPlace) -> Unit) {
    val context = LocalContext.current
    val prefs = context.hearth.prefs
    val scheme = MaterialTheme.colorScheme
    val places = store.places
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                RoundButton(R.drawable.ms_arrow_back, "Back", onClick = onBack)
                Text("Your places", style = MaterialTheme.typography.headlineSmallEmphasized, color = scheme.onSurface)
            }
            LazyColumn(
                Modifier.widthIn(max = 640.dp).weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 112.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(places, key = { _, p -> p.encode() }) { i, place ->
                    PlaceCard(store, place, i, places.size, prefs.weatherUnit, Modifier.animateItem()) { onPick(place) }
                }
            }
        }
        MediumExtendedFloatingActionButton(
            onAdd, Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp),
            containerColor = scheme.primaryContainer, elevation = FloatingActionButtonDefaults.elevation(0.dp),
        ) {
            Icon(painterResource(R.drawable.ms_add), null, Modifier.size(28.dp))
            Text("Add a place", Modifier.padding(start = 12.dp))
        }
    }
}

@Composable
private fun PlaceCard(store: WeatherStore, place: WeatherPlace, i: Int, n: Int, unit: TempUnit, modifier: Modifier, onPick: () -> Unit) {
    val context = LocalContext.current
    val type = MaterialTheme.typography
    val clock24 = android.text.format.DateFormat.is24HourFormat(context)
    val at = store.of(place)
    val weather = at.weather
    val time = store.time
    val home = store.home.where == place
    val still = remember { mutableFloatStateOf(40f) }
    var open by remember { mutableStateOf(false) }
    Box(modifier.fillMaxWidth().height(132.dp).clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable(role = Role.Button, onClick = onPick)) {
        if (weather != null) {
            WeatherView(remember(weather, time) { weather.scene(time) }, still, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().drawBehind { drawRect(Brush.horizontalGradient(listOf(Color(0x8C081226), Color(0x33081226)))) })
        }
        val ink = if (weather == null) MaterialTheme.colorScheme.onSurface else null
        Row(Modifier.fillMaxSize().padding(start = 20.dp, top = 14.dp, bottom = 14.dp, end = 4.dp)) {
            Column(Modifier.weight(1f).fillMaxSize(), Arrangement.SpaceBetween) {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (home) Icon(painterResource(R.drawable.ms_home), "On the homescreen", Modifier.size(20.dp), ink ?: Color.White)
                        Line(at.name, type.titleLargeEmphasized, ink = ink)
                    }
                    Line(listOfNotNull("Where you are".takeIf { place == WeatherPlace.Here && weather != null }, weather?.clockText(time, clock24)).joinToString("  ·  "), type.bodyMedium, ink = ink)
                }
                Line(if (weather != null) weather.overview(time, clock24) else if (at.trouble != null) "No connection" else "Loading", type.titleSmallEmphasized, ink = ink)
            }
            if (weather != null) Column(Modifier.padding(top = 2.dp), horizontalAlignment = Alignment.End) {
                val now = weather.at(time)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WeatherIcon(now.sky, now.day, Modifier.size(40.dp), light = false)
                    Line(unit.degrees(now.temp), type.displaySmallEmphasized)
                }
                weather.day(time)?.let { Line("${unit.degrees(it.high)} / ${unit.degrees(it.low)}", type.bodyMedium) }
            }
            Box {
                IconButton({ open = true }, Modifier.semantics { contentDescription = "More about ${at.name}" }) { Icon(painterResource(R.drawable.ic_more), null, Modifier.size(24.dp), ink ?: Color.White) }
                DropdownMenu(open, { open = false }, shape = RoundedCornerShape(20.dp), containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    @Composable
                    fun one(icon: Int, name: String, does: () -> Unit) = DropdownMenuItem({ Text(name) }, { open = false; does() }, leadingIcon = { Icon(painterResource(icon), null, Modifier.size(24.dp)) })
                    if (!home) one(R.drawable.ms_home, "Show on homescreen") { store.moveTo(place) }
                    if (i > 0) one(R.drawable.ic_up, "Move up") { store.move(i, i - 1) }
                    if (i < n - 1) one(R.drawable.ic_down, "Move down") { store.move(i, i + 1) }
                    one(R.drawable.ic_delete, "Remove") { store.remove(place) }
                }
            }
        }
    }
}
