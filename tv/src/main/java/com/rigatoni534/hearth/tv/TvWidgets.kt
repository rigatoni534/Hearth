@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.tv

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.better.BetterIcon
import com.rigatoni534.hearth.better.BetterKind
import com.rigatoni534.hearth.better.BetterView
import com.rigatoni534.hearth.better.Betters
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.home.HomeItem
import com.rigatoni534.hearth.together.Cover
import com.rigatoni534.hearth.together.LyricsBox
import com.rigatoni534.hearth.together.PlayerLink
import com.rigatoni534.hearth.together.Players
import com.rigatoni534.hearth.together.Seek
import com.rigatoni534.hearth.together.Titles
import com.rigatoni534.hearth.ui.outlined
import com.rigatoni534.hearth.weather.Sky
import com.rigatoni534.hearth.weather.WeatherFace
import com.rigatoni534.hearth.weather.WeatherIcon
import com.rigatoni534.hearth.weather.WeatherPlace
import com.rigatoni534.hearth.weather.WeatherStore

/** How much of a card's own colour there is: a bit of the shapes comes through. */
internal const val CardTint = 0.88f

/** The widgets the user wants, next to each other. Without any there's just the wallpaper. */
@Composable
internal fun Widgets(players: Players, seconds: FloatState, modifier: Modifier, onWeather: (forecast: Boolean) -> Unit) {
    val context = LocalContext.current
    val tv = context.tv
    val betters = context.hearth.betters
    Row(modifier, Arrangement.spacedBy(16.dp)) {
        if (!tv.showWidgets) return@Row
        // A music app is asked about once. After a no there's nothing to show.
        val music = betters.apps.filter { it.plays }
        val asks = music.firstOrNull { betters.access(it.name) == null }?.widgets?.firstOrNull { it.service != null }
        val shown = tv.widgets.filter { key ->
            when (key) {
                TvState.Playing -> players.now != null || asks != null || !betters.looked
                TvState.Weather -> true
                else -> betters.find(key) != null
            }
        }.take(TvState.MostWidgets)
        for (one in shown) key(one) {
            val room = Modifier.weight(if (one == TvState.Playing) (if (shown.size > 2) 1.25f else 1.45f) else 1f).fillMaxHeight()
            when (one) {
                TvState.Playing -> {
                    val player = players.now
                    if (player != null) PlayerCard(player, room) else AskCard(asks, room)
                }
                TvState.Weather -> WeatherCard(seconds, room, onWeather)
                else -> BetterCard(one, room)
            }
        }
    }
}

/** An app's own widget. The remote goes through the buttons in it. */
@Composable
private fun BetterCard(key: String, modifier: Modifier) {
    val kind = LocalContext.current.hearth.betters.find(key)
    val item = remember(key) { itemOf(key) }
    var inside by remember { mutableStateOf(false) }
    Box(modifier.onFocusChanged { inside = it.hasFocus }.focusGroup().then(if (inside) Modifier.outlined(MaterialTheme.colorScheme.onSurface, RoundedCornerShape(28.dp), 3.dp) else Modifier)) {
        BetterView(item, kind, null, Modifier.padding(if (inside) 3.dp else 0.dp))
    }
}

/** Apps tell their widgets apart by a number. On the TV there's one of each, so it goes by what it's called. */
internal fun itemOf(key: String) = HomeItem(key.hashCode().toLong() and 0xFFFFFFFFL, HomeItem.Kind.Better, key = key)

/** What could be here, if the user says so. */
@Composable
private fun AskCard(kind: BetterKind?, modifier: Modifier) {
    val betters = LocalContext.current.hearth.betters
    val scheme = MaterialTheme.colorScheme
    Reachable({ kind?.let(betters::ask) }, modifier, corner = 32.dp, grow = 1.02f, color = scheme.surfaceContainerHigh.copy(alpha = CardTint)) {
        if (kind != null) Row(Modifier.fillMaxSize().padding(28.dp), Arrangement.spacedBy(28.dp), Alignment.CenterVertically) {
            BetterIcon(kind, 110.dp)
            Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                Text("${kind.appLabel} can be here", color = scheme.onSurface, style = MaterialTheme.typography.headlineMediumEmphasized)
                Text("Its song, the lyrics and the buttons", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** Nothing of an app's gets on the homescreen before the user says yes here. */
@Composable
internal fun AllowWidget(question: Betters.Question) {
    val context = LocalContext.current
    val tv = context.tv
    val betters = context.hearth.betters
    val kind = question.kind
    Over(betters::answered) {
        val scheme = MaterialTheme.colorScheme
        val type = MaterialTheme.typography
        val first = remember { FocusRequester() }
        LaunchedEffect(Unit) { first.reach() }
        Box(Modifier.fillMaxSize().background(scheme.scrim.copy(alpha = 0.6f)), Alignment.Center) {
            Row(Modifier.width(660.dp).background(scheme.surfaceContainer, RoundedCornerShape(36.dp)).padding(28.dp), Arrangement.spacedBy(24.dp)) {
                BetterIcon(kind, 72.dp)
                Column(Modifier.weight(1f), Arrangement.spacedBy(10.dp)) {
                    Text(if (question.fromApp) "${kind.appLabel} wants to add a widget" else "Allow ${kind.appLabel}?", color = scheme.onSurface, style = type.headlineMediumEmphasized)
                    if (kind.label != kind.appLabel) Text(kind.label, color = scheme.onSurface, style = type.titleMediumEmphasized)
                    if (kind.about.isNotBlank()) Text(kind.about, color = scheme.onSurfaceVariant, style = type.bodyLarge)
                    Text(
                        if (kind.service != null) "Hearth connects to it while you're on the homescreen, for what's playing." else "It decides what's in the widget, and runs while you're on the homescreen. It learns the widget's size, and nothing else from Hearth.",
                        color = scheme.onSurfaceVariant, style = type.bodyMedium,
                    )
                    Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(10.dp)) {
                        Pill("Allow", Modifier.focusRequester(first), R.drawable.ms_check) {
                            betters.set(kind.app, Betters.Access.Allowed)
                            tv.show(if (kind.service != null) TvState.Playing else kind.key, true)
                            if (kind.service == null) betters.added(itemOf(kind.key))
                            betters.answered()
                        }
                        Pill("Not now", onClick = betters::answered)
                        Pill("Never") {
                            betters.set(kind.app, Betters.Access.Blocked)
                            betters.answered()
                        }
                    }
                }
            }
        }
    }
}

/** Puts a widget on the homescreen, or takes it off. When it's full, the last one makes room. */
internal fun TvState.show(key: String, on: Boolean) {
    widgets = if (!on) widgets - key else if (key in widgets) widgets else widgets.take(TvState.MostWidgets - 1) + key
    if (on) showWidgets = true
}

/** A music app, big: the cover, the words as they're sung, and the buttons. */
@Composable
internal fun PlayerCard(player: PlayerLink, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val play = remember { FocusRequester() }
    val song = player.song
    if (song == null) {
        Reachable(player::open, modifier, corner = 32.dp, grow = 1.02f, color = scheme.surfaceContainerHigh.copy(alpha = CardTint)) {
            Row(Modifier.fillMaxSize().padding(28.dp), Arrangement.spacedBy(28.dp), Alignment.CenterVertically) {
                Cover(player, Modifier.size(150.dp))
                Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                    Text("Ready when you are", color = scheme.onSurface, style = MaterialTheme.typography.headlineMediumEmphasized)
                    Text("Open ${player.name}", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        return
    }
    BoxWithConstraints(modifier) { Column(
        Modifier.fillMaxSize().background(scheme.surfaceContainerHigh.copy(alpha = CardTint), RoundedCornerShape(32.dp)).padding(start = 22.dp, end = 22.dp, top = 20.dp, bottom = 14.dp),
        Arrangement.spacedBy(10.dp),
    ) {
        // Next to two others there's no room for a big cover.
        val narrow = this@BoxWithConstraints.maxWidth < 420.dp
        if (narrow) {
            Row(Modifier.fillMaxWidth().height(84.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                Cover(player, Modifier.size(84.dp))
                Titles(player, Modifier.weight(1f), singing = false)
            }
            LyricsBox(player, Modifier.weight(1f).fillMaxWidth())
        } else Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(22.dp)) {
            Cover(player, Modifier.fillMaxHeight().aspectRatio(1f, matchHeightConstraintsFirst = true))
            Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(8.dp)) {
                Titles(player, Modifier.fillMaxWidth(), singing = false, big = true)
                LyricsBox(player, Modifier.weight(1f).fillMaxWidth())
            }
        }
        Row(Modifier.fillMaxWidth().focusRestorer(play).focusGroup(), if (narrow) Arrangement.SpaceBetween else Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            MediaButton(R.drawable.ms_skip_previous_fill, "Previous song", false, 48.dp, player::previous)
            MediaButton(if (player.playing) R.drawable.ms_pause_fill else R.drawable.ms_play_arrow_fill, if (player.playing) "Pause" else "Play", true, 60.dp, player::toggle, Modifier.focusRequester(play), square = player.playing)
            MediaButton(R.drawable.ms_skip_next_fill, "Next song", false, 48.dp, player::next)
            if (!narrow) Box(Modifier.weight(1f).padding(horizontal = 6.dp)) { Seek(player, song, times = true) }
            MediaButton(R.drawable.ms_music_note_fill, "Open ${player.name}", false, 48.dp, player::open)
        }
    } }
}

@Composable
private fun MediaButton(@DrawableRes icon: Int, label: String, main: Boolean, size: Dp, onClick: () -> Unit, modifier: Modifier = Modifier, square: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Reachable(onClick, modifier.size(size), corner = if (square) size * 0.3f else size / 2, grow = 1.14f, color = if (main) scheme.primary else scheme.secondaryContainer) {
        Icon(painterResource(icon), label, Modifier.size(size * 0.52f), if (main) scheme.onPrimary else scheme.onSecondaryContainer)
    }
}

/** The weather, big. OK opens the forecast, or the search for a place when there's none yet. */
@Composable
internal fun WeatherCard(seconds: FloatState, modifier: Modifier, onOpen: (forecast: Boolean) -> Unit) {
    val hearth = LocalContext.current.hearth
    val prefs = hearth.prefs
    val store = hearth.weather
    val weather = store.weather
    Reachable({ onOpen(weather != null) }, modifier, corner = 32.dp, grow = 1.02f, color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = CardTint)) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (weather != null) WeatherFace(weather, store.time, prefs.weatherUnit, prefs.weatherPictures, prefs.weatherEffect, null, seconds, maxWidth, maxHeight)
            else Column(Modifier.padding(24.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                val waiting = store.trouble == null && prefs.weatherPlace != WeatherPlace.None
                if (waiting) LoadingIndicator(Modifier.size(72.dp)) else {
                    WeatherIcon(Sky.FewClouds, true, Modifier.size(96.dp))
                    Text(
                        when (store.trouble) {
                            WeatherStore.Trouble.NoConnection -> "No connection"
                            WeatherStore.Trouble.NoLocation -> "Can't find this TV. Pick a city."
                            null -> "Pick a place for your weather"
                        },
                        Modifier.width(260.dp), MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleLargeEmphasized, textAlign = TextAlign.Center,
                    )
                }
            }
            // Warnings can't wait until someone opens the forecast.
            val warning = weather?.alerts?.firstOrNull { it.until == null || it.until > store.time }
            if (warning != null) Row(
                Modifier.align(Alignment.TopEnd).padding(14.dp).widthIn(max = maxWidth * 0.52f).background(if (warning.severe) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer, CircleShape).padding(horizontal = 14.dp, vertical = 8.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                val ink = if (warning.severe) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onTertiaryContainer
                Icon(painterResource(R.drawable.ic_warning), null, Modifier.size(20.dp), ink)
                Text(warning.title, color = ink, style = MaterialTheme.typography.labelLargeEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
