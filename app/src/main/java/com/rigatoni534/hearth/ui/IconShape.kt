package com.rigatoni534.hearth.ui

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The shape of every app icon. */
val IconShape: Shape = CircleShape

/** A line along the inside of [shape]. */
fun Modifier.outlined(color: Color, shape: Shape, width: Dp = 4.dp): Modifier = drawWithCache {
    val line = width.toPx()
    val outline = shape.createOutline(Size(size.width - line, size.height - line), layoutDirection, this)
    onDrawWithContent {
        drawContent()
        inset(line / 2) { drawOutline(outline, color, style = Stroke(line)) }
    }
}

/** This colour, moved towards white or black until it stands out on [surface]. */
fun Color.seenOn(surface: Color): Color {
    val under = surface.luminance()
    val away = if (under < 0.4f) Color.White else Color.Black
    var now = this
    repeat(8) {
        val a = now.luminance() + 0.05f
        val b = under + 0.05f
        if (maxOf(a, b) / minOf(a, b) >= 2.4f) return now
        now = lerp(now, away, 0.15f)
    }
    return now
}
