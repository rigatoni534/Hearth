@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.panels

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.ui.frosted
import com.rigatoni534.hearth.ui.pressSquish

/** One thing a menu offers. */
class MenuRow(@param:DrawableRes val icon: Int, val name: String, val danger: Boolean = false, val onClick: () -> Unit)

/** What holding an empty spot gives you, right where it was held. */
@Composable
fun HoldMenu(at: Offset, frost: Backdrop?, onSettings: () -> Unit, onPages: () -> Unit, onWidget: () -> Unit, onWallpapers: () -> Unit, onClose: () -> Unit) {
    val finger = with(LocalDensity.current) { 24.dp.toPx() }
    MenuAt(
        Rect(at, finger), frost,
        listOf(
            MenuRow(R.drawable.ms_settings, "Hearth settings", onClick = onSettings),
            MenuRow(R.drawable.ms_extension, "Add widget", onClick = onWidget),
            MenuRow(R.drawable.ic_pages, "Pages", onClick = onPages),
            MenuRow(R.drawable.ms_wallpaper, "Wallpapers", onClick = onWallpapers),
        ),
        onClose = onClose,
    )
}

/** A menu next to [around]. Touching anything else closes it. With [open] off it shrinks away, and then calls [onGone]. */
@Composable
fun MenuAt(around: Rect, frost: Backdrop?, rows: List<MenuRow>, open: Boolean = true, onGone: () -> Unit = {}, onClose: () -> Unit) {
    val motion = MaterialTheme.motionScheme
    val grown = remember { Animatable(0f) }
    LaunchedEffect(open) {
        grown.animateTo(if (open) 1f else 0f, motion.fastSpatialSpec())
        if (!open) onGone()
    }
    BackHandler(open, onClose)
    Box(Modifier.fillMaxSize().then(if (open) Modifier.pointerInput(Unit) { detectTapGestures(onPress = { onClose() }) } else Modifier)) {
        Column(
            Modifier
                .layout { measurable, limits ->
                    val menu = measurable.measure(limits.copy(minWidth = 0, minHeight = 0))
                    layout(limits.maxWidth, limits.maxHeight) {
                        val edge = 12.dp.roundToPx()
                        val x = (around.center.x.toInt() - menu.width / 2).coerceIn(edge, (limits.maxWidth - menu.width - edge).coerceAtLeast(edge))
                        // Over it, so it isn't covered by the finger. Under it when there's no room.
                        val above = around.top.toInt() - menu.height - 4.dp.roundToPx()
                        val over = above > 40.dp.roundToPx()
                        val y = if (over) above else (around.bottom.toInt() + 4.dp.roundToPx()).coerceAtMost(limits.maxHeight - menu.height - edge)
                        menu.placeWithLayer(x, y) {
                            val s = 0.6f + 0.4f * grown.value
                            scaleX = s
                            scaleY = s
                            alpha = grown.value.coerceIn(0f, 1f)
                            transformOrigin = TransformOrigin((around.center.x - x) / menu.width, if (over) 1f else 0f)
                        }
                    }
                }
                .width(240.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            rows.forEachIndexed { i, row -> Choice(row, groupShape(i, rows.size), if (rows.size > 4) 14.dp else 18.dp, frost) { if (open) row.onClick() } }
        }
    }
}

@Composable
private fun Choice(row: MenuRow, shape: Shape, pad: Dp, frost: Backdrop?, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .pressSquish(press)
            .frosted(frost, shape, scheme.surfaceContainerHigh, popup = true)
            .clip(shape)
            .clickable(press, LocalIndication.current, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = pad),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        Icon(painterResource(row.icon), null, Modifier.size(24.dp), if (row.danger) scheme.error else scheme.onSurfaceVariant)
        Text(row.name, style = MaterialTheme.typography.titleMediumEmphasized, color = if (row.danger) scheme.error else scheme.onSurface)
    }
}
