package com.rigatoni534.hearth.tv

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.SystemClock
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What going through the menus sounds like. */
enum class MenuSound(val label: String) { Off("Off"), Soft("Soft"), Wood("Wood"), Glass("Glass"), Click("Click"), System("The TV's own") }

/** What happened. */
internal enum class Heard { Move, Pick, Hold, Back }

private const val Rate = 44_100

/** A sound of [sound]'s for [what], made here instead of recorded. Always short, and it ends at nothing. */
internal fun menuSound(sound: MenuSound, what: Heard): ShortArray {
    /** A note: [hz], how loud, how long until it's mostly gone, when it starts, and where its pitch ends up. */
    class Note(val hz: Double, val loud: Double, val fades: Double, val at: Double = 0.0, val to: Double = 1.0)
    fun bar(hz: Double, loud: Double, fades: Double, at: Double = 0.0) = listOf(Note(hz, loud, fades, at), Note(hz * 2.76, loud * 0.35, fades * 0.5, at), Note(hz * 5.4, loud * 0.12, fades * 0.25, at))
    var tap = 0.0
    val notes = when (sound) {
        MenuSound.Soft -> when (what) {
            Heard.Move -> listOf(Note(440.0, 0.5, 0.018, to = 0.86))
            Heard.Pick -> listOf(Note(440.0, 0.45, 0.03), Note(660.0, 0.5, 0.05, 0.055))
            Heard.Hold -> listOf(Note(330.0, 0.45, 0.04), Note(495.0, 0.45, 0.05, 0.06), Note(660.0, 0.4, 0.07, 0.12))
            Heard.Back -> listOf(Note(440.0, 0.45, 0.03), Note(330.0, 0.5, 0.05, 0.055))
        }
        MenuSound.Wood -> {
            tap = 0.12
            when (what) {
                Heard.Move -> bar(620.0, 0.55, 0.012)
                Heard.Pick -> bar(520.0, 0.5, 0.02) + bar(780.0, 0.5, 0.028, 0.06)
                Heard.Hold -> bar(390.0, 0.5, 0.03) + bar(520.0, 0.5, 0.03, 0.07)
                Heard.Back -> bar(620.0, 0.5, 0.02) + bar(415.0, 0.5, 0.028, 0.06)
            }
        }
        MenuSound.Glass -> when (what) {
            Heard.Move -> bar(1318.5, 0.22, 0.05)
            Heard.Pick -> bar(1318.5, 0.2, 0.08) + bar(1975.5, 0.22, 0.14, 0.05)
            Heard.Hold -> bar(988.0, 0.2, 0.1) + bar(1318.5, 0.2, 0.1, 0.05) + bar(1975.5, 0.2, 0.16, 0.1)
            Heard.Back -> bar(1318.5, 0.2, 0.08) + bar(988.0, 0.22, 0.12, 0.05)
        }
        MenuSound.Click -> {
            tap = if (what == Heard.Move) 0.35 else 0.5
            when (what) {
                Heard.Move -> listOf(Note(1900.0, 0.3, 0.003))
                Heard.Pick, Heard.Hold -> listOf(Note(1300.0, 0.4, 0.005), Note(150.0, 0.3, 0.014))
                Heard.Back -> listOf(Note(900.0, 0.4, 0.005), Note(120.0, 0.3, 0.014))
            }
        }
        MenuSound.Off, MenuSound.System -> return ShortArray(0)
    }
    val length = notes.maxOf { it.at + it.fades * 6 }.coerceAtLeast(0.03)
    val n = (length * Rate).roundToInt()
    val random = Random(7)
    val out = DoubleArray(n)
    for (note in notes) {
        val from = (note.at * Rate).roundToInt()
        var turn = 0.0
        for (i in from until n) {
            val t = (i - from) / Rate.toDouble()
            turn += 2 * PI * note.hz * (note.to + (1 - note.to) * exp(-t / note.fades)) / Rate
            // Two milliseconds to get going, or it crackles.
            out[i] += sin(turn) * note.loud * exp(-t / note.fades) * min(1.0, t / 0.002)
        }
    }
    // The stick that hits it: a bit of soft noise at the start of each note.
    if (tap > 0) for (note in notes.distinctBy { it.at }) {
        var low = 0.0
        val from = (note.at * Rate).roundToInt()
        for (i in from until min(n, from + Rate / 50)) {
            val t = (i - from) / Rate.toDouble()
            low += (random.nextDouble(-1.0, 1.0) - low) * 0.35
            out[i] += low * tap * exp(-t / 0.0025) * min(1.0, t / 0.0006)
        }
    }
    val end = Rate / 200
    return ShortArray(n) { i -> (out[i] * min(1.0, (n - 1 - i) / end.toDouble()) * 0.8 * Short.MAX_VALUE).roundToInt().coerceIn(-32_768, 32_767).toShort() }
}

/** [sound] as a WAV file, which is what Android wants to have them as. */
private fun wav(sound: ShortArray): ByteArray = ByteBuffer.allocate(44 + sound.size * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
    put("RIFF".toByteArray()).putInt(36 + sound.size * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
    putInt(Rate).putInt(Rate * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(sound.size * 2)
    sound.forEach(::putShort)
}.array()

/** Plays a sound when the remote gets somewhere, picks something or goes back. */
internal class MenuSounds private constructor(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val manager = context.getSystemService(AudioManager::class.java)
    private var pool: SoundPool? = null
    private var ready = emptyMap<Heard, Int>()
    private var made: MenuSound? = null

    private var arrowAt = 0L
    private var arrow = 0 to 0
    private var playedAt = 0L

    /** An arrow went down: what's reached within a moment is because of that. */
    fun key(event: KeyEvent) {
        if (event.type != KeyEventType.KeyDown) return
        arrow = arrow(event) ?: return
        arrowAt = SystemClock.uptimeMillis()
    }

    /** Only when it was the remote: what's reached by itself when a page opens makes no sound. */
    fun reached() {
        val now = SystemClock.uptimeMillis()
        if (now - arrowAt > 250) return
        // Held down, it goes by faster than anyone wants to hear.
        if (now - playedAt < 70) return
        playedAt = now
        // A little higher to the right and up, so it isn't the same all the time.
        play(Heard.Move, 1f + 0.035f * (arrow.first - arrow.second))
    }

    fun picked() = play(Heard.Pick)
    fun held() = play(Heard.Hold)
    fun back() = play(Heard.Back)

    private fun play(what: Heard, speed: Float = 1f) {
        val tv = context.tv
        val sound = tv.sounds
        val loud = tv.soundVolume * tv.soundVolume
        if (sound == MenuSound.Off) return
        if (sound == MenuSound.System) {
            val effect = when (what) {
                Heard.Move -> when (arrow) {
                    -1 to 0 -> AudioManager.FX_FOCUS_NAVIGATION_LEFT
                    1 to 0 -> AudioManager.FX_FOCUS_NAVIGATION_RIGHT
                    0 to -1 -> AudioManager.FX_FOCUS_NAVIGATION_UP
                    else -> AudioManager.FX_FOCUS_NAVIGATION_DOWN
                }
                Heard.Back -> AudioManager.FX_KEYPRESS_RETURN
                else -> AudioManager.FX_KEY_CLICK
            }
            return manager.playSoundEffect(effect, loud)
        }
        if (made != sound) return make(sound) { play(what, speed) }
        ready[what]?.let { pool?.play(it, loud, loud, 1, 0, speed) }
    }

    /** Gets them ready before they're needed, so the first one isn't late. */
    fun warm() {
        val sound = context.tv.sounds
        if (sound != MenuSound.Off && sound != MenuSound.System && made != sound) make(sound) { }
    }

    private fun make(sound: MenuSound, then: () -> Unit) {
        made = sound
        pool?.release()
        ready = emptyMap()
        val new = SoundPool.Builder().setMaxStreams(4)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
        pool = new
        scope.launch {
            val files = withContext(Dispatchers.Default) {
                runCatching {
                    val folder = File(context.cacheDir, "sounds").apply { mkdirs() }
                    Heard.entries.associateWith { File(folder, "$sound-$it.wav").apply { writeBytes(wav(menuSound(sound, it))) } }
                }.getOrDefault(emptyMap())
            }
            if (pool !== new) return@launch
            var left = files.size
            new.setOnLoadCompleteListener { _, _, _ -> if (--left == 0 && pool === new) then() }
            ready = files.mapValues { new.load(it.value.path, 1) }
        }
    }

    companion object {
        // It only holds on to the application.
        @android.annotation.SuppressLint("StaticFieldLeak")
        private var one: MenuSounds? = null
        fun of(context: Context) = one ?: MenuSounds(context.applicationContext).also { one = it }
    }
}

internal val Context.menuSounds get() = MenuSounds.of(this)

/** Around everything in a window, to know what the remote did. */
internal fun Modifier.heard(sounds: MenuSounds) = onPreviewKeyEvent { sounds.key(it); false }
