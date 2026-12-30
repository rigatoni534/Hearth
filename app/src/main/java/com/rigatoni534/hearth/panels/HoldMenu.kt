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
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.ui.SmallIcon
import com.rigatoni534.hearth.ui.frosted
import com.rigatoni534.hearth.ui.pressSquish

/** What holding an empty spot gives you, right where it was held. */
@Composable
fun HoldMenu(at: Offset, frost: Backdrop?, onSettings: () -> Unit, onWidget: () -> Unit, onWallpapers: () -> Unit, onClose: () -> Unit) {
    val motion = MaterialTheme.motionScheme
    val open = remember { Animatable(0f) }
    LaunchedEffect(Unit) { open.animateTo(1f, motion.fastSpatialSpec()) }
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures(onPress = { onClose() }) }) {
        Column(
            Modifier
                .layout { measurable, limits ->
                    val menu = measurable.measure(limits.copy(minWidth = 0, minHeight = 0))
                    layout(limits.maxWidth, limits.maxHeight) {
                        val edge = 12.dp.roundToPx()
                        val x = (at.x.toInt() - menu.width / 2).coerceIn(edge, (limits.maxWidth - menu.width - edge).coerceAtLeast(edge))
                        // Over the finger, so it isn't covered by it. Under it when there's no room.
                        val above = at.y.toInt() - menu.height - 24.dp.roundToPx()
                        val y = if (above > 48.dp.roundToPx()) above else (at.y.toInt() + 24.dp.roundToPx()).coerceAtMost(limits.maxHeight - menu.height - edge)
                        menu.placeWithLayer(x, y) {
                            val s = 0.6f + 0.4f * open.value
                            scaleX = s
                            scaleY = s
                            alpha = open.value.coerceIn(0f, 1f)
                            transformOrigin = TransformOrigin((at.x - x) / menu.width, if (above > 48.dp.roundToPx()) 1f else 0f)
                        }
                    }
                }
                .width(240.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Choice(0, R.drawable.ms_settings, "Hearth settings", frost, onSettings)
            Choice(1, R.drawable.ms_extension, "Add widget", frost, onWidget)
            Choice(2, R.drawable.ms_wallpaper, "Wallpapers", frost, onWallpapers)
        }
    }
}

@Composable
private fun Choice(i: Int, @DrawableRes icon: Int, name: String, frost: Backdrop?, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val shape = groupShape(i, 3)
    Row(
        Modifier
            .fillMaxWidth()
            .pressSquish(press)
            .frosted(frost, shape, MaterialTheme.colorScheme.surfaceContainerHigh)
            .clip(shape)
            .clickable(press, LocalIndication.current, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 18.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        SmallIcon(icon)
        Text(name, style = MaterialTheme.typography.titleMediumEmphasized, color = MaterialTheme.colorScheme.onSurface)
    }
}
