package com.rigatoni534.hearth.together

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.os.Bundle
import android.util.Log
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import androidx.palette.graphics.Palette
import com.google.common.util.concurrent.Futures
import com.rigatoni534.hearth.BuildConfig
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.media.session.MediaController as PlatformController

/** Where the lyrics are at, as PastaPlayer tells it. */
sealed interface LyricLine {
    /** Still looking, or there's nothing to say. */
    data object Quiet : LyricLine
    /** The line being sung ([line] is blank before the first one and in a break) and the one after it. */
    data class Synced(
        val index: Int,
        val line: String,
        val next: String?,
        /** When each word is sung, from PastaPlayers that tell. */
        val words: List<Word> = emptyList(),
        /** How much early words light up, in ms. */
        val lead: Long = 0,
    ) : LyricLine

    /** Characters [from] until [to] of the line, sung from [startMs] to [endMs] of the song. */
    data class Word(val from: Int, val to: Int, val startMs: Long, val endMs: Long)
    data object None : LyricLine
    /** It has lyrics, but they don't say when each line is sung. */
    data object Untimed : LyricLine
    /** Better Together is turned off in PastaPlayer. */
    data object Off : LyricLine
    /** This PastaPlayer is from before it could share its lyrics. */
    data object TooOld : LyricLine
}

/**
 * Better Together with PastaPlayer. Connects a media controller to its playback service for the
 * song and the buttons, and asks it for the lyrics, line by line. Everything here is Compose state,
 * and belongs to the main thread.
 *
 * It's only connected between [start] and [stop], so PastaPlayer isn't kept awake while nobody's
 * looking at the homescreen.
 */
@OptIn(UnstableApi::class)
class PastaLink(private val context: Context, private val scope: CoroutineScope) {
    enum class Status { Missing, Connecting, Connected }

    data class Song(val id: String, val title: String, val artist: String?, val durationMs: Long)

    var status by mutableStateOf(Status.Connecting)
        private set
    var song by mutableStateOf<Song?>(null)
        private set
    var playing by mutableStateOf(false)
        private set
    var cover by mutableStateOf<Bitmap?>(null)
        private set
    /** The main colour of the cover, picked the way PastaPlayer does it. */
    var seed by mutableStateOf<Int?>(null)
        private set
    var lyrics by mutableStateOf<LyricLine>(LyricLine.Quiet)
        private set

    private var started = false
    private var connecting: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var platform: PlatformController? = null
    private var retry: Job? = null
    private var colours: Job? = null

    val positionMs: Long get() = controller?.currentPosition?.coerceAtLeast(0) ?: 0

    fun start() {
        started = true
        connect()
    }

    fun stop() {
        started = false
        retry?.cancel()
        letGo()
    }

    // ---- The buttons ----

    fun toggle() {
        val c = controller ?: return
        if (c.playWhenReady && c.playbackState != Player.STATE_ENDED && c.playbackState != Player.STATE_IDLE) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            if (c.playbackState == Player.STATE_ENDED) c.seekToDefaultPosition()
            c.play()
        }
    }

    fun next() = controller?.seekToNext() ?: Unit
    fun previous() = controller?.seekToPrevious() ?: Unit
    fun seekTo(ms: Long) = controller?.seekTo(ms) ?: Unit

    fun open() {
        val apps = context.packageManager
        (apps.getLaunchIntentForPackage(PastaPlayer) ?: apps.getLeanbackLaunchIntentForPackage(PastaPlayer))
            ?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    // ---- Connecting ----

    private fun connect() {
        if (!started || connecting != null) return
        val service = findPlayer()
        if (service == null) {
            status = Status.Missing
            forget()
            return
        }
        if (status == Status.Missing) status = Status.Connecting
        val future = MediaController.Builder(context, SessionToken(context, service)).setListener(listener).buildAsync()
        connecting = future
        future.addListener({
            // Stopped (or started over) while it was connecting.
            if (connecting !== future) return@addListener
            val c = try {
                Futures.getDone(future)
            } catch (e: Exception) {
                Log.i(Tag, "Couldn't connect to PastaPlayer: $e")
                connecting = null
                again()
                return@addListener
            }
            controller = c
            status = Status.Connected
            c.addListener(changes)
            readPlayer(c)
            watchCover(c)
            askLyrics(c)
        }, ContextCompat.getMainExecutor(context))
    }

    private fun letGo() {
        platform?.unregisterCallback(coverChanges)
        platform = null
        controller = null
        connecting?.let { MediaController.releaseFuture(it) }
        connecting = null
    }

    /** PastaPlayer went away (an update, say): try again in a moment, as long as someone's looking. */
    private fun again() {
        retry?.cancel()
        retry = scope.launch {
            delay(2_000)
            connect()
        }
    }

    /** PastaPlayer's playback service: by Better Together's own action, or the media one it had before that. */
    private fun findPlayer(): ComponentName? = listOf(ActionPlayer, "androidx.media3.session.MediaSessionService").firstNotNullOfOrNull { action ->
        context.packageManager.queryIntentServices(Intent(action).setPackage(PastaPlayer), PackageManager.MATCH_ALL)
            .firstOrNull()?.serviceInfo?.let { ComponentName(it.packageName, it.name) }
    }

    private val listener = object : MediaController.Listener {
        override fun onDisconnected(controller: MediaController) {
            if (controller !== this@PastaLink.controller) return
            letGo()
            forget()
            if (started) again()
        }

        override fun onCustomCommand(controller: MediaController, command: SessionCommand, args: Bundle): ListenableFuture<SessionResult> {
            if (command.customAction != CommandLyrics) return Futures.immediateFuture(SessionResult(androidx.media3.session.SessionError.ERROR_NOT_SUPPORTED))
            lyrics = readLyrics(args)
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    // ---- What's playing ----

    private val changes = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = readPlayer(player)
    }

    private fun readPlayer(p: Player) {
        val item = p.currentMediaItem
        val m = p.mediaMetadata
        val title = m.title?.toString()?.takeIf { it.isNotBlank() }
        song = if (item == null || title == null) null else Song(
            id = item.mediaId,
            title = title,
            artist = m.artist?.toString()?.takeIf { it.isNotBlank() && it != "<unknown>" },
            durationMs = p.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: m.durationMs ?: 0,
        )
        // Buffering between songs still counts, so the button doesn't flicker.
        playing = p.playWhenReady && (p.playbackState == Player.STATE_READY || p.playbackState == Player.STATE_BUFFERING)
        if (song == null) showCover(null)
    }

    private fun forget() {
        song = null
        playing = false
        lyrics = LyricLine.Quiet
        showCover(null)
    }

    // ---- The cover ----

    /**
     * The covers are links into the phone's music library, which Hearth has no business reading. Android's own
     * media session carries the picture itself, for the lock screen, so it comes from there.
     */
    private fun watchCover(c: MediaController) {
        val token = c.connectedToken?.toBundle()?.let(::findToken) ?: return
        platform = PlatformController(context, token).also {
            it.registerCallback(coverChanges)
            readCover(it.metadata)
        }
    }

    private val coverChanges = object : PlatformController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = readCover(metadata)
    }

    private fun readCover(m: MediaMetadata?) {
        m ?: return
        showCover(m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON))
    }

    private fun showCover(bitmap: Bitmap?) {
        val old = cover
        if (bitmap === old || bitmap != null && old != null && bitmap.sameAs(old)) return
        cover = bitmap
        colours?.cancel()
        if (bitmap == null) {
            seed = null
            return
        }
        colours = scope.launch {
            val p = withContext(Dispatchers.Default) { Palette.from(bitmap).generate() }
            seed = (p.vibrantSwatch ?: p.dominantSwatch)?.rgb
        }
    }

    /** The platform's token for the session, which media3 keeps inside its own. */
    private fun findToken(b: Bundle): MediaSession.Token? {
        b.classLoader = MediaSession.Token::class.java.classLoader
        for (key in b.keySet()) {
            @Suppress("DEPRECATION")
            when (val v = b.get(key)) {
                is MediaSession.Token -> return v
                is Bundle -> findToken(v)?.let { return it }
            }
        }
        return null
    }

    // ---- Lyrics ----

    private fun askLyrics(c: MediaController) {
        val command = SessionCommand(CommandLyrics, Bundle.EMPTY)
        if (!c.isSessionCommandAvailable(command)) {
            lyrics = LyricLine.TooOld
            return
        }
        val answer = c.sendCustomCommand(command, Bundle().apply { putBoolean("subscribe", true) })
        answer.addListener({
            val result = runCatching { Futures.getDone(answer) }.getOrNull() ?: return@addListener
            if (c === controller && result.resultCode == SessionResult.RESULT_SUCCESS) lyrics = readLyrics(result.extras)
        }, ContextCompat.getMainExecutor(context))
    }

    private fun readLyrics(b: Bundle): LyricLine = when (b.getString("state")) {
        "synced" -> {
            val line = b.getString("line").orEmpty()
            LyricLine.Synced(b.getInt("index", -1), line, b.getString("next_line"), readWords(b, line), b.getLong("word_lead_ms"))
        }
        "none" -> LyricLine.None
        "unsynced" -> LyricLine.Untimed
        "off" -> LyricLine.Off
        else -> LyricLine.Quiet
    }

    private fun readWords(b: Bundle, line: String): List<LyricLine.Word> {
        val from = b.getIntArray("word_from") ?: return emptyList()
        val to = b.getIntArray("word_to") ?: return emptyList()
        val start = b.getLongArray("word_start_ms") ?: return emptyList()
        val end = b.getLongArray("word_end_ms") ?: return emptyList()
        if (to.size != from.size || start.size != from.size || end.size != from.size) return emptyList()
        val fine = from.indices.filter { from[it] in 0 until to[it] && to[it] <= line.length }
        val taken = BooleanArray(line.length)
        for (i in fine) taken.fill(true, from[i], to[i])
        // Brackets and commas belong to no word. They light up with the one they're stuck to.
        fun free(at: Int) = at in line.indices && !taken[at] && !line[at].isWhitespace()
        return fine.map { i ->
            var a = from[i]
            var b = to[i]
            while (free(a - 1)) taken[--a] = true
            while (free(b)) taken[b++] = true
            LyricLine.Word(a, b, start[i], end[i])
        }
    }

    private companion object {
        const val Tag = "BetterTogether"
        const val PastaPlayer = BuildConfig.PASTAPLAYER
        const val ActionPlayer = "com.rigatoni534.coolintegration.PLAYER"
        const val CommandLyrics = "com.rigatoni534.coolintegration.LYRICS"
    }
}
