@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.panels

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.rigatoni534.hearth.Prefs
import com.rigatoni534.hearth.shapes.BouncingShapes
import com.rigatoni534.hearth.shapes.ExpressiveConfig
import com.rigatoni534.hearth.shapes.ShapeMotion
import com.rigatoni534.hearth.ui.outlined
import com.rigatoni534.hearth.ui.pressSquish
import kotlin.math.roundToInt

private val ShapeMotion.about get() = when (this) {
    ShapeMotion.Float -> "Shapes that drift around and bump into each other"
    ShapeMotion.Bounce -> "Shapes that fall and bounce up off the floor"
    ShapeMotion.Spin -> "Shapes that each spin at their own pace"
    ShapeMotion.React -> "Shapes that wake up wherever you touch"
}

/** The Expressive wallpapers, moving. Picking one puts it behind the homescreen right away. */
@Composable
fun Wallpapers(prefs: Prefs, frost: Backdrop?, onGone: () -> Unit) = Sheet(frost, full = false, onGone) {
    val now = prefs.wallpaper
    val type = MaterialTheme.typography
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp).navigationBarsPadding(), Arrangement.spacedBy(12.dp)) {
        Text("Wallpapers", style = type.headlineSmallEmphasized, color = scheme.onSurface)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            for (one in ShapeMotion.entries) {
                val press = remember { MutableInteractionSource() }
                val shape = RoundedCornerShape(24.dp)
                Column(
                    Modifier.weight(1f).pressSquish(press).clickable(press, null, role = Role.RadioButton) { prefs.wallpaper = one }
                        .semantics(mergeDescendants = true) { selected = one == now; contentDescription = one.about },
                    Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.fillMaxWidth().height(128.dp).clip(shape).then(if (one == now) Modifier.outlined(scheme.primary, shape, 3.dp) else Modifier)) {
                        BouncingShapes(Modifier.fillMaxSize().background(scheme.surface), motion = one, config = prefs.tuning(one).copy(count = 6), sizeScale = 0.28f)
                    }
                    Text(one.name, style = if (one == now) type.labelLargeEmphasized else type.labelLarge, color = if (one == now) scheme.primary else scheme.onSurface)
                }
            }
        }
        val tuning = prefs.tuning(now)
        fun tune(to: ExpressiveConfig) = prefs.tune(now, to)
        Column {
            Tuning("Speed", tuning.speed, ExpressiveConfig.SpeedRange) { tune(tuning.copy(speed = it)) }
            Tuning("Size", tuning.size, ExpressiveConfig.SizeRange) { tune(tuning.copy(size = it)) }
            Tuning("Shapes", tuning.count.toFloat(), ExpressiveConfig.MinCount.toFloat()..ExpressiveConfig.MaxCount.toFloat()) { tune(tuning.copy(count = it.roundToInt())) }
            Tuning("Jelly", tuning.jelly, ExpressiveConfig.JellyRange) { tune(tuning.copy(jelly = it)) }
            val name = ExpressiveConfig.extraLabel(now)
            val range = ExpressiveConfig.extraRange(now)
            if (name != null && range != null) Tuning(name, tuning.extra, range) { tune(tuning.copy(extra = it)) }
        }
        TextButton({ tune(ExpressiveConfig.Home) }, Modifier.align(Alignment.End), enabled = tuning != ExpressiveConfig.Home) { Text("Reset ${now.name}") }
    }
}

/** A named slider. */
@Composable
fun Tuning(name: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    var held by remember { mutableStateOf<Float?>(null) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.width(96.dp), MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge)
        Slider(
            (held ?: value).coerceIn(range), { held = it; onChange(it) }, Modifier.weight(1f).semantics { contentDescription = name },
            onValueChangeFinished = { held = null }, valueRange = range,
        )
    }
}
