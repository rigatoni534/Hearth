package com.rigatoni534.hearth.home

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import com.rigatoni534.hearth.apps.AppEntry
import com.rigatoni534.hearth.widgets.Adding
import com.rigatoni534.hearth.widgets.Widgets
import kotlin.math.roundToInt

/** What's under the finger after it's been held down. */
sealed interface Lift {
    /** An app that's still in the tray. */
    data class InTray(val app: AppEntry, val from: Offset) : Lift

    /** Something over the homescreen, held [grab] from its top left corner. */
    data class OverHome(
        val item: HomeItem,
        val grab: Offset,
        val from: Offset,
        /** Not on the homescreen yet. */
        val new: Boolean,
        /** What it is, when Android might have to ask something first. */
        val adding: Adding? = null,
    ) : Lift
}

/** What was held, for its menu: an app or a shortcut, [around] there on the screen. */
data class Held(
    /** What it is on the homescreen, or null for an app in the tray. */
    val item: HomeItem?,
    val app: AppEntry?,
    val around: Rect,
    /** Hearth put it in the dock by itself. */
    val suggested: Boolean = false,
)

/**
 * Moving things around. The homescreen watches the finger for the whole screen, so what's lifted stays
 * with it even when the tray it came from goes away. Every position is in the whole screen's pixels.
 */
@Stable
class Dragging(
    private val layout: HomeLayout,
    private val widgets: Widgets,
    private val pages: Pages,
    private val closeTray: () -> Unit,
    private val tick: () -> Unit,
    private val onAdd: (Adding, HomeItem) -> Unit,
) {
    var finger by mutableStateOf(Offset.Zero)
    var lift by mutableStateOf<Lift?>(null)
        private set

    /** Where it would land. */
    var spot by mutableStateOf<HomeItem?>(null)
        private set
    var overRemove by mutableStateOf(false)
        private set

    /** The app whose menu is open. It closes as soon as the app starts to move. */
    var menu by mutableStateOf<Held?>(null)

    /** The one that has handles to change its size, or null. */
    var resizing by mutableStateOf<Long?>(null)

    /** Whether the tray's own order can be changed right now. */
    var canSort = false

    /** Where the grid and the dock are, and where "Remove" is. */
    var grid by mutableStateOf(Rect.Zero)
    var dock by mutableStateOf(Rect.Zero)
    var removeBelow = 0f

    /** Held this near to a side, it's on its way to the page there: [side] is -1, 1, or 0 for neither. */
    var edge = 0f
    var side by mutableIntStateOf(0)
        private set
    private var moved by mutableStateOf(false)

    /** Something's on its way over the homescreen, and not only held. */
    val carrying get() = moved && lift is Lift.OverHome

    /** Called while an app moves around in the tray. */
    var onMoveInTray: ((AppEntry, Offset) -> Unit)? = null

    val cell get() = Size(grid.width / layout.size.columns, grid.height / layout.size.rows)
    val overHome get() = lift as? Lift.OverHome

    /** Where [item] is when its page is in front. */
    fun rectOf(item: HomeItem): Rect = when (item.place) {
        HomeItem.Place.Grid -> item.at?.takeIf { layout.isFree(item) }?.let { at ->
            Rect(grid.topLeft + Offset(at.left * grid.width, at.top * grid.height), Size(at.width * grid.width, at.height * grid.height))
        } ?: Rect(grid.topLeft + Offset(item.x * cell.width, item.y * cell.height), Size(item.w * cell.width, item.h * cell.height))
        HomeItem.Place.Dock -> (dock.width / layout.size.dock).let { w -> Rect(Offset(dock.left + item.x * w, dock.top), Size(w, dock.height)) }
    }

    fun liftFromTray(app: AppEntry) {
        moved = false
        menu = Held(null, app, Rect(finger, 32f * edge / 28f))
        lift = Lift.InTray(app, finger)
        tick()
    }

    /** Lifts something on the homescreen, or an app that Hearth put in the dock by itself ([new]). */
    fun liftFromHome(item: HomeItem, new: Boolean = false) {
        moved = false
        resizing = null
        lift = Lift.OverHome(item, finger - rectOf(item).topLeft, finger, new)
        spot = item
        menu = null
        if (item.isIcon) showMenu(item, new)
        pages.room = true
        tick()
    }

    fun showMenu(item: HomeItem, suggested: Boolean = false) {
        menu = Held(item, null, rectOf(item), suggested)
    }

    /** Lifts something that's being added, by its middle. */
    fun liftNew(adding: Adding) {
        val item = widgets.itemFor(adding)
        moved = true
        lift = Lift.OverHome(item, Offset(cell.width * item.w / 2, cell.height * item.h / 2), finger, new = true, adding = adding)
        pages.room = true
        aim()
        tick()
    }

    fun move(to: Offset, slop: Float) {
        finger = to
        when (val now = lift) {
            is Lift.InTray -> when {
                !moved && (to - now.from).getDistance() <= slop -> Unit
                canSort -> {
                    moved = true
                    menu = null
                    onMoveInTray?.invoke(now.app, to)
                }
                // Sorted by itself, so there's nowhere else in the tray for it: it's going to the homescreen.
                else -> {
                    val item = HomeItem(layout.newId(), HomeItem.Kind.App, key = now.app.key)
                    moved = true
                    menu = null
                    lift = Lift.OverHome(item, Offset(cell.width / 2, cell.height / 2), now.from, new = true)
                    pages.room = true
                    closeTray()
                    aim()
                }
            }
            is Lift.OverHome -> {
                if ((to - now.from).getDistance() > slop) {
                    moved = true
                    menu = null
                }
                if (moved) aim()
            }
            null -> Unit
        }
    }

    /** Works out where it would land, on the page that's in front. */
    fun aim() {
        val now = overHome ?: return
        overRemove = finger.y < removeBelow
        val overDock = now.item.isIcon && finger.y > dock.top - cell.height / 4 && finger.x > dock.left - cell.width / 2
        side = when {
            overRemove || overDock -> 0
            finger.x < edge -> -1
            finger.x > pages.width - edge -> 1
            else -> 0
        }
        val aimed = when {
            overRemove -> null
            overDock -> layout.spotFor(now.item, HomeItem.Place.Dock, ((finger.x - dock.left) / dock.width * layout.size.dock).toInt(), 0)
            else -> {
                // By its middle, because something from the dock is another size than a cell.
                val held = finger - now.grab + rectOf(now.item).size.let { Offset(it.width / 2, it.height / 2) }
                val middle = pages.middle + (held - pages.middle) / pages.zoom - grid.topLeft
                if (pages.wanted in layout.free) anywhere(now.item, middle) else layout.spotFor(
                    now.item, HomeItem.Place.Grid,
                    (middle.x / cell.width - now.item.w / 2f).roundToInt(), (middle.y / cell.height - now.item.h / 2f).roundToInt(), pages.wanted,
                )
            }
        }
        if (aimed != spot) {
            // Without a grid there's nothing to click into.
            if (aimed != null && aimed.at == null) tick()
            spot = aimed
        }
    }

    /** Right where it's held, as long as all of it stays on the page. */
    private fun anywhere(item: HomeItem, middle: Offset): HomeItem {
        val size = item.at?.takeIf { layout.isFree(item) }?.let { Size(it.width * grid.width, it.height * grid.height) } ?: Size(item.w * cell.width, item.h * cell.height)
        val left = (middle.x - size.width / 2).coerceIn(0f, (grid.width - size.width).coerceAtLeast(0f))
        val top = (middle.y - size.height / 2).coerceIn(0f, (grid.height - size.height).coerceAtLeast(0f))
        return item.copy(
            place = HomeItem.Place.Grid, page = pages.wanted, at = Spot(left / grid.width, top / grid.height, size.width / grid.width, size.height / grid.height),
            x = (left / cell.width).roundToInt().coerceIn(0, layout.size.columns - item.w), y = (top / cell.height).roundToInt().coerceIn(0, layout.size.rows - item.h),
        )
    }

    fun drop() {
        when (val now = lift) {
            is Lift.OverHome -> when {
                // Held and let go again: an app has its menu open now, and a widget gets another size.
                !moved -> if (!now.new && widgets.limits(now.item).any) resizing = now.item.id
                overRemove -> if (!now.new) widgets.remove(now.item)
                else -> spot?.let { spot ->
                    if (now.adding != null) onAdd(now.adding, spot)
                    else layout.place(spot)?.let { if (spot.place == HomeItem.Place.Grid) pages.renumber(spot.page, it) }
                }
            }
            is Lift.InTray -> if (canSort && moved) layout.save()
            null -> Unit
        }
        end()
    }

    fun cancel() {
        menu = null
        end()
    }

    private fun end() {
        lift = null
        spot = null
        overRemove = false
        side = 0
        if (!pages.room) return
        // The empty page goes again, unless something's on it now.
        pages.room = false
        pages.goTo(pages.wanted)
    }
}

/**
 * Calls [onHold] when a finger rests here for a while, also on top of buttons. Something in there that takes
 * the finger, like a seek bar, comes first, unless it's another app's widget ([always]): those take everything.
 */
fun Modifier.holdToLift(key: Any?, always: Boolean = false, onHold: () -> Unit): Modifier = pointerInput(key) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val held = try {
            withTimeout(viewConfiguration.longPressTimeoutMillis) {
                var still = true
                while (still) {
                    // Last in line, to see whether something else took the finger.
                    val change = awaitPointerEvent(PointerEventPass.Final).changes.singleOrNull { it.id == down.id }
                    // The touch itself doesn't count: the button that's held always takes that.
                    val taken = !always && change != null && change.isConsumed && change.previousPressed
                    still = change != null && change.pressed && !taken &&
                        (change.position - down.position).getDistance() < viewConfiguration.touchSlop
                }
            }
            false
        } catch (_: PointerEventTimeoutCancellationException) {
            true
        }
        if (held) onHold()
    }
}
