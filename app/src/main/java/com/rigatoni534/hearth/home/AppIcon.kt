@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.home

import com.rigatoni534.hearth.wallpaper.LocalOnBack
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import android.graphics.Rect
import android.view.View
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rigatoni534.hearth.Prefs
import com.rigatoni534.hearth.apps.IconEntry
import com.rigatoni534.hearth.ui.GlassIcon
import com.rigatoni534.hearth.ui.outlined
import com.rigatoni534.hearth.ui.pressSquish
import com.rigatoni534.hearth.ui.seenOn

val IconSize = 60.dp

/** In the dock they're a bit smaller. */
val DockIconSize = 48.dp

/** An app or shortcut: tap to open it, hold to lift it. [action] is what lifting is for, for people who can't drag. */
@Composable
fun AppIcon(
    entry: IconEntry,
    onOpen: (View, Rect) -> Unit,
    onHold: () -> Unit,
    action: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    named: Boolean = true,
    /** Hearth put it there by itself: it gets a ring in its own colour. */
    suggested: Boolean = false,
    size: Dp = IconSize,
    textSize: Int = Prefs.TextUsual,
    /** What holding it offers, for people who can't hold it. */
    onMenu: (() -> Unit)? = null,
) {
    val press = remember { MutableInteractionSource() }
    val view = LocalView.current
    // It can have moved since it was first shown.
    val hold by rememberUpdatedState(onHold)
    // It grows or shrinks on its way in or out of the dock.
    val side by animateDpAsState(size, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "icon size")
    val at = remember { arrayOfNulls<LayoutCoordinates>(1) }
    IconAndName(
        entry.label.takeIf { named },
        modifier
            .holdToLift(entry.key) { hold() }
            .clickable(press, indication = null, role = Role.Button) {
                val from = at[0]?.takeIf { it.isAttached }?.boundsInWindow()
                onOpen(view, from?.let { Rect(it.left.toInt(), it.top.toInt(), it.right.toInt(), it.bottom.toInt()) } ?: Rect())
            }
            .semantics {
                if (!named) contentDescription = entry.label
                customActions = listOf(CustomAccessibilityAction(action) { onAction(); true })
                if (onMenu != null) onLongClick("Options") { onMenu(); true }
            }
            .pressSquish(press, 0.88f),
        textSize,
    ) {
        Box(Modifier.size(side).onGloballyPositioned { at[0] = it }, contentAlignment = Alignment.Center) {
            if (suggested) {
                Box(Modifier.size(side).outlined(outlineOf(entry), entry.form.shape, 3.dp))
                IconImage(entry, size = side - 11.dp)
            } else {
                IconImage(entry, size = side)
            }
        }
    }
}

/** An icon with its name under it. Also what shows where one's going to land, so that's in the same place. */
@Composable
fun IconAndName(name: String?, modifier: Modifier = Modifier, textSize: Int = Prefs.TextUsual, icon: @Composable () -> Unit) {
    val ink = LocalOnBack.current
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
        icon()
        if (name != null) Text(
            name,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = textSize.sp, lineHeight = lineOf(textSize), shadow = if (ink == Color.White) NameShadow else null),
            color = ink ?: MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        )
    }
}

private val NameShadow = Shadow(Color(0x99000000), Offset(0f, 1f), 5f)

/** How tall a name of this size is. */
fun lineOf(textSize: Int) = (textSize * 4 / 3f).sp

@Composable
fun IconImage(entry: IconEntry, modifier: Modifier = Modifier, size: Dp = IconSize) {
    val icon = entry.icon
    val glass = entry.glass
    if (glass != null) GlassIcon(glass, entry.form.shape, modifier.size(size))
    else if (icon != null) Image(icon, contentDescription = null, modifier = modifier.size(size))
    else Box(modifier.size(size).background(MaterialTheme.colorScheme.surfaceContainerHighest, entry.form.shape))
}

/** The main colour of an icon, for lines around it. */
@Composable
fun outlineOf(entry: IconEntry?): Color {
    val scheme = MaterialTheme.colorScheme
    return entry?.color?.seenOn(scheme.surface) ?: scheme.onSurfaceVariant
}
