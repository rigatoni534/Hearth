@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.panels

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.kyant.backdrop.Backdrop
import com.rigatoni534.hearth.HearthApp
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.home.HomeItem
import com.rigatoni534.hearth.home.HomeLayout
import com.rigatoni534.hearth.home.Pages
import com.rigatoni534.hearth.settings.Setting
import com.rigatoni534.hearth.ui.outlined
import kotlin.math.roundToInt

/** Every page, small. Hold one to move it, tap one for what it can do. */
@Composable
fun PagesSheet(pages: Pages, frost: Backdrop?, onGone: () -> Unit) = Sheet(frost, full = false, onGone) { _ ->
    val hearth = LocalContext.current.hearth
    val layout = hearth.layout
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val grid = rememberLazyGridState()
    // So a page that moves is still the same one.
    val ids = remember { mutableStateListOf<Int>().apply { addAll(0 until layout.pages) } }
    while (ids.size < layout.pages) ids += (ids.maxOrNull() ?: -1) + 1
    var held by remember { mutableIntStateOf(-1) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    var grab by remember { mutableStateOf(Offset.Zero) }
    var removing by remember { mutableStateOf(false) }
    val picked = pages.wanted.coerceIn(0, layout.pages - 1)

    fun move(from: Int, to: Int): Boolean {
        if (to !in 0 until layout.pages || from == to) return false
        layout.movePage(from, to)
        ids.add(to, ids.removeAt(from))
        pages.follow(from, to)
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        return true
    }

    fun remove() {
        // The widgets want to know that they're gone.
        layout.items.filter { it.place == HomeItem.Place.Grid && it.page == picked }.forEach(hearth.widgets::forget)
        ids.removeAt(picked)
        layout.removePage(picked)
        pages.goTo(picked.coerceAtMost(layout.pages - 1))
    }

    Text("Pages", Modifier.padding(horizontal = 20.dp), scheme.onSurface, style = MaterialTheme.typography.headlineSmallEmphasized)
    Text("Hold one to move it", Modifier.padding(horizontal = 20.dp).padding(bottom = 12.dp), scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    val screen = LocalConfiguration.current
    val shape = RoundedCornerShape(20.dp)
    LazyVerticalGrid(
        GridCells.Adaptive(if (screen.screenWidthDp > screen.screenHeightDp) 150.dp else 100.dp),
        Modifier.weight(1f, fill = false).fillMaxWidth().padding(horizontal = 16.dp).pointerInput(Unit) {
            detectDragGesturesAfterLongPress(
                onDragStart = { at ->
                    val one = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.index < layout.pages && at.x.toInt() in it.offset.x..it.offset.x + it.size.width && at.y.toInt() in it.offset.y..it.offset.y + it.size.height }
                    if (one != null) {
                        held = ids[one.index]
                        finger = at
                        grab = at - Offset(one.offset.x.toFloat(), one.offset.y.toFloat())
                        pages.goTo(one.index)
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                },
                onDragEnd = { held = -1 }, onDragCancel = { held = -1 },
            ) { change, by ->
                change.consume()
                finger += by
                val over = grid.layoutInfo.visibleItemsInfo.firstOrNull { finger.x.toInt() in it.offset.x..it.offset.x + it.size.width && finger.y.toInt() in it.offset.y..it.offset.y + it.size.height }
                if (held >= 0 && over != null) move(ids.indexOf(held), over.index)
            }
        },
        grid, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(ids.toList(), key = { _, id -> id }) { i, id ->
            val lifted = id == held
            Column(
                Modifier.then(if (lifted) Modifier.zIndex(1f) else Modifier.animateItem()).graphicsLayer {
                    if (!lifted) return@graphicsLayer
                    val here = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id }?.offset ?: return@graphicsLayer
                    translationX = finger.x - grab.x - here.x
                    translationY = finger.y - grab.y - here.y
                    scaleX = 1.06f
                    scaleY = 1.06f
                },
                Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.fillMaxWidth().aspectRatio((screen.screenWidthDp.toFloat() / screen.screenHeightDp * 1.15f)).clip(shape)
                        .background(scheme.surface.copy(alpha = if (lifted) 1f else 0.6f))
                        .then(if (i == picked) Modifier.outlined(scheme.primary, shape, 3.dp) else Modifier)
                        .clickable(role = Role.Button) { pages.goTo(i) }
                        .semantics {
                            contentDescription = "Page ${i + 1}" + if (i == layout.start) ", home page" else ""
                            selected = i == picked
                            customActions = listOf(CustomAccessibilityAction("Move back") { move(i, i - 1) }, CustomAccessibilityAction("Move on") { move(i, i + 1) })
                        },
                ) { SmallPage(hearth, i, Modifier.fillMaxSize().padding(8.dp)) }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (i == layout.start) Icon(painterResource(R.drawable.ms_home), null, Modifier.size(16.dp), scheme.primary)
                    Text("${i + 1}", style = MaterialTheme.typography.labelLarge, color = if (i == picked) scheme.primary else scheme.onSurface)
                }
            }
        }
        if (layout.pages < HomeLayout.MaxPages) item(key = "new") {
            Box(
                Modifier.animateItem().fillMaxWidth().aspectRatio(screen.screenWidthDp.toFloat() / screen.screenHeightDp * 1.15f).clip(shape)
                    .background(scheme.primaryContainer).clickable(role = Role.Button) { layout.addPage()?.let(pages::goTo) },
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(R.drawable.ms_add), "Add a page", Modifier.size(32.dp), scheme.onPrimaryContainer) }
        }
    }
    val things = layout.items.count { it.place == HomeItem.Place.Grid && it.page == picked }
    val rows = if (layout.pages > 1) 4 else 2
    Column(Modifier.padding(16.dp).navigationBarsPadding(), Arrangement.spacedBy(3.dp)) {
        if (rows == 4) Setting(0, rows, R.drawable.ms_home, "Home page", if (layout.start == picked) "The home button brings you to page ${picked + 1}" else "Make the home button bring you here", layout.start == picked) { layout.startAt(picked) }
        Setting(if (rows == 4) 1 else 0, rows, R.drawable.ic_freeform, "Freeform", "No grid: put things anywhere, and as big as you like", picked in layout.free) { layout.setFree(picked, picked !in layout.free) }
        Setting(if (rows == 4) 2 else 1, rows, R.drawable.ic_pages, "Keep when empty", "It stays, also with nothing on it", picked in layout.kept || picked == layout.start) {
            // The home page always stays.
            if (picked != layout.start) {
                val last = things == 0 && picked in layout.kept
                if (last) ids.removeAt(picked)
                layout.keep(picked, picked !in layout.kept)
                if (last) pages.goTo(picked.coerceAtMost(layout.pages - 1))
            }
        }
        if (rows == 4) Setting(3, rows, R.drawable.ic_delete, "Remove page ${picked + 1}", when (things) { 0 -> "There's nothing on it"; 1 -> "With what's on it"; else -> "With the $things things on it" }) {
            if (things == 0) remove() else removing = true
        }
    }
    if (removing) AlertDialog(
        onDismissRequest = { removing = false },
        title = { Text("Remove page ${picked + 1}?") },
        text = { Text("What's on it goes from your homescreen too. Your apps stay in the tray.") },
        confirmButton = {
            TextButton({
                removing = false
                remove()
            }) { Text("Remove") }
        },
        dismissButton = { TextButton({ removing = false }) { Text("Cancel") } },
    )
}

/** What's on a page, with its icons. */
@Composable
private fun SmallPage(hearth: HearthApp, page: Int, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val layout = hearth.layout
    Canvas(modifier) {
        val cell = Size(size.width / layout.size.columns, size.height / layout.size.rows)
        for (item in layout.items) {
            if (item.place != HomeItem.Place.Grid || item.page != page) continue
            val spot = item.at?.takeIf { page in layout.free }
            val from = if (spot != null) Offset(spot.left * size.width, spot.top * size.height) else Offset(item.x * cell.width, item.y * cell.height)
            val room = if (spot != null) Size(spot.width * size.width, spot.height * size.height) else Size(item.w * cell.width, item.h * cell.height)
            val icon: ImageBitmap? = when (item.kind) {
                HomeItem.Kind.App -> hearth.apps.find(item.key)?.icon
                HomeItem.Kind.Shortcut -> hearth.shortcuts.find(item.key, item.label).icon
                else -> null
            }
            val side = minOf(room.width, room.height) * 0.72f
            val middle = from + Offset(room.width / 2, room.height / 2)
            when {
                !item.isIcon -> drawRoundRect(scheme.primaryContainer, from + Offset(1.dp.toPx(), 1.dp.toPx()), Size(room.width - 2.dp.toPx(), room.height - 2.dp.toPx()), CornerRadius(6.dp.toPx()))
                icon != null -> drawImage(
                    icon, dstOffset = IntOffset((middle.x - side / 2).roundToInt(), (middle.y - side / 2).roundToInt()), dstSize = IntSize(side.roundToInt(), side.roundToInt()),
                    filterQuality = FilterQuality.Medium,
                )
                else -> drawCircle(scheme.primary, side / 2, middle)
            }
        }
    }
}
