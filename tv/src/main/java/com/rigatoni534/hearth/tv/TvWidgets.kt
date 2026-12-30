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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.together.Cover
import com.rigatoni534.hearth.together.LyricsBox
import com.rigatoni534.hearth.together.PastaLink
import com.rigatoni534.hearth.together.Seek
import com.rigatoni534.hearth.together.Titles
import com.rigatoni534.hearth.weather.Sky
import com.rigatoni534.hearth.weather.WeatherFace
import com.rigatoni534.hearth.weather.WeatherIcon
import com.rigatoni534.hearth.weather.WeatherPlace
import com.rigatoni534.hearth.weather.WeatherStore

/** How much of a card's own colour there is: a bit of the shapes comes through. */
internal const val CardTint = 0.88f

/** PastaPlayer, big: the cover, the words as they're sung, and the buttons. */
@Composable
internal fun PastaCard(pasta: PastaLink, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val play = remember { FocusRequester() }
    val song = pasta.song
    if (song == null) {
        val missing = pasta.status == PastaLink.Status.Missing
        Reachable({ if (!missing) pasta.open() }, modifier, corner = 32.dp, grow = 1.02f, color = scheme.surfaceContainerHigh.copy(alpha = CardTint)) {
            Row(Modifier.fillMaxSize().padding(28.dp), Arrangement.spacedBy(28.dp), Alignment.CenterVertically) {
                Cover(pasta, Modifier.size(150.dp))
                Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                    Text(if (missing) "PastaPlayer isn't installed" else "Ready when you are", color = scheme.onSurface, style = MaterialTheme.typography.headlineMediumEmphasized)
                    if (!missing) Text("Open PastaPlayer", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        return
    }
    Column(
        modifier.background(scheme.surfaceContainerHigh.copy(alpha = CardTint), RoundedCornerShape(32.dp)).padding(start = 22.dp, end = 22.dp, top = 20.dp, bottom = 14.dp),
        Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(22.dp)) {
            Cover(pasta, Modifier.fillMaxHeight().aspectRatio(1f, matchHeightConstraintsFirst = true))
            Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(8.dp)) {
                Titles(pasta, Modifier.fillMaxWidth(), singing = false, big = true)
                LyricsBox(pasta, Modifier.weight(1f).fillMaxWidth())
            }
        }
        Row(Modifier.fillMaxWidth().focusRestorer(play).focusGroup(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            MediaButton(R.drawable.ms_skip_previous_fill, "Previous song", false, 48.dp, pasta::previous)
            MediaButton(if (pasta.playing) R.drawable.ms_pause_fill else R.drawable.ms_play_arrow_fill, if (pasta.playing) "Pause" else "Play", true, 60.dp, pasta::toggle, Modifier.focusRequester(play), square = pasta.playing)
            MediaButton(R.drawable.ms_skip_next_fill, "Next song", false, 48.dp, pasta::next)
            Box(Modifier.weight(1f).padding(horizontal = 6.dp)) { Seek(pasta, song, times = true) }
            MediaButton(R.drawable.ms_music_note_fill, "Open PastaPlayer", false, 48.dp, pasta::open)
        }
    }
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
        }
    }
}
