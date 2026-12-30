@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.together

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.ui.MarqueeText
import com.rigatoni534.hearth.ui.WavySeekBar
import com.rigatoni534.hearth.ui.expressiveSwap
import com.rigatoni534.hearth.ui.frosted
import com.rigatoni534.hearth.ui.pressSquish
import com.rigatoni534.hearth.ui.pressedCorner
import com.rigatoni534.hearth.ui.rememberSpin
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * The Better Widget: PastaPlayer on the homescreen, through Better Together. The song, the line
 * being sung, and the buttons. Tap it anywhere else to open PastaPlayer.
 */
@Composable
fun BetterWidget(pasta: PastaLink, frost: Backdrop?, modifier: Modifier = Modifier) {
    val press = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(pressedCorner(press, 32.dp, 44.dp))
    Surface(
        shape = shape,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.fillMaxWidth().pressSquish(press, 0.98f).frosted(frost, shape, MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(
            Modifier
                .clickable(press, LocalIndication.current, enabled = pasta.status != PastaLink.Status.Missing, onClick = pasta::open)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val song = pasta.song
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Cover(pasta, 72.dp)
                Column(Modifier.weight(1f)) {
                    val title = when {
                        song != null -> song.title
                        pasta.status == PastaLink.Status.Missing -> "PastaPlayer isn't installed"
                        pasta.status == PastaLink.Status.Connecting -> "PastaPlayer"
                        else -> "Ready when you are"
                    }
                    val under = when {
                        song != null -> song.artist
                        pasta.status == PastaLink.Status.Connected -> "Open PastaPlayer"
                        else -> null
                    }
                    MarqueeText(title, MaterialTheme.typography.titleLargeEmphasized, align = TextAlign.Start)
                    under?.let { MarqueeText(it, MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, align = TextAlign.Start) }
                }
            }
            if (song != null) {
                LyricsLine(pasta.lyrics)
                Seek(pasta, song)
                Buttons(pasta)
            }
        }
    }
}

/** The cover turns slowly in a cookie while the song plays, like a record. */
@Composable
private fun Cover(pasta: PastaLink, size: Dp) {
    val spin = rememberSpin(pasta.playing)
    val motion = MaterialTheme.motionScheme
    Box(
        Modifier
            .size(size)
            .graphicsLayer { rotationZ = spin.floatValue }
            .clip(MaterialShapes.Cookie9Sided.toShape())
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(pasta.cover, transitionSpec = { expressiveSwap(motion) }, label = "cover") { art ->
            if (art != null) {
                Image(art.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ms_music_note_fill), contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(size * 0.4f))
                }
            }
        }
    }
}

/** The line being sung, with the next one waiting under it; or a word on why there isn't one. */
@Composable
private fun LyricsLine(lyrics: LyricLine) {
    val motion = MaterialTheme.motionScheme
    Box(Modifier.fillMaxWidth().heightIn(min = 56.dp), contentAlignment = Alignment.CenterStart) {
        AnimatedContent(
            lyrics,
            transitionSpec = {
                (slideInVertically(motion.defaultSpatialSpec()) { it / 2 } + fadeIn(motion.defaultEffectsSpec()))
                    .togetherWith(slideOutVertically(motion.defaultSpatialSpec()) { -it / 2 } + fadeOut(motion.fastEffectsSpec()))
            },
            label = "lyrics",
        ) { now ->
            when (now) {
                is LyricLine.Synced -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        now.line.ifBlank { "♪" },
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    now.next?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                LyricLine.None -> Note("No lyrics")
                LyricLine.Untimed -> Note("Lyrics aren't timed")
                LyricLine.Off -> Note("Play together is off in PastaPlayer")
                LyricLine.TooOld -> Note("Update PastaPlayer for lyrics")
                LyricLine.Quiet -> Unit
            }
        }
    }
}

@Composable
private fun Note(text: String) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Seek(pasta: PastaLink, song: PastaLink.Song) {
    var position by remember(song.id) { mutableLongStateOf(pasta.positionMs) }
    /** Where the finger is, while it's dragging. */
    var dragged by remember(song.id) { mutableStateOf<Float?>(null) }
    LaunchedEffect(song.id, pasta.playing) {
        // Also while it's paused: it can be moved from PastaPlayer.
        while (true) {
            position = pasta.positionMs
            delay(if (pasta.playing) 250 else 1_000)
        }
    }
    val fraction = dragged ?: if (song.durationMs > 0) (position.toFloat() / song.durationMs).coerceIn(0f, 1f) else 0f
    Column {
        WavySeekBar(
            fraction = fraction,
            playing = pasta.playing,
            onDrag = { dragged = it },
            onSeek = {
                dragged = null
                position = (it * song.durationMs).toLong()
                pasta.seekTo(position)
            },
        )
        // Where it is (or where the finger is), and how long the song is.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            // Digits as wide as each other, so the time doesn't wiggle as it counts.
            val style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            Text(songTime((fraction * song.durationMs).toLong()), style = style, color = muted)
            Text(songTime(song.durationMs), style = style, color = muted)
        }
    }
}

/** 3:07, or 1:02:45 for the really long ones. */
private fun songTime(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(Locale.ROOT, s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(Locale.ROOT, s / 60, s % 60)
}

/** Previous, play and next. The one that's held stretches and pushes the others aside. */
@Composable
private fun Buttons(pasta: PastaLink) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(60.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PushButton(R.drawable.ms_skip_previous_fill, "Previous song", 1f, c.secondaryContainer, c.onSecondaryContainer, 30.dp, pasta::previous)
        // Round while it's paused, squarer while it plays.
        PushButton(
            if (pasta.playing) R.drawable.ms_pause_fill else R.drawable.ms_play_arrow_fill,
            if (pasta.playing) "Pause" else "Play",
            1.6f, c.primary, c.onPrimary, if (pasta.playing) 18.dp else 30.dp, pasta::toggle,
        )
        PushButton(R.drawable.ms_skip_next_fill, "Next song", 1f, c.secondaryContainer, c.onSecondaryContainer, 30.dp, pasta::next)
    }
}

@Composable
private fun RowScope.PushButton(@DrawableRes icon: Int, label: String, share: Float, color: Color, onColor: Color, corner: Dp, onClick: () -> Unit) {
    val motion = MaterialTheme.motionScheme
    val press = remember { MutableInteractionSource() }
    val held by press.collectIsPressedAsState()
    val width by animateFloatAsState(if (held) share * 1.25f else share, motion.fastSpatialSpec(), label = "push")
    val round by animateFloatAsState(if (held) 14f else corner.value, motion.fastSpatialSpec(), label = "corner")
    Box(
        Modifier
            .weight(width.coerceAtLeast(0.1f))
            .fillMaxSize()
            .clip(RoundedCornerShape(round.coerceAtLeast(0f).dp))
            .background(color)
            .clickable(press, LocalIndication.current, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(icon to label, transitionSpec = { expressiveSwap(motion, 0.5f) }, label = "icon") { (i, l) ->
            Icon(painterResource(i), contentDescription = l, tint = onColor, modifier = Modifier.size(28.dp))
        }
    }
}
