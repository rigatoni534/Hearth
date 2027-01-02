package com.rigatoni534.hearth.home

import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rigatoni534.hearth.news.OverlayLink
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** How much of the screen can be pulled past the last page. */
private const val PullRoom = 0.3f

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
    val arrival = Arrival(scope)

    /** The middle of the grid, which everything gets smaller towards when it's zoomed out. */
    var middle = Offset.Zero

    /** Less than 1 while something's carried around: then there's a look at the pages next to this one. */
    var zoom by mutableFloatStateOf(1f)

    /** Where [point] of [page] is on the screen right now. */
    fun toScreen(point: Offset, page: Int) = Offset(middle.x + (point.x - middle.x + shift(page)) * zoom, middle.y + (point.y - middle.y) * zoom)

    /** The other way around. */
    fun fromScreen(point: Offset, page: Int) = Offset(middle.x + (point.x - middle.x) / zoom - shift(page), middle.y + (point.y - middle.y) / zoom)

    /** While something's being moved there's an empty page after the last one, for a new one. */
    var room by mutableStateOf(false)
    val count get() = if (room && layout.pages < HomeLayout.MaxPages) layout.pages + 1 else layout.pages
    private var moving: Job? = null

    /** Hearth's own news is left of the first page, as number -1. */
    var before by mutableStateOf(false)

    /** Another app's page that slides over this one instead. */
    var over by mutableStateOf<OverlayLink?>(null)

    /** Or an app that opens when it's pulled far enough. */
    var pulled by mutableStateOf<(() -> Unit)?>(null)
    private val overlay get() = over?.takeIf { it.ready }
    private var sliding = false
    private var slid = 0f

    /** How much of the homescreen is gone to the right, for what's left of it. */
    val aside get() = if (before || overlay != null) (-at).coerceIn(0f, 1f) else 0f

    /** How far an app is pulled in, from 0 to 1. */
    val pull get() = if (before || overlay != null || pulled == null) 0f else (-at / PullRoom).coerceIn(0f, 1f)
    private val first get() = if (before && !room) -1 else 0

    /** [over] moved, whoever moved it. */
    fun slidOver(far: Float) {
        moving?.cancel()
        wanted = wanted.coerceAtLeast(0)
        if (far > 0f || at < 0f) at = -far
    }

    /** How far [page] is from the middle of the screen, in pixels. */
    fun shift(page: Int) = (page - at) * width

    fun shows(page: Int) = abs(page - at) < if (zoom < 1f) 1.6f else 1f

    fun drag(by: Float) {
        moving?.cancel()
        val over = overlay
        if (over != null && (sliding || at <= 0f && wanted == 0 && by > 0f && !room)) {
            if (!sliding) {
                sliding = true
                slid = 0f
                over.start()
            }
            slid = (slid + by / width).coerceIn(0f, 1f)
            over.scroll(slid)
            return
        }
        // Past the ends it's hard to pull.
        val past = at < first || at > count - 1
        val pulls = at <= 0f && !before && pulled != null && !room
        at = (at - by / width * if (pulls) 0.6f else if (past) 0.3f else 1f).coerceIn(first - PullRoom, count - 0.7f)
    }

    fun letGo(velocity: Float) {
        if (sliding) {
            sliding = false
            overlay?.end()
            return
        }
        val v = -velocity / width
        if (pull >= 0.6f && v < 0.6f) pulled?.invoke()
        val to = when {
            v > 0.6f -> wanted + 1
            v < -0.6f -> wanted - 1
            else -> at.roundToInt()
        }
        goTo(to, v)
    }

    /** One page further, or back. Gives back whether there was one. */
    fun turn(by: Int): Boolean {
        if (wanted + by !in first until count) return false
        goTo(wanted + by)
        return true
    }

    fun goTo(page: Int, velocity: Float = 0f) {
        moving?.cancel()
        wanted = page.coerceIn(first, count - 1)
        layout.shownPage = wanted.coerceAtLeast(0)
        if (at == wanted.toFloat() && velocity == 0f) return
        moving = scope.launch { animate(at, wanted.toFloat(), velocity, spring) { value, _ -> at = value } }
    }

    /** Page [from] is where [to] was now. What's in front stays in front. */
    fun follow(from: Int, to: Int) {
        val now = wanted
        renumber(now, when {
            now == from -> to
            now in (from + 1)..to -> now - 1
            now in to until from -> now + 1
            else -> now
        })
    }

    fun goHome() {
        if (at < 0f) overlay?.close(slowly = true)
        goTo(layout.start)
    }

    /** Back from another app with the home button: not to the news. */
    fun leaveNews() {
        if (at >= 0f) return
        overlay?.close(slowly = false)
        moving?.cancel()
        wanted = layout.start
        at = wanted.toFloat()
        layout.shownPage = wanted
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

/** How far it zooms out while something's carried. */
const val CarryZoom = 0.84f

/** The pages as sheets, once they're zoomed out. The last one is new: that one has a plus. */
@Composable
fun PagePanels(pages: Pages, grid: Rect, fresh: Int?, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Canvas(modifier) {
        val much = ((1f - pages.zoom) / (1f - CarryZoom)).coerceIn(0f, 1f)
        if (much < 0.01f) return@Canvas
        val room = 10.dp.toPx()
        for (page in 0 until pages.count) {
            if (!pages.shows(page)) continue
            val from = pages.toScreen(grid.topLeft, page) - Offset(room, room) * pages.zoom
            val size = Size(grid.width + room * 2, grid.height + room * 2) * pages.zoom
            val round = CornerRadius(28.dp.toPx())
            val front = (1f - abs(page - pages.at)).coerceIn(0f, 1f)
            drawRoundRect(scheme.surfaceContainerHigh.copy(alpha = 0.4f * much), from, size, round)
            drawRoundRect(lerp(scheme.outlineVariant, scheme.primary, front).copy(alpha = (0.5f + 0.5f * front) * much), from, size, round, style = Stroke((1.5f + front).dp.toPx()))
            if (page == fresh) {
                val center = pages.toScreen(grid.center, page)
                val arm = 14.dp.toPx()
                val ink = scheme.onSurfaceVariant.copy(alpha = 0.8f * much)
                drawLine(ink, center - Offset(arm, 0f), center + Offset(arm, 0f), 3.dp.toPx(), StrokeCap.Round)
                drawLine(ink, center - Offset(0f, arm), center + Offset(0f, arm), 3.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}

/** A dot for each page. The one in front is long, and stretches over to the next. */
@Composable
fun PageDots(pages: Pages, ink: Color?, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val count = pages.count
    val on = ink ?: scheme.primary
    val off = (ink ?: scheme.onSurfaceVariant).copy(alpha = 0.5f)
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
