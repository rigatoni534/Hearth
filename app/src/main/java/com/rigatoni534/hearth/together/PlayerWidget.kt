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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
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
import com.rigatoni534.hearth.ui.keepMoving
import com.rigatoni534.hearth.ui.pressSquish
import com.rigatoni534.hearth.ui.pressedCorner
import com.rigatoni534.hearth.ui.rememberSpin
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * The Better Widget of a music app: PastaPlayer, or any other that lets Hearth in through Better Together. It always fills the size
 * it's given, whatever the lyrics do, and shows more the bigger that is: from just the cover with a play
 * button to the song, the words being sung, the seek bar and all the buttons. Tap it anywhere else to
 * open the app.
 */
@Composable
fun PlayerWidget(player: PlayerLink, frost: Backdrop?, modifier: Modifier = Modifier) {
    val press = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(pressedCorner(press, 28.dp, 40.dp))
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .pressSquish(press, 0.98f)
            .frosted(frost, shape, MaterialTheme.colorScheme.surfaceContainerHigh)
            .clip(shape)
            .clickable(press, LocalIndication.current, enabled = player.status != PlayerLink.Status.Missing, onClick = player::open),
        contentAlignment = Alignment.Center,
    ) {
        val w = maxWidth
        val h = maxHeight
        when {
            w < 130.dp && h < 130.dp -> Tiny(player)
            w < 130.dp -> Tower(player, h)
            h < 130.dp -> Strip(player, w, h)
            w < 240.dp -> Square(player, h)
            h < 250.dp -> Medium(player, h)
            else -> Large(player, h)
        }
    }
}

/** One cell: the cover, which plays and pauses. */
@Composable
private fun Tiny(player: PlayerLink) {
    Box(Modifier.padding(8.dp).aspectRatio(1f), contentAlignment = Alignment.Center) {
        Cover(player, Modifier.fillMaxSize())
        if (player.song != null) PlayButton(player, 40.dp)
    }
}

/** One cell wide: the cover and the buttons under each other. */
@Composable
private fun Tower(player: PlayerLink, h: Dp) {
    Column(Modifier.fillMaxSize().padding(10.dp), Arrangement.SpaceEvenly, Alignment.CenterHorizontally) {
        Cover(player, Modifier.size(60.dp))
        if (player.song == null) return@Column
        PlayButton(player, 48.dp)
        if (h >= 220.dp) RoundButton(R.drawable.ms_skip_next_fill, "Next song", 44.dp, player::next)
        if (h >= 300.dp) RoundButton(R.drawable.ms_skip_previous_fill, "Previous song", 44.dp, player::previous)
    }
}

/** One cell tall: the song in a row. The words take the artist's place while there's singing. */
@Composable
private fun Strip(player: PlayerLink, w: Dp, h: Dp) {
    val side = (h - 24.dp).coerceIn(36.dp, 72.dp)
    Row(
        Modifier.fillMaxSize().padding(horizontal = 14.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Cover(player, Modifier.size(side))
        if (w >= 240.dp) Titles(player, Modifier.weight(1f), singing = true) else Box(Modifier.weight(1f))
        if (player.song == null) return@Row
        PlayButton(player, 52.dp)
        if (w >= 300.dp) RoundButton(R.drawable.ms_skip_next_fill, "Next song", 44.dp, player::next)
    }
}

/** Two cells wide. */
@Composable
private fun Square(player: PlayerLink, h: Dp) {
    val roomy = h >= 260.dp
    Column(Modifier.fillMaxSize().padding(14.dp), Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Cover(player, Modifier.size(64.dp))
            if (!roomy && player.song != null) PlayButton(player, 52.dp)
        }
        Titles(player, Modifier.fillMaxWidth(), singing = false)
        LyricsBox(player, Modifier.weight(1f).fillMaxWidth())
        if (roomy && player.song != null) Buttons(player, 48.dp)
    }
}

/** The whole width, two cells tall. */
@Composable
private fun Medium(player: PlayerLink, h: Dp) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Cover(player, Modifier.size(56.dp))
            Titles(player, Modifier.weight(1f), singing = false)
            if (player.song == null) return@Row
            PlayButton(player, 52.dp)
            RoundButton(R.drawable.ms_skip_next_fill, "Next song", 44.dp, player::next)
        }
        LyricsBox(player, Modifier.weight(1f).fillMaxWidth())
        if (h >= 165.dp) player.song?.let { Seek(player, it, times = false) }
    }
}

/** The whole width, three cells or more: everything. */
@Composable
private fun Large(player: PlayerLink, h: Dp) {
    val big = h >= 360.dp
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp), Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Cover(player, Modifier.size(if (big) 80.dp else 64.dp))
            Titles(player, Modifier.weight(1f), singing = false, big = true)
        }
        LyricsBox(player, Modifier.weight(1f).fillMaxWidth())
        player.song?.let {
            Seek(player, it, times = true)
            Buttons(player, if (big) 60.dp else 52.dp)
        }
    }
}

/** The song and who it's by. Or, when there's no room for the words anywhere else, the line that's being sung. */
@Composable
internal fun Titles(player: PlayerLink, modifier: Modifier, singing: Boolean, big: Boolean = false) {
    val song = player.song
    val title = when {
        song != null -> song.title
        player.status == PlayerLink.Status.Missing -> "${player.name} isn't there"
        player.status == PlayerLink.Status.Connecting -> player.name
        else -> "Ready when you are"
    }
    val under = when {
        song != null -> song.artist
        player.status == PlayerLink.Status.Connected -> "Open ${player.name}"
        else -> null
    }
    val type = MaterialTheme.typography
    val scheme = MaterialTheme.colorScheme
    Column(modifier) {
        MarqueeText(title, if (big) type.titleLargeEmphasized else type.titleMediumEmphasized, color = scheme.onSurface, align = TextAlign.Start)
        val line = (player.lyrics as? LyricLine.Synced)?.takeIf { singing && song != null && it.line.isNotBlank() }
        if (line != null) SungLine(player, line, type.bodyMediumEmphasized, 1)
        else under?.let { MarqueeText(it, type.bodyMedium, color = scheme.onSurfaceVariant, align = TextAlign.Start) }
    }
}

/** The cover turns slowly in a cookie while the song plays, like a record. */
@Composable
internal fun Cover(player: PlayerLink, modifier: Modifier) {
    val spin = rememberSpin(player.playing)
    val motion = MaterialTheme.motionScheme
    Box(
        modifier
            .graphicsLayer { rotationZ = spin.floatValue }
            .clip(MaterialShapes.Cookie9Sided.toShape())
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(player.cover, transitionSpec = { expressiveSwap(motion) }, label = "cover") { art ->
            if (art != null) {
                Image(art.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ms_music_note_fill), contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.fillMaxSize(0.4f))
                }
            }
        }
    }
}

// ---- Lyrics ----

/** The line being sung, as big as fits here, with the next one under it if there's room; or a word on why there isn't one. */
@Composable
internal fun LyricsBox(player: PlayerLink, modifier: Modifier) {
    if (player.song == null) return Box(modifier)
    val motion = MaterialTheme.motionScheme
    val type = MaterialTheme.typography
    BoxWithConstraints(modifier.clipToBounds(), contentAlignment = Alignment.CenterStart) {
        val style = when {
            maxHeight >= 150.dp -> type.headlineMediumEmphasized
            maxHeight >= 96.dp -> type.titleLargeEmphasized
            maxHeight >= 40.dp -> type.titleMediumEmphasized
            else -> type.bodyMediumEmphasized
        }
        val nextStyle = if (maxHeight >= 96.dp) type.titleMedium else type.bodyMedium
        val density = LocalDensity.current
        val line = with(density) { style.lineHeight.toDp() }
        val nextLine = with(density) { nextStyle.lineHeight.toDp() } + 2.dp
        if (maxHeight < line) return@BoxWithConstraints
        // Two lines first, because words that are cut off are no use. The next line gets what's left.
        val withNext = maxHeight >= line * 2 + nextLine
        val lines = ((maxHeight - if (withNext) nextLine else 0.dp) / line).toInt().coerceIn(1, 4)
        AnimatedContent(
            player.lyrics,
            transitionSpec = {
                (slideInVertically(motion.defaultSpatialSpec()) { it / 2 } + fadeIn(motion.defaultEffectsSpec()))
                    .togetherWith(slideOutVertically(motion.defaultSpatialSpec()) { -it / 2 } + fadeOut(motion.fastEffectsSpec()))
            },
            // The same line with better times isn't another line.
            contentKey = { if (it is LyricLine.Synced) it.index to it.line else it },
            label = "lyrics",
        ) { now ->
            when (now) {
                is LyricLine.Synced -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SungLine(player, now, style, lines)
                    if (withNext) now.next?.let {
                        Text(it, style = nextStyle, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                LyricLine.None -> Note("No lyrics")
                LyricLine.Untimed -> Note("Lyrics aren't timed")
                LyricLine.Off -> Note("Better Together is off in ${player.name}")
                LyricLine.Unknown -> Note("${player.name} doesn't share its lyrics")
                LyricLine.Quiet -> Unit
            }
        }
    }
}

@Composable
private fun Note(text: String) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)

/** A line whose words fill with colour as they're sung. Without times for its words, all of it is lit. */
@Composable
private fun SungLine(player: PlayerLink, line: LyricLine.Synced, style: TextStyle, maxLines: Int) {
    val sung = MaterialTheme.colorScheme.primary
    if (line.words.isEmpty()) {
        Text(line.line.ifBlank { "♪" }, style = style, color = sung, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
        return
    }
    var laid by remember(line.line) { mutableStateOf<TextLayoutResult?>(null) }
    var now by remember { mutableLongStateOf(player.positionMs) }
    LaunchedEffect(player.playing, line) {
        now = player.positionMs
        if (player.playing) keepMoving { now = player.positionMs }
        // It can be moved while it's paused.
        while (true) {
            delay(250)
            now = player.positionMs
        }
    }
    Text(
        line.line,
        style = style,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.42f),
        maxLines = maxLines, overflow = TextOverflow.Ellipsis,
        onTextLayout = { laid = it },
        modifier = Modifier.drawWithContent {
            drawContent()
            val text = laid ?: return@drawWithContent
            val at = now + line.lead
            val last = text.lineCount - 1
            if (last < 0) return@drawWithContent
            val end = text.getLineEnd(last, visibleEnd = true)
            for (word in line.words) {
                // Not the end of it: backing vocals can be sung before the words in front of them.
                if (at <= word.startMs) continue
                if (word.from >= end || word.to > text.layoutInput.text.length) continue
                val done = if (word.endMs <= word.startMs) 1f else ((at - word.startMs).toFloat() / (word.endMs - word.startMs)).coerceIn(0f, 1f)
                val first = text.getBoundingBox(word.from)
                val until = text.getBoundingBox(minOf(word.to, end) - 1)
                // A word that's too long for its line goes on in the next. That's rare: light it all at once.
                val whole = until.top > first.top
                val left = if (whole) 0f else minOf(first.left, until.left)
                val right = if (whole) size.width else maxOf(first.right, until.right)
                val soft = 10.dp.toPx()
                val edge = left - soft + (right - left + soft * 2) * done
                clipRect(left, first.top, right, until.bottom) {
                    if (done >= 1f || whole) drawText(text, color = sung)
                    else drawText(text, brush = Brush.horizontalGradient(listOf(sung, sung.copy(alpha = 0f)), startX = edge - soft, endX = edge + soft))
                }
            }
        },
    )
}

// ---- Buttons and the seek bar ----

@Composable
internal fun Seek(player: PlayerLink, song: PlayerLink.Song, times: Boolean) {
    var position by remember(song.id) { mutableLongStateOf(player.positionMs) }
    /** Where the finger is, while it's dragging. */
    var dragged by remember(song.id) { mutableStateOf<Float?>(null) }
    LaunchedEffect(song.id, player.playing) {
        // Also while it's paused: it can be moved from PastaPlayer.
        while (true) {
            position = player.positionMs
            delay(if (player.playing) 250 else 1_000)
        }
    }
    val fraction = dragged ?: if (song.durationMs > 0) (position.toFloat() / song.durationMs).coerceIn(0f, 1f) else 0f
    Column {
        WavySeekBar(
            fraction = fraction,
            playing = player.playing,
            onDrag = { dragged = it },
            onSeek = {
                dragged = null
                position = (it * song.durationMs).toLong()
                player.seekTo(position)
            },
        )
        // Where it is (or where the finger is), and how long the song is.
        if (times) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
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

/** Play or pause on its own. Round while it's paused, squarer while it plays. */
@Composable
private fun PlayButton(player: PlayerLink, size: Dp) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val press = remember { MutableInteractionSource() }
    val held by press.collectIsPressedAsState()
    val round by animateFloatAsState(if (held) 0.2f else if (player.playing) 0.32f else 0.5f, motion.fastSpatialSpec(), label = "corner")
    Box(
        Modifier
            .size(size)
            .pressSquish(press, 0.92f)
            .clip(RoundedCornerShape(size * round.coerceIn(0f, 0.5f)))
            .background(scheme.primary)
            .clickable(press, LocalIndication.current, enabled = player.song != null, role = Role.Button, onClick = player::toggle),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(player.playing, transitionSpec = { expressiveSwap(motion, 0.5f) }, label = "play") { on ->
            Icon(painterResource(if (on) R.drawable.ms_pause_fill else R.drawable.ms_play_arrow_fill), if (on) "Pause" else "Play", Modifier.size(size * 0.5f), scheme.onPrimary)
        }
    }
}

@Composable
private fun RoundButton(@DrawableRes icon: Int, label: String, size: Dp, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val press = remember { MutableInteractionSource() }
    Box(
        Modifier.size(size).pressSquish(press, 0.9f).clip(CircleShape).background(scheme.secondaryContainer)
            .clickable(press, LocalIndication.current, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(icon), label, Modifier.size(size * 0.55f), scheme.onSecondaryContainer) }
}

/** Previous, play and next. The one that's held stretches and pushes the others aside. */
@Composable
private fun Buttons(player: PlayerLink, height: Dp) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(height), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PushButton(R.drawable.ms_skip_previous_fill, "Previous song", 1f, c.secondaryContainer, c.onSecondaryContainer, 30.dp, player::previous)
        // Round while it's paused, squarer while it plays.
        PushButton(
            if (player.playing) R.drawable.ms_pause_fill else R.drawable.ms_play_arrow_fill,
            if (player.playing) "Pause" else "Play",
            1.6f, c.primary, c.onPrimary, if (player.playing) 18.dp else 30.dp, player::toggle,
        )
        PushButton(R.drawable.ms_skip_next_fill, "Next song", 1f, c.secondaryContainer, c.onSecondaryContainer, 30.dp, player::next)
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
