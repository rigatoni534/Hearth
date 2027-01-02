@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.panels

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.rigatoni534.hearth.home.PullDown
import com.rigatoni534.hearth.home.TrayState
import com.rigatoni534.hearth.ui.Grip
import com.rigatoni534.hearth.ui.frosted
import kotlinx.coroutines.flow.first

/** Frosted glass that comes up from the bottom, over the homescreen. Pull it down, tap above it or go back to close it. */
@Composable
fun Sheet(frost: Backdrop?, full: Boolean, onGone: () -> Unit, content: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    val scope = rememberCoroutineScope()
    val motion = MaterialTheme.motionScheme
    val sheet = remember { TrayState(scope, motion.defaultSpatialSpec()) }
    val pull = remember { PullDown(sheet) }
    val shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    LaunchedEffect(Unit) {
        sheet.show()
        snapshotFlow { !sheet.wanted && sheet.open == 0f }.first { it }
        onGone()
    }
    BackHandler { sheet.close() }
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { sheet.close() } }) {
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .then(if (full) Modifier.statusBarsPadding().fillMaxHeight() else Modifier)
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .offset { IntOffset(0, ((1f - sheet.open) * sheet.height).toInt()) }
                .onSizeChanged { sheet.height = it.height.toFloat().coerceAtLeast(1f) }
                .frosted(frost, shape, MaterialTheme.colorScheme.surfaceContainer, popup = true)
                .clip(shape)
                .pointerInput(Unit) { detectTapGestures { } }
                .draggable(rememberDraggableState { sheet.drag(it) }, Orientation.Vertical, onDragStopped = { sheet.letGo(it) })
                .nestedScroll(pull),
        ) {
            Grip(Modifier.align(Alignment.CenterHorizontally))
            content(sheet::close)
        }
    }
}

/** The corners of row [i] out of [n] in a group: round outside, nearly square between rows. */
fun groupShape(i: Int, n: Int): RoundedCornerShape {
    val top = if (i == 0) 24.dp else 6.dp
    val bottom = if (i == n - 1) 24.dp else 6.dp
    return RoundedCornerShape(top, top, bottom, bottom)
}
