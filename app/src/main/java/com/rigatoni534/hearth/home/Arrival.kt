package com.rigatoni534.hearth.home

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How the homescreen comes in. */
enum class Arrive(val label: String) { Bloom("Bloom"), Rise("Rise"), Fade("Fade"), Off("Off") }

/** Everything on the homescreen springing in when it opens, and backing off when the recent apps come up. */
@Stable
class Arrival(private val scope: CoroutineScope) {
    /** Seconds since it opened. One clock for everything, and each thing starts a bit later the further out it is. */
    private var time by mutableFloatStateOf(Whole)

    /** 1 is all the way back, behind the recent apps. */
    var behind by mutableFloatStateOf(0f)
        private set
    private var how = Arrive.Off
    private var coming: Job? = null
    private var leaving: Job? = null

    /** It only just opened. */
    private var fresh: Job? = null

    fun come(how: Arrive) {
        leaving?.cancel()
        behind = 0f
        fresh?.cancel()
        fresh = scope.launch { delay((Whole * 1000).toLong()) }
        this.how = how
        coming?.cancel()
        if (how == Arrive.Off) {
            time = Whole
            return
        }
        time = 0f
        coming = scope.launch { animate(0f, Whole, animationSpec = tween((Whole * 1000).toInt(), easing = LinearEasing)) { now, _ -> time = now } }
    }

    /**
     * The recent apps are on their way. When they don't come after all, everything's back again soon.
     * Android says the same when someone swipes home from an app, and that gets here as the homescreen opens: that's not for them.
     */
    fun backOff(still: () -> Boolean) {
        if (fresh?.isActive == true) return
        leaving?.cancel()
        leaving = scope.launch {
            animate(behind, 1f, animationSpec = spring(Spring.DampingRatioNoBouncy, 500f)) { now, _ -> behind = now }
            delay(300)
            if (still()) leaving = scope.launch { back() }
        }
    }

    fun comeBack() {
        if (behind == 0f) return
        leaving?.cancel()
        leaving = scope.launch { back() }
    }

    private suspend fun back() = animate(behind, 0f, animationSpec = spring(0.7f, 350f)) { now, _ -> behind = now }

    /** How far something's in, that starts [wait] seconds late. It goes a bit past 1, and back. */
    private fun part(wait: Float): Float {
        val t = time - wait
        return if (t <= 0f) 0f else if (time >= Whole) 1f else 1f - exp(-Damping * Speed * t) * (cos(Turn * t) + Damping * Speed / Turn * sin(Turn * t))
    }

    /** For something whose middle is [away] from the middle of the screen, as a part of half of it. */
    fun GraphicsLayerScope.bring(away: Offset) {
        if (time >= Whole) return
        val far = sqrt(away.x * away.x + away.y * away.y).coerceAtMost(1.5f)
        when (how) {
            Arrive.Bloom -> {
                val s = part(far * 0.1f)
                scaleX *= 0.55f + 0.45f * s
                scaleY *= 0.55f + 0.45f * s
                // Out of the middle.
                translationX -= away.x * 36.dp.toPx() * (1f - s)
                translationY -= away.y * 72.dp.toPx() * (1f - s)
            }
            Arrive.Rise -> translationY += 96.dp.toPx() * (1f - part((away.y.coerceIn(-1f, 1f) + 1f) * 0.07f))
            Arrive.Fade, Arrive.Off -> Unit
        }
        alpha *= (time / 0.16f).coerceIn(0f, 1f)
    }

    /** For the dock and the search bar: they come up from below. */
    fun GraphicsLayerScope.bringUp(wait: Float = 0.04f) {
        if (time >= Whole) return
        if (how != Arrive.Fade) translationY += 110.dp.toPx() * (1f - part(wait))
        alpha *= (time / 0.16f).coerceIn(0f, 1f)
    }

    /** The wallpaper settles behind it. Never smaller than the screen. */
    fun GraphicsLayerScope.settle() {
        val s = (1f + (if (time >= Whole || how == Arrive.Fade) 0f else 0.06f * (1f - part(0f)).coerceAtLeast(-0.5f)) + 0.07f * behind).coerceAtLeast(1f)
        scaleX = s
        scaleY = s
    }

    private companion object {
        const val Whole = 0.8f
        const val Speed = 15f
        const val Damping = 0.68f
        val Turn = Speed * sqrt(1f - Damping * Damping)
    }
}

/** Calls [onSeen] when the user starts swiping up to the recent apps. Android tells everyone that's open, so that they close their menus. */
@Composable
fun WatchRecents(on: Boolean, onSeen: () -> Unit) {
    val context = LocalContext.current
    val seen by rememberUpdatedState(onSeen)
    DisposableEffect(on) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.getStringExtra("reason") == "recentapps") seen()
            }
        }
        // The app with the recent apps isn't always Android itself.
        @Suppress("DEPRECATION")
        if (on) ContextCompat.registerReceiver(context, receiver, IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS), ContextCompat.RECEIVER_EXPORTED)
        onDispose { if (on) runCatching { context.unregisterReceiver(receiver) } }
    }
}
