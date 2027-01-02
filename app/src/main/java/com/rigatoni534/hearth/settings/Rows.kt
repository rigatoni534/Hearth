@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.panels.groupShape
import com.rigatoni534.hearth.ui.SmallIcon
import com.rigatoni534.hearth.ui.expressiveSwap
import com.rigatoni534.hearth.ui.pressSquish
import com.rigatoni534.hearth.ui.pressedCorner

/* What Hearth's settings are made of. */

/** Row [i] of a group of [n]. With [on] it's a switch. */
@Composable
internal fun Setting(i: Int, n: Int, @DrawableRes icon: Int, name: String, about: String, on: Boolean? = null, onClick: () -> Unit) =
    Setting(i, n, { SmallIcon(icon) }, name, about, on, onClick)

@Composable
internal fun Setting(i: Int, n: Int, icon: @Composable () -> Unit, name: String, about: String, on: Boolean? = null, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val press = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().pressSquish(press, 0.98f).clip(groupShape(i, n)).background(scheme.surfaceContainerHigh)
            .clickable(press, LocalIndication.current, role = if (on == null) Role.Button else Role.Switch, onClick = onClick)
            .padding(16.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        icon()
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
            Text(about, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }
        if (on != null) Switch(on, null)
    }
}

/** Row [i] of a group of [n], for anything. */
@Composable
internal fun Block(i: Int, n: Int, content: @Composable () -> Unit) =
    Column(Modifier.fillMaxWidth().clip(groupShape(i, n)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(16.dp), Arrangement.spacedBy(12.dp)) { content() }

/** The name of a [Block], in line with the other rows'. */
@Composable
internal fun BlockTitle(@DrawableRes icon: Int, name: String) = Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
    SmallIcon(icon)
    Text(name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
}

/** A number that goes up and down one at a time. */
@Composable
internal fun Stepper(name: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val motion = MaterialTheme.motionScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), scheme.onSurface, style = type.bodyLarge)
        FilledTonalIconButton({ onChange(value - 1) }, enabled = value > range.first, shapes = IconButtonDefaults.shapes()) { Icon(painterResource(R.drawable.ms_remove), "$name: fewer") }
        AnimatedContent(value, Modifier.width(48.dp), { expressiveSwap(motion, 0.6f) }, Alignment.Center, label = name) {
            Text("$it", Modifier.fillMaxWidth(), scheme.onSurface, style = type.titleLargeEmphasized, textAlign = TextAlign.Center)
        }
        FilledTonalIconButton({ onChange(value + 1) }, enabled = value < range.last, shapes = IconButtonDefaults.shapes()) { Icon(painterResource(R.drawable.ms_add), "$name: more") }
    }
}

/** A row of [all] to pick one of, each with a picture. */
@Composable
internal fun <T> Picker(
    name: String, @DrawableRes icon: Int, about: String, all: List<T>, now: T, label: (T) -> String, shape: RoundedCornerShape, onPick: (T) -> Unit,
    picture: @Composable (T, Color) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(Modifier.fillMaxWidth().clip(shape).background(scheme.surfaceContainerHigh).padding(vertical = 16.dp), Arrangement.spacedBy(12.dp)) {
        Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            SmallIcon(icon)
            Column {
                Text(name, style = type.titleMedium, color = scheme.onSurface)
                Text(about, style = type.bodyMedium, color = scheme.onSurfaceVariant)
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp).selectableGroup(), Arrangement.spacedBy(8.dp)) {
            for (one in all) {
                val on = one == now
                val press = remember { MutableInteractionSource() }
                Column(
                    Modifier.pressSquish(press).clip(RoundedCornerShape(pressedCorner(press, if (on) 28.dp else 16.dp)))
                        .background(if (on) scheme.primary else scheme.surfaceContainerHighest)
                        .selectable(on, press, LocalIndication.current, role = Role.RadioButton) { onPick(one) }
                        .widthIn(min = 76.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                    Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally,
                ) {
                    val ink = if (on) scheme.onPrimary else scheme.onSurface
                    picture(one, ink)
                    Text(label(one), style = type.labelLarge, color = ink, maxLines = 1)
                }
            }
        }
    }
}

@Composable
internal fun PickerIcon(@DrawableRes icon: Int, ink: Color) =
    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { Icon(painterResource(icon), null, Modifier.size(28.dp), ink) }

internal fun Context.open(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}
