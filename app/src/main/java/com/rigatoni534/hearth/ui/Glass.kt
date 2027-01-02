@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rigatoni534.hearth.R

/** The little bar at the top of something that can be pulled down. */
@Composable
fun Grip(modifier: Modifier = Modifier) =
    Box(modifier.padding(vertical = 12.dp).size(32.dp, 4.dp).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f), CircleShape))

/** A few choices next to each other, one of them picked. */
@Composable
fun <T> Choices(all: List<T>, now: T, name: (T) -> String, onPick: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        all.forEachIndexed { i, one ->
            ToggleButton(
                checked = one == now,
                onCheckedChange = { onPick(one) },
                modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    all.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
            ) { Text(name(one), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** A search bar. [onGo] is the button on the keyboard. */
@Composable
fun SearchField(text: String, hint: String, onText: (String) -> Unit, onGo: () -> Unit, modifier: Modifier = Modifier) =
    TextBar(text, hint, onText, onGo, modifier, R.drawable.ms_search, ImeAction.Go)

/** One line to type in. */
@Composable
fun TextBar(
    text: String, hint: String, onText: (String) -> Unit, onGo: () -> Unit, modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null, action: ImeAction = ImeAction.Done,
) {
    val scheme = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodyLarge
    Row(modifier.height(52.dp).background(scheme.surfaceContainerHighest, CircleShape).padding(start = 18.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) SmallIcon(icon)
        BasicTextField(
            text, onText,
            Modifier.weight(1f).padding(start = if (icon != null) 12.dp else 0.dp).semantics { contentDescription = hint },
            textStyle = style.copy(color = scheme.onSurface),
            singleLine = true,
            cursorBrush = SolidColor(scheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = action),
            keyboardActions = KeyboardActions { onGo() },
            decorationBox = { field ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (text.isEmpty()) Text(hint, style = style, color = scheme.onSurfaceVariant, maxLines = 1)
                    field()
                }
            },
        )
        if (text.isNotEmpty()) IconButton(onClick = { onText("") }) { SmallIcon(R.drawable.ms_close, "Clear") }
    }
}

@Composable
fun SmallIcon(@DrawableRes icon: Int, label: String? = null, modifier: Modifier = Modifier) =
    Icon(painterResource(icon), label, modifier.size(24.dp), MaterialTheme.colorScheme.onSurfaceVariant)

/** Fades out along the top, once [on]: there's more above. */
fun Modifier.softTop(on: () -> Boolean) = graphicsLayer { compositingStrategy = if (on()) CompositingStrategy.Offscreen else CompositingStrategy.Auto }
    .drawWithContent {
        drawContent()
        if (on()) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), endY = 24.dp.toPx()), blendMode = BlendMode.DstIn)
    }
