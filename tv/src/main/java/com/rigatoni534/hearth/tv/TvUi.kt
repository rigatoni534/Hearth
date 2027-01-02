@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.tv

import android.view.KeyEvent.KEYCODE_BUTTON_A
import android.view.KeyEvent.KEYCODE_DPAD_CENTER
import android.view.KeyEvent.KEYCODE_ENTER
import android.view.KeyEvent.KEYCODE_MENU
import android.view.KeyEvent.KEYCODE_NUMPAD_ENTER
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.rigatoni534.hearth.ui.outlined

/** TVs can cut off the edges. */
internal val SideRoom = 48.dp
internal val TopRoom = 26.dp

private val Ok = setOf(KEYCODE_DPAD_CENTER, KEYCODE_ENTER, KEYCODE_NUMPAD_ENTER, KEYCODE_BUTTON_A)
private const val HoldFor = 450L

private class Held {
    var press: PressInteraction.Press? = null
    var down = false
    var done = false
}

/** What OK does here, and what holding it (or the menu button) does. [onKey] hears every other button first. */
@Composable
internal fun Modifier.remote(source: MutableInteractionSource, role: Role = Role.Button, onHold: (() -> Unit)? = null, onKey: ((KeyEvent) -> Boolean)? = null, onClick: () -> Unit): Modifier {
    val click by rememberUpdatedState(onClick)
    val hold by rememberUpdatedState(onHold)
    val key by rememberUpdatedState(onKey)
    val held = remember { Held() }
    val sounds = LocalContext.current.menuSounds
    fun letGo() {
        held.press?.let { source.tryEmit(PressInteraction.Release(it)) }
        held.press = null
    }
    return this
        .onKeyEvent { event ->
            val native = event.nativeKeyEvent
            val code = native.keyCode
            when {
                key?.invoke(event) == true -> true
                code == KEYCODE_MENU && hold != null -> { if (event.type == KeyEventType.KeyUp) { sounds.held(); hold?.invoke() }; true }
                code !in Ok -> false
                event.type == KeyEventType.KeyDown -> {
                    if (native.repeatCount == 0) {
                        held.down = true
                        held.done = false
                        held.press = PressInteraction.Press(Offset.Zero).also { source.tryEmit(it) }
                    } else if (held.down && !held.done && hold != null && (native.isLongPress || native.eventTime - native.downTime >= HoldFor)) {
                        held.done = true
                        letGo()
                        sounds.held()
                        hold?.invoke()
                    }
                    true
                }
                event.type == KeyEventType.KeyUp -> {
                    // Without a down of its own it belongs to what was here before.
                    if (held.down && !held.done) {
                        sounds.picked()
                        click()
                    }
                    held.down = false
                    letGo()
                    true
                }
                else -> false
            }
        }
        .onFocusChanged { if (it.isFocused) sounds.reached() }
        .focusable(interactionSource = source)
        .pointerInput(Unit) { detectTapGestures(onLongPress = { hold?.invoke() }, onTap = { click() }) }
        .semantics(mergeDescendants = true) {
            this.role = role
            onClick { click(); true }
            if (onHold != null) onLongClick { hold?.invoke(); true }
        }
}

/**
 * Something the remote can get to. It springs up when it's reached. It grows inside its own place, so
 * nothing that scrolls thinks it moved.
 */
@Composable
internal fun Reachable(
    onClick: () -> Unit, modifier: Modifier = Modifier, corner: Dp = 20.dp, grow: Float = 1.08f, color: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    shape: Shape? = null, role: Role = Role.Button, onHold: (() -> Unit)? = null, onKey: ((KeyEvent) -> Boolean)? = null, content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 1 + (grow - 1) * 0.2f else if (focused) grow else 1f, motion.fastSpatialSpec(), label = "reach")
    val round by animateDpAsState(if (pressed) corner * 1.7f else if (focused) corner * 1.25f else corner, motion.fastSpatialSpec(), label = "corner")
    val form = shape ?: RoundedCornerShape(round.coerceAtLeast(0.dp))
    Box(
        modifier
            .zIndex(if (focused) 1f else 0f)
            .remote(source, role, onHold, onKey, onClick)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(form)
            .background(color)
            .then(if (focused) Modifier.outlined(MaterialTheme.colorScheme.onSurface, form, 3.dp) else Modifier),
        contentAlignment = Alignment.Center,
    ) { content(focused) }
}

/** A round-ended button: filled while it's [on] or reached. */
@Composable
internal fun Pill(text: String, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null, on: Boolean = false, role: Role = Role.Button, height: Dp = 44.dp, onHold: (() -> Unit)? = null, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else if (focused) 1.06f else 1f, motion.fastSpatialSpec(), label = "reach")
    // What's picked is squarer, the way M3E's button groups do it.
    val round by animateDpAsState(if (pressed) 10.dp else if (on) height * 0.32f else height / 2, motion.fastSpatialSpec(), label = "corner")
    val back by animateColorAsState(if (focused) scheme.primary else if (on) scheme.secondaryContainer else scheme.surfaceContainerHighest, motion.fastEffectsSpec(), label = "pill")
    val ink = if (focused) scheme.onPrimary else if (on) scheme.onSecondaryContainer else scheme.onSurface
    Row(
        modifier.zIndex(if (focused) 1f else 0f).remote(source, role, onHold, onClick = onClick)
            .semantics { if (role != Role.Button) selected = on }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(round.coerceAtLeast(0.dp))).background(back).height(height).padding(horizontal = 18.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(22.dp), ink)
        Text(text, color = ink, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1)
    }
}
