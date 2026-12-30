package com.rigatoni534.hearth.ui

import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope

/** Calls [onFrame] with the time in nanoseconds, over and over until it's cancelled. */
suspend fun keepMoving(onFrame: (Long) -> Unit): Nothing {
    while (true) withFrameNanos(onFrame)
}

/** [path], for drawing in many places and colours. */
class Stamp(private val path: Path) {
    fun draw(scope: DrawScope, color: Color) = scope.drawPath(path, color)
}
