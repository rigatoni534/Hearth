package com.rigatoni534.hearth.home

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Which page of the homescreen is in front. It follows the finger, then springs to the nearest one. */
@Stable
class Pages(private val layout: HomeLayout, private val scope: CoroutineScope, private val spring: AnimationSpec<Float>) {
    /** Where it is: 0 is the first page, 0.5 is halfway to the second. */
    var at by mutableFloatStateOf(layout.shownPage.toFloat())
        private set

    /** Where it's headed, or where it is. */
    var wanted by mutableIntStateOf(layout.shownPage)
        private set
    var width = 1f

    /** While something's being moved there's an empty page after the last one, for a new one. */
    var room by mutableStateOf(false)
    val count get() = if (room && layout.pages < HomeLayout.MaxPages) layout.pages + 1 else layout.pages
    private var moving: Job? = null

    /** How far [page] is from the middle of the screen, in pixels. */
    fun shift(page: Int) = (page - at) * width

    fun shows(page: Int) = abs(page - at) < 1f

    fun drag(by: Float) {
        moving?.cancel()
        // Past the ends it's hard to pull.
        val past = at < 0f || at > count - 1
        at = (at - by / width * if (past) 0.3f else 1f).coerceIn(-0.3f, count - 0.7f)
    }

    fun letGo(velocity: Float) {
        val v = -velocity / width
        val to = when {
            v > 0.6f -> wanted + 1
            v < -0.6f -> wanted - 1
            else -> at.roundToInt()
        }
        goTo(to, v)
    }

    /** One page further, or back. Gives back whether there was one. */
    fun turn(by: Int): Boolean {
        if (wanted + by !in 0 until count) return false
        goTo(wanted + by)
        return true
    }

    fun goTo(page: Int, velocity: Float = 0f) {
        moving?.cancel()
        wanted = page.coerceIn(0, count - 1)
        layout.shownPage = wanted
        if (at == wanted.toFloat() && velocity == 0f) return
        moving = scope.launch { animate(at, wanted.toFloat(), velocity, spring) { value, _ -> at = value } }
    }

    /** A page before this one is gone, so this one has another number now. Nobody sees a thing. */
    fun renumber(from: Int, to: Int) {
        if (from == to) return
        moving?.cancel()
        at += to - from
        wanted = to
        goTo(to)
    }
}

/** A dot for each page. The one in front is long, and stretches over to the next. */
@Composable
fun PageDots(pages: Pages, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val count = pages.count
    val on = scheme.primary
    val off = scheme.onSurfaceVariant.copy(alpha = 0.5f)
    Canvas(
        modifier.size((count * 14 + 8).dp, 8.dp).semantics {
            contentDescription = "Page ${pages.wanted + 1} of $count"
            customActions = listOf(
                CustomAccessibilityAction("Next page") { pages.turn(1) },
                CustomAccessibilityAction("Previous page") { pages.turn(-1) },
            )
        },
    ) {
        var x = 0f
        for (i in 0 until count) {
            val near = (1f - abs(i - pages.at)).coerceIn(0f, 1f)
            val w = (8.dp + 14.dp * near).toPx()
            drawRoundRect(lerp(off, on, near), Offset(x, 0f), Size(w, size.height), CornerRadius(size.height / 2))
            x += w + 6.dp.toPx()
        }
    }
}
