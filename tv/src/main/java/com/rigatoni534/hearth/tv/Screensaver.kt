@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.tv

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.provider.Settings
import android.service.dreams.DreamService
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.saver.NatureBackdrop
import com.rigatoni534.hearth.saver.SaverBack
import com.rigatoni534.hearth.saver.SaverPiece
import com.rigatoni534.hearth.saver.Sized
import com.rigatoni534.hearth.saver.clock
import com.rigatoni534.hearth.saver.timePattern
import com.rigatoni534.hearth.theme.HearthTheme
import com.rigatoni534.hearth.together.PlayerLink
import com.rigatoni534.hearth.together.Players
import com.rigatoni534.hearth.ui.MarqueeText
import com.rigatoni534.hearth.weather.WeatherIcon
import com.rigatoni534.hearth.weather.degrees
import com.rigatoni534.hearth.weather.overview
import com.rigatoni534.hearth.weather.rememberSeconds
import com.rigatoni534.hearth.weather.weatherEffects
import kotlinx.coroutines.delay

/** The TV's screensaver. */
class ScreensaverService : DreamService(), LifecycleOwner, SavedStateRegistryOwner {
    private val states = LifecycleRegistry(this)
    private val kept = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = states
    override val savedStateRegistry get() = kept.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        kept.performRestore(null)
        states.currentState = Lifecycle.State.CREATED
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // Any button ends it.
        isInteractive = false
        isFullscreen = true
        window.decorView.setViewTreeLifecycleOwner(this)
        window.decorView.setViewTreeSavedStateRegistryOwner(this)
        setContentView(ComposeView(this).apply { setContent { Screensaver() } })
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        states.currentState = Lifecycle.State.RESUMED
    }

    override fun onDreamingStopped() {
        states.currentState = Lifecycle.State.CREATED
        super.onDreamingStopped()
    }

    override fun onDestroy() {
        states.currentState = Lifecycle.State.DESTROYED
        super.onDestroy()
    }

    companion object {
        private const val Setting = "screensaver_components"
        private fun mine(context: Context) = ComponentName(context, ScreensaverService::class.java)

        /** Whether it's the TV's screensaver, or null when Android won't say. */
        fun isOn(context: Context): Boolean? = runCatching {
            Settings.Secure.getString(context.contentResolver, Setting).orEmpty().split(',').any { ComponentName.unflattenFromString(it) == mine(context) }
        }.getOrNull()

        /** Google TV has no page to pick a screensaver on, so a computer has to let Hearth do it, once. */
        fun canSet(context: Context) = context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

        /** Makes it the TV's screensaver, or puts back the one that was there. */
        fun set(context: Context, on: Boolean) = runCatching {
            val resolver = context.contentResolver
            if (on) {
                val now = runCatching { Settings.Secure.getString(resolver, Setting) }.getOrNull().orEmpty()
                if (now.isNotEmpty() && isOn(context) == false) context.tv.oldSaver = now
                Settings.Secure.putString(resolver, Setting, mine(context).flattenToString())
            } else Settings.Secure.putString(resolver, Setting, context.tv.oldSaver.ifEmpty { null })
        }.isSuccess
    }
}

/** The shapes or nature with the weather in front, and what the user wants to know at a glance. */
@Composable
internal fun Screensaver() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val players = remember { Players(context.applicationContext, scope) }
    val song = context.tv.saverSize(SaverPiece.Song) > 0f
    val betters = context.hearth.betters
    // Hearth can have been started just for this.
    LaunchedEffect(Unit) { if (!betters.looked) betters.look() }
    val allowed = if (song) betters.players else emptyList()
    LaunchedEffect(allowed) { players.allow(allowed) }
    DisposableEffect(Unit) {
        players.start()
        onDispose { players.stop() }
    }
    val player = players.now?.takeIf { it.playing && it.song != null }
    HearthTheme(songSeed = player?.seed?.takeIf { context.hearth.prefs.songColors }?.let(::Color), dark = true) { Screensaver(player) }
}

@Composable
private fun Screensaver(player: PlayerLink?) {
    val context = LocalContext.current
    val tv = context.tv
    val hearth = context.hearth
    val prefs = hearth.prefs
    val store = hearth.weather
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val seconds = rememberSeconds(true)
    LaunchedEffect(Unit) { store.watch() }
    // It never stays in one place for long, so it can't burn into the screen.
    var turn by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(90_000); turn++ } }
    val x by animateFloatAsState(Spots[turn % Spots.size].first, tween(4_000), label = "x")
    val y by animateFloatAsState(Spots[turn % Spots.size].second, tween(4_000), label = "y")
    Box(Modifier.fillMaxSize()) {
        val outside = if (tv.saverEffects) outside(store, prefs.weatherEffect) else null
        when (tv.saverBack) {
            SaverBack.Shapes -> MovingShapes(true, outside, seconds)
            SaverBack.Black -> Box(Modifier.fillMaxSize().background(Color.Black).drawBehind { if (outside != null) weatherEffects(outside, seconds.floatValue, density) })
            else -> NatureBackdrop(tv.saverBack, outside, Shades, seconds::floatValue)
        }
        Corners(
            Modifier.fillMaxSize().padding(horizontal = 64.dp, vertical = 48.dp).graphicsLayer {
                translationX = x * this.density
                translationY = y * this.density
            },
            top = { AnimatedVisibility(player != null, enter = fadeIn(tween(800)), exit = fadeOut(tween(800))) { Sized(tv.saverSize(SaverPiece.Song)) { Playing(player) } } },
            start = {
                Column {
                    val weather = store.weather
                    if (weather != null) Sized(tv.saverSize(SaverPiece.Weather)) {
                        val now = remember(weather, store.time) { weather.at(store.time) }
                        val clock24 = android.text.format.DateFormat.is24HourFormat(context)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            WeatherIcon(now.sky, now.day, Modifier.size(56.dp), light = false) { seconds.floatValue }
                            Text(prefs.weatherUnit.degrees(now.temp), color = scheme.onSurface, style = type.displaySmallEmphasized, maxLines = 1)
                            Text(remember(weather, store.time, clock24) { weather.overview(store.time, clock24) }, color = scheme.onSurfaceVariant, style = type.headlineSmallEmphasized, maxLines = 1)
                        }
                    }
                    Sized(tv.saverSize(SaverPiece.Time)) {
                        Column {
                            val big = type.displayLargeEmphasized
                            Text(clock(timePattern()), color = scheme.onSurface, style = big.copy(fontSize = big.fontSize * 2.4f, lineHeight = big.fontSize * 1.9f, fontFeatureSettings = "tnum"), maxLines = 1)
                            Text(clock("EEEE, MMMM d"), color = scheme.onSurfaceVariant, style = type.headlineSmallEmphasized, maxLines = 1)
                        }
                    }
                }
            },
            end = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.End) {
                    val wifi by produceState("") { while (true) { value = rememberWifi(context); delay(30_000) } }
                    if (wifi.isNotEmpty()) Sized(tv.saverSize(SaverPiece.Wifi)) { Tag(R.drawable.ic_wifi, wifi) }
                    val name = remember { castName(context) }
                    if (name.isNotEmpty()) Sized(tv.saverSize(SaverPiece.Cast)) { Tag(R.drawable.ic_cast, name) }
                }
            },
        )
    }
}

/** [top] and [start] on the left, [end] at the bottom right. When they'd run into each other they all get smaller, until they don't. */
@Composable
private fun Corners(modifier: Modifier, top: @Composable () -> Unit, start: @Composable () -> Unit, end: @Composable () -> Unit) {
    Layout({ Box { top() }; Box { start() }; Box { end() } }, modifier) { all, room ->
        val (a, b, c) = all.map { it.measure(Constraints()) }
        val gap = 24.dp.roundToPx()
        val wide = maxOf(a.width, b.width + if (c.width > 0) gap + c.width else 0)
        val high = maxOf(b.height + if (a.height > 0) gap + a.height else 0, c.height)
        val scale = minOf(1f, room.maxWidth / wide.coerceAtLeast(1).toFloat(), room.maxHeight / high.coerceAtLeast(1).toFloat())
        fun GraphicsLayerScope.shrink(x: Float, y: Float) {
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin(x, y)
        }
        layout(room.maxWidth, room.maxHeight) {
            a.placeWithLayer(0, 0) { shrink(0f, 0f) }
            b.placeWithLayer(0, room.maxHeight - b.height) { shrink(0f, 1f) }
            c.placeWithLayer(room.maxWidth - c.width, room.maxHeight - c.height) { shrink(1f, 1f) }
        }
    }
}

/** So white text can be read on snow and fog too, most of all where it is. */
private val Shades = listOf(
    Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.5f), 0.38f to Color.Black.copy(alpha = 0.12f), 0.5f to Color.Black.copy(alpha = 0.16f), 1f to Color.Black.copy(alpha = 0.68f)),
    Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.42f), 0.55f to Color.Transparent),
)

private val Spots = listOf(0f to 0f, 14f to -10f, -8f to -18f, 10f to 8f, -14f to 4f, 4f to -24f)

/** The song that's on, big enough to read from the couch. */
@Composable
private fun Playing(player: PlayerLink?) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    // The last one stays while it fades away.
    var song by remember { mutableStateOf(player?.song) }
    var cover by remember { mutableStateOf(player?.cover) }
    LaunchedEffect(player?.song, player?.cover) {
        if (player?.song != null) {
            song = player.song
            cover = player.cover
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
        Crossfade(cover, Modifier.size(112.dp).clip(RoundedCornerShape(24.dp)).background(scheme.primaryContainer), tween(800), label = "cover") { art ->
            if (art != null) Image(art.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Box(Modifier.fillMaxSize(), Alignment.Center) { Icon(painterResource(R.drawable.ms_music_note_fill), null, Modifier.size(48.dp), scheme.onPrimaryContainer) }
        }
        Column(Modifier.width(440.dp), Arrangement.spacedBy(2.dp)) {
            MarqueeText(song?.title.orEmpty(), type.headlineMediumEmphasized, color = scheme.onSurface, align = TextAlign.Start)
            song?.artist?.let { MarqueeText(it, type.titleLarge, color = scheme.onSurfaceVariant, align = TextAlign.Start) }
        }
    }
}

@Composable
private fun Tag(@DrawableRes icon: Int, text: String) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.height(44.dp).background(scheme.surfaceContainerHigh.copy(alpha = CardTint), CircleShape).padding(horizontal = 18.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(22.dp), scheme.primary)
        Text(text, color = scheme.onSurface, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1)
    }
}

/** What the TV's called when something's cast to it. */
internal fun castName(context: Context): String = runCatching { Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME) }.getOrNull().orEmpty()

/** The Wi-Fi's name, kept for when Android won't tell. Empty when it isn't known or there's no Wi-Fi. */
@SuppressLint("MissingPermission")
internal fun rememberWifi(context: Context): String {
    val networks = context.getSystemService(ConnectivityManager::class.java)
    val now = runCatching { networks.getNetworkCapabilities(networks.activeNetwork) }.getOrNull() ?: return ""
    if (now.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return "Ethernet"
    if (!now.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return ""
    // The newer way only tells in a callback, and this still works.
    @Suppress("DEPRECATION")
    val name = runCatching { context.applicationContext.getSystemService(WifiManager::class.java).connectionInfo?.ssid }.getOrNull()
        ?.removeSurrounding("\"")?.takeIf { it.isNotEmpty() && it != WifiManager.UNKNOWN_SSID }
    if (name != null && name != context.tv.wifiSeen) context.tv.wifiSeen = name
    return name ?: context.tv.wifiSeen
}

internal fun mayKnowWifi(context: Context) = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
