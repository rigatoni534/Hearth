@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.settings

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rigatoni534.hearth.HearthApp
import com.rigatoni534.hearth.Prefs
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.panels.Tuning
import com.rigatoni534.hearth.theme.ColorStyle
import com.rigatoni534.hearth.theme.ColorsFrom
import com.rigatoni534.hearth.theme.schemeOf
import com.rigatoni534.hearth.ui.Choices
import com.rigatoni534.hearth.ui.outlined
import kotlinx.coroutines.launch

/** Hearth's colours, and the whole phone's. */
@Composable
internal fun ColorsGroup(hearth: HearthApp) {
    val prefs = hearth.prefs
    val picks = prefs.colors != ColorsFrom.Phone
    val phone = hearth.phoneColors
    val rows = 1 + (if (picks) 1 else 0) + if (phone.can) 1 else 0
    Text("Colors", Modifier.padding(start = 8.dp, top = 16.dp, bottom = 3.dp), MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmallEmphasized)
    Block(0, rows) {
        BlockTitle(R.drawable.ms_palette, "Hearth's colors from")
        Choices(ColorsFrom.entries, prefs.colors, { it.label }, { prefs.colors = it })
        About(
            when (prefs.colors) {
                ColorsFrom.Phone -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "The phone's Material You colors, like every other app" else "Hearth's own. Material You needs Android 12."
                ColorsFrom.Back -> if (prefs.back.pictured) "The main color of the picture behind your homescreen" else "Needs a picture as your wallpaper. Until then they're the phone's."
                ColorsFrom.Own -> "One color, and Material makes the rest"
            },
        )
        if (prefs.colors == ColorsFrom.Own) ColorPick(prefs)
    }
    if (picks) Block(1, rows) {
        BlockTitle(R.drawable.ms_auto_awesome, "Style")
        Styles(prefs)
    }
    if (phone.can) Block(rows - 1, rows) { PhoneGroup(hearth) }
}

@Composable
private fun About(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

private val Some = listOf(0xFFB3261E, 0xFFD0562B, 0xFFE0A100, 0xFF7C9A1E, 0xFF2E7D32, 0xFF00897B, 0xFF0288D1, 0xFF3F51B5, 0xFF6750A4, 0xFFB0419B, 0xFFD81B60, 0xFF795548).map { it.toInt() }

@Composable
private fun ColorPick(prefs: Prefs) {
    val now = prefs.ownColor
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        for (one in Some) {
            val on = one == now
            Box(
                Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.RadioButton) { prefs.ownColor = one }.semantics { selected = on; contentDescription = "Color ${String.format(java.util.Locale.ROOT, "#%06X", one and 0xFFFFFF)}" }
                    .then(if (on) Modifier.outlined(MaterialTheme.colorScheme.onSurface, CircleShape, 3.dp) else Modifier).padding(5.dp).background(Color(one), CircleShape),
                contentAlignment = Alignment.Center,
            ) { if (on) Icon(painterResource(R.drawable.ms_check), null, Modifier.size(20.dp), Color.White) }
        }
    }
    val hsv = remember(now) { FloatArray(3).also { android.graphics.Color.colorToHSV(now, it) } }
    fun set(hue: Float = hsv[0], much: Float = hsv[1], light: Float = hsv[2]) { prefs.ownColor = android.graphics.Color.HSVToColor(floatArrayOf(hue, much, light)) }
    Column {
        Tuning("Hue", hsv[0], 0f..359f) { set(hue = it) }
        Tuning("Strength", hsv[1], 0.1f..1f) { set(much = it) }
        Tuning("Lightness", hsv[2], 0.3f..1f) { set(light = it) }
    }
}

@Composable
private fun Styles(prefs: Prefs) {
    val dark = isSystemInDarkTheme()
    val seed = if (prefs.colors == ColorsFrom.Back) prefs.backSeed.takeIf { it != 0 } ?: MaterialTheme.colorScheme.primary.toArgb() else prefs.ownColor
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (one in ColorStyle.entries) {
            val colors = remember(seed, dark, one) { schemeOf(Color(seed), dark, one).let { listOf(it.primary, it.tertiary, it.secondaryContainer) } }
            FilterChip(one == prefs.colorStyle, { prefs.colorStyle = one }, { Text(one.label) }, leadingIcon = {
                Canvas(Modifier.size(22.dp).clip(CircleShape)) {
                    drawRect(colors[0], size = Size(size.width, size.height / 2))
                    drawRect(colors[1], Offset(0f, size.height / 2), Size(size.width / 2, size.height / 2))
                    drawRect(colors[2], Offset(size.width / 2, size.height / 2), Size(size.width / 2, size.height / 2))
                }
            })
        }
    }
}

/** The colours of every other app. Nothing happens before the user says so: it takes the phone's wallpaper. */
@Composable
private fun PhoneGroup(hearth: HearthApp) {
    val phone = hearth.phoneColors
    val prefs = hearth.prefs
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { phone.look() }
    val seed = when (prefs.colors) {
        ColorsFrom.Own -> prefs.ownColor
        ColorsFrom.Back -> prefs.backSeed.takeIf { it != 0 && prefs.back.pictured }
        ColorsFrom.Phone -> null
    }
    BlockTitle(R.drawable.ic_globe, "The whole phone")
    About(
        when {
            failed -> "That didn't work on this phone."
            phone.direct -> "Gives every app with Material You these colors too."
            phone.ours -> "Every app with Material You has the color you picked. If some don't, look for color palettes in the phone's wallpaper settings."
            else -> "Gives every app with Material You these colors too. Android makes them from the phone's wallpaper, so Hearth swaps that one for a picture in your color."
        },
    )
    if (seed == null) About("Pick a color of your own above first.")
    else Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End), Alignment.CenterVertically) {
        if (phone.canPutBack) TextButton({ scope.launch { failed = !phone.putBack() } }, ButtonDefaults.shapes()) { Text("Put back") }
        FilledTonalButton({ if (phone.direct || phone.ours) scope.launch { failed = !phone.set(seed) } else asking = true }, ButtonDefaults.shapes()) { Text("Use everywhere") }
    }
    if (asking && seed != null) {
        val keeps by produceState<Boolean?>(null) { value = phone.canKeep() }
        AlertDialog(
            onDismissRequest = { asking = false },
            icon = { Icon(painterResource(R.drawable.ms_palette), null) },
            title = { Text("Change the phone's wallpaper?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("It becomes a picture in your color. On your homescreen you keep seeing Hearth's own" + if (prefs.back == com.rigatoni534.hearth.wallpaper.Back.Phone) ", but yours is set to the phone's now, so you'll see it there too." else ".")
                    Text(if (keeps == false) "Hearth can't read the one you have now, so it can't put that back later. Keep a copy if you want it again." else "Hearth keeps the one you have now, and can put it back.")
                }
            },
            confirmButton = { Button({ asking = false; scope.launch { failed = !phone.set(seed) } }, enabled = keeps != null) { Text("Change") } },
            dismissButton = { TextButton({ asking = false }) { Text("Cancel") } },
        )
    }
}
